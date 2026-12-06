package com.abood.zakariya

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * حساب مواقيت الصلاة فلكياً على الجهاز (بدون إنترنت) لأي مكان في العالم.
 * المعادلات من طريقة PrayTimes.org، والقيم الافتراضية للأردن (فجر وعشاء ١٨°)
 * مع ارتفاع المدينة وإسقاط الثواني، وقد طابقنا بها جدول طقس العرب للزرقاء.
 */
object PrayerCalc {

    class Method(val id: String, val name: String, val fajr: Double, val isha: Double, val ishaMin: Int = 0) {
        fun describe(): String =
            if (ishaMin > 0) "فجر ${fmtAngle(fajr)}° · عشاء بعد المغرب بـ$ishaMin دقيقة"
            else "فجر ${fmtAngle(fajr)}° · عشاء ${fmtAngle(isha)}°"

        private fun fmtAngle(a: Double): String =
            if (a == Math.floor(a)) a.toInt().toString() else a.toString()
    }

    val METHODS = listOf(
        Method("jordan", "الأردن / الأوقاف", 18.0, 18.0),
        Method("mwl", "رابطة العالم الإسلامي", 18.0, 17.0),
        Method("egypt", "الهيئة المصرية العامة للمساحة", 19.5, 17.5),
        Method("makkah", "أم القرى (مكة المكرمة)", 18.5, 0.0, 90),
        Method("karachi", "جامعة العلوم الإسلامية، كراتشي", 18.0, 18.0),
        Method("isna", "أمريكا الشمالية (ISNA)", 15.0, 15.0),
        Method("kuwait", "الكويت", 18.0, 17.5),
        Method("qatar", "قطر", 18.0, 0.0, 90),
        Method("singapore", "سنغافورة (MUIS)", 20.0, 18.0),
        Method("turkey", "تركيا (ديانت)", 18.0, 17.0),
        Method("dubai", "دبي", 18.2, 18.2)
    )

    val NAMES = arrayOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")

    /** يرجع الطريقة المختارة، أو الطريقة المناسبة لبلد الموقع عند "تلقائي". */
    fun methodFor(id: String, cc: String): Method {
        if (id != "auto") METHODS.firstOrNull { it.id == id }?.let { return it }
        val mid = when (cc.uppercase()) {
            "JO", "PS" -> "jordan"
            "SA" -> "makkah"
            "EG" -> "egypt"
            "PK", "IN", "BD", "AF" -> "karachi"
            "US", "CA" -> "isna"
            "KW" -> "kuwait"
            "QA" -> "qatar"
            "SG", "MY", "ID", "BN" -> "singapore"
            "TR" -> "turkey"
            "AE" -> "dubai"
            else -> "mwl"
        }
        return METHODS.first { it.id == mid }
    }

    // ---------- الرياضيات (بالدرجات) ----------

