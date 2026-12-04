package com.abood.zakariya

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** صفحة القبلة: بوصلة تعمل بدون إنترنت. */
class QiblaFragment : Fragment(R.layout.fragment_qibla), SensorEventListener {

    private class City(val name: String, val lat: Double, val lon: Double)

    private val cities = listOf(
        City("الزرقاء", 32.0728, 36.0876),
        City("عمّان", 31.9454, 35.9284),
        City("إربد", 32.5556, 35.8500),
        City("العقبة", 29.5321, 35.0063),
        City("القدس", 31.7683, 35.2137),
        City("دمشق", 33.5138, 36.2765),
        City("بيروت", 33.8938, 35.5018),
        City("بغداد", 33.3152, 44.3661),
        City("الرياض", 24.7136, 46.6753),
        City("الكويت", 29.3759, 47.9774),
        City("الدوحة", 25.2854, 51.5310),
        City("دبي", 25.2048, 55.2708),
        City("القاهرة", 30.0444, 31.2357),
        City("إسطنبول", 41.0082, 28.9784),
        City("لندن", 51.5074, -0.1278),
        City("نيويورك", 40.7128, -74.0060)
    )

    private val kaabaLat = 21.422487
    private val kaabaLon = 39.826206

    private lateinit var compass: CompassView
    private lateinit var status: TextView
    private lateinit var deg: TextView
    private lateinit var dist: TextView
    private lateinit var locText: TextView
    private lateinit var calib: View
    private lateinit var onboard: View

    private var lat = 32.0728
    private var lon = 36.0876
    private var label = "الزرقاء (موقع افتراضي)"
    private var bearing = 0f
    private var declination = 0f

    private var sm: SensorManager? = null
    private var rotSensor: Sensor? = null
    private var accSensor: Sensor? = null
    private var magSensor: Sensor? = null
    private var registered = false
    private val rot = FloatArray(9)
    private val rot2 = FloatArray(9)
    private val ori = FloatArray(3)
    private val grav = FloatArray(3)
    private val geo = FloatArray(3)
    private var haveGrav = false
    private var haveGeo = false

    private var heading = 0f
    private var aligned = false
    private var lastAlignVibe = 0L
    private var lastStatus = ""

