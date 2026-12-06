package com.abood.zakariya

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.time.ZoneId

data class Place(
    val name: String,
    val lat: Double,
    val lon: Double,
    val tz: String,
    val cc: String,
    val elev: Double
) {
    fun zone(): ZoneId = try {
        ZoneId.of(tz)
    } catch (e: Exception) {
        ZoneId.systemDefault()
    }
}

/** الموقع المشترك بين القبلة والمواقيت والتنبيهات. */
object Loc {

    val DEFAULT = Place("الزرقاء", 32.0728, 36.0876, "Asia/Amman", "JO", 600.0)

    private val listeners = mutableListOf<() -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    fun current(): Place {
        val sp = Store.sp
        val la = sp.getString("loc_lat", null)?.toDoubleOrNull()
        val lo = sp.getString("loc_lon", null)?.toDoubleOrNull()
        if (la == null || lo == null) return DEFAULT
        return Place(
            sp.getString("loc_name", "") ?: "",
            la, lo,
            sp.getString("loc_tz", "") ?: "",
            sp.getString("loc_cc", "") ?: "",
            (sp.getString("loc_elev", "0") ?: "0").toDoubleOrNull() ?: 0.0
        )
    }

    var manual: Boolean
        get() = Store.sp.getBoolean("loc_manual", false)
        set(v) {
            Store.sp.edit().putBoolean("loc_manual", v).apply()
        }

    fun set(p: Place, manual: Boolean) {
        Store.sp.edit()
            .putString("loc_lat", p.lat.toString())
            .putString("loc_lon", p.lon.toString())
            .putString("loc_name", p.name)
            .putString("loc_tz", p.tz)
            .putString("loc_cc", p.cc)
            .putString("loc_elev", p.elev.toString())
            .putBoolean("loc_manual", manual)
            .apply()
        for (l in listeners.toList()) l()
        try {
            Notifier.scheduleAll(Store.appContext)
        } catch (e: Exception) {
            // التنبيهات اختيارية
        }
    }

    fun addListener(l: () -> Unit) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    private val gpsListener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            applyGps(Store.appContext, l)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private fun applyGps(ctx: Context, l: Location) {
        if (manual) return
        Thread {
            val near = try {
                CityDb.nearest(ctx, l.latitude, l.longitude)
            } catch (e: Exception) {
                null
            }
            val city = near?.first
            val km = near?.second ?: 1e9
            val name = if (city != null && km < 40.0) city.display() else "موقعك الحالي"
            val cc = if (city != null && km < 300.0) city.cc else ""
            val elev = when {
                l.hasAltitude() && l.altitude > -300.0 && l.altitude < 5000.0 -> l.altitude
                city != null && km < 40.0 -> city.elev.toDouble()
                else -> 0.0
            }
            val p = Place(name, l.latitude, l.longitude, ZoneId.systemDefault().id, cc, elev)
            main.post { if (!manual) set(p, false) }
        }.start()
    }

    /** يرجع رسالة خطأ أو null. الإذن يجب أن يكون ممنوحاً. */
    @Suppress("DEPRECATION", "MissingPermission")
    fun fetchGps(ctx: Context): String? {
        val m = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return "خدمة الموقع غير متاحة"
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
            if (best != null) applyGps(ctx, best)
            m.removeUpdates(gpsListener)
            var asked = false
            for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
                if (m.isProviderEnabled(p)) {
                    m.requestSingleUpdate(p, gpsListener, Looper.getMainLooper())
                    asked = true
                    break
                }
            }
            if (!asked && best == null) return "فعّل خدمة الموقع (GPS) من إعدادات الجوال"
        } catch (e: Exception) {
            return "تعذّر تحديد الموقع"
        }
        return null
    }
}

/** طلب إذن الموقع ثم تحديد الموقع. يُنشأ كحقل في الـActivity. */
class GpsHelper(private val act: ComponentActivity) {

    private val launcher =
        act.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
            if (r.values.any { it }) {
                go()
            } else {
                Toast.makeText(
                    act,
                    "بدون إذن الموقع اختر مدينتك يدوياً من القائمة",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private fun has(): Boolean =
        ContextCompat.checkSelfPermission(act, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(act, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun use() {
        Loc.manual = false
        if (has()) {
            go()
        } else {
            launcher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    private fun go() {
        val err = Loc.fetchGps(act)
        if (err != null) Toast.makeText(act, err, Toast.LENGTH_LONG).show()
    }
}