    private fun rad(d: Double) = Math.toRadians(d)
    private fun dsin(d: Double) = sin(rad(d))
    private fun dcos(d: Double) = cos(rad(d))
    private fun dtan(d: Double) = tan(rad(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun darccot(x: Double) = Math.toDegrees(atan(1.0 / x))
    private fun fixa(a: Double): Double = ((a % 360.0) + 360.0) % 360.0
    private fun fixh(a: Double): Double = ((a % 24.0) + 24.0) % 24.0

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    /** يرجع [الميل, معادلة الزمن]. */
    private fun sunPos(jd: Double): DoubleArray {
        val dd = jd - 2451545.0
        val g = fixa(357.529 + 0.98560028 * dd)
        val q = fixa(280.459 + 0.98564736 * dd)
        val l = fixa(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * dd
        val ra = fixh(darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = darcsin(dsin(e) * dsin(l))
        return doubleArrayOf(decl, eqt)
    }

    private fun mid(jd: Double, t: Double): Double = fixh(12 - sunPos(jd + t)[1])

    private fun angleTime(jd: Double, lat: Double, ang: Double, t: Double, ccw: Boolean): Double {
        val decl = sunPos(jd + t)[0]
        val noon = mid(jd, t)
        val term = (-dsin(ang) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
        if (term.isNaN() || term > 1 || term < -1) return Double.NaN
        val v = darccos(term) / 15.0
        return noon + (if (ccw) -v else v)
    }

    private fun asrTime(jd: Double, lat: Double, factor: Double, t: Double): Double {
        val decl = sunPos(jd + t)[0]
        val ang = -darccot(factor + dtan(abs(lat - decl)))
        return angleTime(jd, lat, ang, t, false)
    }

    /**
     * يحسب الأوقات بالساعات المحلية (قد تكون NaN في المناطق القطبية).
     * الترتيب: فجر، شروق، ظهر، عصر، مغرب، عشاء.
     */
    private fun hours(
        y: Int, m: Int, d: Int, lat: Double, lon: Double, tz: Double,
        fajrA: Double, ishaA: Double, ishaMin: Int, asrF: Double, horizon: Double
    ): DoubleArray {
        val jd = julian(y, m, d) - lon / (15 * 24.0)
        var tf = 5 / 24.0
        var ts = 6 / 24.0
        var td = 12 / 24.0
        var ta = 13 / 24.0
        var tss = 18 / 24.0
        var ti = 18 / 24.0
        var fa = Double.NaN
        var sr = Double.NaN
        var dh = Double.NaN
        var asr = Double.NaN
        var ss = Double.NaN
        var isha = Double.NaN
        for (iter in 0 until 2) {
            fa = angleTime(jd, lat, fajrA, tf, true)
            sr = angleTime(jd, lat, horizon, ts, true)
            dh = mid(jd, td)
            asr = asrTime(jd, lat, asrF, ta)
            ss = angleTime(jd, lat, horizon, tss, false)
            isha = if (ishaMin > 0) ss else angleTime(jd, lat, ishaA, ti, false)
            if (!fa.isNaN()) tf = fa / 24
            if (!sr.isNaN()) ts = sr / 24
            td = dh / 24
            if (!asr.isNaN()) ta = asr / 24
            if (!ss.isNaN()) tss = ss / 24
            if (!isha.isNaN()) ti = isha / 24
        }
        val shift = tz - lon / 15.0
        fa += shift
        sr += shift
        dh += shift
        asr += shift
        ss += shift
        isha += shift
        // المغرب = الغروب. العشاء بالدقائق = المغرب + المدة.
        if (ishaMin > 0) isha = ss + ishaMin / 60.0

        // خطوط العرض العالية: لا نترك الفجر والعشاء يبتعدان أكثر من نسبة من الليل (زاوية/٦٠)
        if (!sr.isNaN() && !ss.isNaN()) {
            val night = fixh(sr - ss)
            val pf = fajrA / 60.0 * night
            if (fa.isNaN() || fixh(sr - fa) > pf) fa = sr - pf
            if (ishaMin == 0) {
                val pi = ishaA / 60.0 * night
                if (isha.isNaN() || fixh(isha - ss) > pi) isha = ss + pi
            }
        }
        return doubleArrayOf(fa, sr, dh, asr, ss, isha)
    }

    /**
     * أوقات يوم كاملة بتوقيت منطقة المكان. العنصر null = لا يوجد وقت (مناطق قطبية).
     */
    fun forDate(date: LocalDate, place: Place): Array<ZonedDateTime?> {
        val sp = Store.sp
        val zone = place.zone()
        val method = methodFor(sp.getString("pm_method", "auto") ?: "auto", place.cc)
        val asrF = if (sp.getInt("pm_asr", 0) == 1) 2.0 else 1.0
        val nearest = sp.getInt("pm_round", 0) == 1
        val horizon = if (sp.getBoolean("pm_elev", true) && place.elev > 0.0)
            0.833 + 0.0347 * sqrt(place.elev) else 0.833
        val noon = date.atTime(12, 0).atZone(zone)
        val tz = zone.rules.getOffset(noon.toInstant()).totalSeconds / 3600.0

        val h = hours(
            date.year, date.monthValue, date.dayOfMonth, place.lat, place.lon, tz,
            method.fajr, method.isha, method.ishaMin, asrF, horizon
        )
        val out = arrayOfNulls<ZonedDateTime>(6)
        val start = LocalDateTime.of(date, java.time.LocalTime.MIDNIGHT)
        for (i in 0 until 6) {
            val v = h[i]
            if (v.isNaN()) continue
            val mins = floor(v * 60.0 + (if (nearest) 0.5 else 0.000001)).toLong() +
                sp.getInt("pm_off_$i", 0)
            out[i] = start.plusMinutes(mins).atZone(zone)
        }
        return out
    }
}