    private var lm: LocationManager? = null
    private val locListener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            applyLocation(l.latitude, l.longitude, "موقعك الحالي", true)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
            if (res.values.any { it }) {
                fetchLocation()
            } else {
                Toast.makeText(
                    requireContext(),
                    "بدون إذن الموقع نستعمل موقعاً افتراضياً. تقدر تختار مدينتك.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        compass = view.findViewById(R.id.compass)
        status = view.findViewById(R.id.qStatus)
        deg = view.findViewById(R.id.qDeg)
        dist = view.findViewById(R.id.qDist)
        locText = view.findViewById(R.id.qLoc)
        calib = view.findViewById(R.id.qCalib)
        onboard = view.findViewById(R.id.qOnboard)

        view.findViewById<View>(R.id.qThemeBtn).setOnClickListener {
            Store.darkTheme = !Store.darkTheme
            Store.applyTheme()
        }
        view.findViewById<View>(R.id.qGpsBtn).setOnClickListener {
            Store.sp.edit().putBoolean("q_manual", false).apply()
            requestLocation()
        }
        view.findViewById<View>(R.id.qCityBtn).setOnClickListener { chooseCity() }
        view.findViewById<TextView>(R.id.qStart).also { it.isSelected = true }.setOnClickListener {
            Store.sp.edit().putBoolean("q_onboard", true).apply()
            onboard.visibility = View.GONE
            requestLocation()
        }
        view.findViewById<View>(R.id.qSkip).setOnClickListener {
            Store.sp.edit().putBoolean("q_onboard", true).apply()
            onboard.visibility = View.GONE
        }

        val ctx = requireContext()
        sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        accSensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magSensor = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        compass.hasSensor = rotSensor != null || (accSensor != null && magSensor != null)
        lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        // الموقع المحفوظ
        val sp = Store.sp
        val sLat = sp.getString("q_lat", null)?.toDoubleOrNull()
        val sLon = sp.getString("q_lon", null)?.toDoubleOrNull()
        if (sLat != null && sLon != null) {
            lat = sLat
            lon = sLon
            label = sp.getString("q_label", "موقع محفوظ") ?: "موقع محفوظ"
        }
        recompute()

        if (!sp.getBoolean("q_onboard", false)) {
            onboard.visibility = View.VISIBLE
        } else if (!sp.getBoolean("q_manual", false) && hasLocationPermission()) {
            fetchLocation()
        }
    }

    // ---------- الموقع ----------

    private fun hasLocationPermission(): Boolean {
        val c = requireContext()
        return ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestLocation() {
        if (hasLocationPermission()) {
            fetchLocation()
        } else {
            permLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @Suppress("DEPRECATION", "MissingPermission")
    private fun fetchLocation() {
        val m = lm ?: return
        try {
            var best: Location? = null
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
                val l = try {
                    m.getLastKnownLocation(p)
                } catch (e: Exception) {
                    null
                }
                if (l != null && (best == null || l.time > best.time)) best = l
            }
            if (best != null) applyLocation(best.latitude, best.longitude, "موقعك الحالي", true)

            m.removeUpdates(locListener)
            var asked = false
            for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
                if (m.isProviderEnabled(p)) {
                    m.requestSingleUpdate(p, locListener, Looper.getMainLooper())
                    asked = true
                    break
                }
            }
            if (!asked && best == null) {
                Toast.makeText(
                    requireContext(),
                    "فعّل خدمة الموقع (GPS) من إعدادات الجوال",
                    Toast.LENGTH_LONG
                ).show()
            }
        } catch (e: Exception) {
            // نبقى على الموقع الحالي
        }
    }

    private fun chooseCity() {
        val names = ArrayList<String>()
        for (c in cities) names.add(c.name)
        names.add("استعمال موقعي (GPS)")
        AlertDialog.Builder(requireContext())
            .setTitle("اختر مدينتك")
            .setItems(names.toTypedArray()) { _, i ->
                if (i < cities.size) {
                    val c = cities[i]
                    Store.sp.edit().putBoolean("q_manual", true).apply()
                    applyLocation(c.lat, c.lon, c.name, true)
                } else {
                    Store.sp.edit().putBoolean("q_manual", false).apply()
                    requestLocation()
                }
            }
            .show()
    }

    private fun applyLocation(la: Double, lo: Double, name: String, save: Boolean) {
        if (!isAdded || view == null) return
        // إذا اخترت مدينة يدوياً نتجاهل تحديثات GPS
        if (name == "موقعك الحالي" && Store.sp.getBoolean("q_manual", false)) return
        lat = la
        lon = lo
        label = name
        if (save) {
            Store.sp.edit()
                .putString("q_lat", la.toString())
                .putString("q_lon", lo.toString())
                .putString("q_label", name)
                .apply()
        }
        recompute()
    }

    // ---------- الحساب ----------

    private fun recompute() {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(kaabaLat)
        val dl = Math.toRadians(kaabaLon - lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        bearing = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()

        val dLat = Math.toRadians(kaabaLat - lat)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        val km = 6371.0 * 2 * atan2(sqrt(a), sqrt(1 - a))

        declination = try {
            GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
        } catch (e: Exception) {
            0f
        }

        compass.qibla = bearing
        deg.text = arabicNum(bearing.roundToInt()) + "°"
        dist.text = arabicDigits(groupThousands(km.roundToInt())) + " كم"
        locText.text = "الموقع: $label"
        updateStatus()
    }

    private fun groupThousands(n: Int): String =
        n.toString().reversed().chunked(3).joinToString("٬").reversed()

    // ---------- الحسّاسات ----------

    private var resumedFlag = false

    private fun shouldRun(): Boolean = resumedFlag && !isHidden

    private fun updateSensors() {
        val m = sm ?: return
        if (shouldRun() && !registered) {
            if (rotSensor != null) {
                m.registerListener(this, rotSensor, SensorManager.SENSOR_DELAY_GAME)
                if (magSensor != null) m.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI)
                registered = true
            } else if (accSensor != null && magSensor != null) {
                m.registerListener(this, accSensor, SensorManager.SENSOR_DELAY_GAME)
                m.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_GAME)
                registered = true
            }
        } else if (!shouldRun() && registered) {
            m.unregisterListener(this)
            registered = false
        }
    }

    override fun onResume() {
        super.onResume()
        resumedFlag = true
        updateSensors()
    }

    override fun onPause() {
        resumedFlag = false
        updateSensors()
        super.onPause()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        updateSensors()
    }

    override fun onDestroyView() {
        sm?.unregisterListener(this)
        registered = false
        try {
            lm?.removeUpdates(locListener)
        } catch (e: Exception) {
            // لا شيء
        }
        super.onDestroyView()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            calib.visibility =
                if (accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) View.VISIBLE else View.GONE
        }
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                handleMatrix(rot)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (rotSensor != null) return
                for (i in 0..2) grav[i] = if (haveGrav) grav[i] + 0.15f * (e.values[i] - grav[i]) else e.values[i]
                haveGrav = true
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                if (rotSensor != null) return
                for (i in 0..2) geo[i] = if (haveGeo) geo[i] + 0.15f * (e.values[i] - geo[i]) else e.values[i]
                haveGeo = true
                if (haveGrav && SensorManager.getRotationMatrix(rot, null, grav, geo)) handleMatrix(rot)
            }
        }
    }

    private fun handleMatrix(r: FloatArray) {
        // الجوال شبه عمودي: نغيّر محاور الإحداثيات ليبقى الاتجاه صحيحاً
        val m = if (abs(r[8]) < 0.6f) {
            SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, rot2)
            rot2
        } else {
            r
        }
        SensorManager.getOrientation(m, ori)
        var az = Math.toDegrees(ori[0].toDouble()).toFloat() + declination
        az = (az % 360f + 360f) % 360f
        heading = az
        compass.heading = az

        val diff = ((bearing - az + 540f) % 360f) - 180f
        val a = abs(diff)
        val wasAligned = aligned
        aligned = if (aligned) a <= 6f else a <= 3f
        compass.aligned = aligned
        if (aligned && !wasAligned) {
            val now = SystemClock.uptimeMillis()
            if (now - lastAlignVibe > 2500L) {
                lastAlignVibe = now
                Haptics.aligned(requireContext())
            }
        }
        updateStatus()
    }

    private fun updateStatus() {
        if (!isAdded || view == null) return
        val diff = ((bearing - heading + 540f) % 360f) - 180f
        val text = when {
            !compass.hasSensor -> "الجهاز لا يحتوي حسّاس بوصلة"
            aligned -> "أنت باتجاه القبلة ✓"
            diff > 0 -> "دُر يميناً " + arabicNum(abs(diff).roundToInt()) + "°"
            else -> "دُر يساراً " + arabicNum(abs(diff).roundToInt()) + "°"
        }
        if (text != lastStatus) {
            lastStatus = text
            status.text = text
            status.setTextColor(
                ContextCompat.getColor(requireContext(), if (aligned) R.color.ok else R.color.muted)
            )
        }
    }
}
