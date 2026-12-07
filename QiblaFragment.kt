package com.abood.zakariya

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** صفحة القبلة: بوصلة تعمل بدون إنترنت، وإذا لا يوجد حسّاس تعرض الاتجاه ثابتاً. */
class QiblaFragment : Fragment(R.layout.fragment_qibla), SensorEventListener {

    private val kaabaLat = 21.422487
    private val kaabaLon = 39.826206

    private lateinit var compass: CompassView
    private lateinit var status: TextView
    private lateinit var deg: TextView
    private lateinit var dist: TextView
    private lateinit var locText: TextView
    private lateinit var calib: View
    private lateinit var onboard: View

    private var lat = Loc.DEFAULT.lat
    private var lon = Loc.DEFAULT.lon
    private var label = Loc.DEFAULT.name
    private lateinit var staticBox: TextView
    private val locListener: () -> Unit = { if (isAdded && view != null) loadPlace() }
    private var bearing = 0f
    private var declination = 0f

    private var sm: SensorManager? = null
    private var rotSensor: Sensor? = null
    private var geoRotSensor: Sensor? = null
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

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        wireMenu(view)
        compass = view.findViewById(R.id.compass)
        status = view.findViewById(R.id.qStatus)
        deg = view.findViewById(R.id.qDeg)
        dist = view.findViewById(R.id.qDist)
        locText = view.findViewById(R.id.qLoc)
        calib = view.findViewById(R.id.qCalib)
        onboard = view.findViewById(R.id.qOnboard)
        staticBox = view.findViewById(R.id.qStatic)

        val main = activity as? MainActivity
        view.findViewById<View>(R.id.qGpsBtn).setOnClickListener { main?.gps?.use() }
        view.findViewById<View>(R.id.qCityBtn).setOnClickListener {
            if (main != null) CityPicker.show(main as AppCompatActivity, main.gps)
        }
        view.findViewById<TextView>(R.id.qStart).also { it.isSelected = true }.setOnClickListener {
            Store.sp.edit().putBoolean("q_onboard", true).apply()
            onboard.visibility = View.GONE
            main?.gps?.use()
        }
        view.findViewById<View>(R.id.qSkip).setOnClickListener {
            Store.sp.edit().putBoolean("q_onboard", true).apply()
            onboard.visibility = View.GONE
        }

        val ctx = requireContext()
        sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        geoRotSensor = sm?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        accSensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magSensor = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        compass.hasSensor = rotSensor != null || geoRotSensor != null ||
            (accSensor != null && magSensor != null)

        if (!Store.sp.getBoolean("q_onboard", false)) onboard.visibility = View.VISIBLE
        loadPlace()
    }

    private fun loadPlace() {
        val p = Loc.current()
        lat = p.lat
        lon = p.lon
        label = p.name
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
        if (!compass.hasSensor) {
            staticBox.visibility = View.VISIBLE
            staticBox.text = "اتجاه القبلة من " + label + ":\n" +
                arabicNum(bearing.roundToInt()) + "° من الشمال (" + directionName(bearing) + ")\n" +
                "المسافة إلى الكعبة: " + arabicDigits(groupThousands(km.roundToInt())) + " كم\n" +
                "جوالك بدون حسّاس بوصلة، فاستعمل بوصلة حقيقية أو الشمس للتوجّه."
        } else {
            staticBox.visibility = View.GONE
        }
        updateStatus()
    }

    private fun directionName(b: Float): String {
        val names = arrayOf("الشمال", "الشمال الشرقي", "الشرق", "الجنوب الشرقي", "الجنوب", "الجنوب الغربي", "الغرب", "الشمال الغربي")
        return names[(((b + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)]
    }

    private fun groupThousands(n: Int): String =
        n.toString().reversed().chunked(3).joinToString("٬").reversed()

    // ---------- الحسّاسات ----------

    private var resumedFlag = false

    private fun shouldRun(): Boolean = resumedFlag && !isHidden

    private fun rotationSensor(): Sensor? = rotSensor ?: geoRotSensor

    private fun updateSensors() {
        val m = sm ?: return
        if (shouldRun() && !registered) {
            val rs = rotationSensor()
            if (rs != null) {
                m.registerListener(this, rs, SensorManager.SENSOR_DELAY_GAME)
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
        Loc.addListener(locListener)
        loadPlace()
        updateSensors()
    }

    override fun onPause() {
        resumedFlag = false
        Loc.removeListener(locListener)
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
            Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                handleMatrix(rot)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (rotationSensor() != null) return
                for (i in 0..2) grav[i] = if (haveGrav) grav[i] + 0.15f * (e.values[i] - grav[i]) else e.values[i]
                haveGrav = true
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                if (rotationSensor() != null) return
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
            !compass.hasSensor -> "لا يوجد حسّاس بوصلة · الاتجاه أدناه ثابت"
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
