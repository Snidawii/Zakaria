package com.abood.zakariya

import android.content.Context
import kotlin.math.cos
import kotlin.math.sqrt

class City(
    val ar: String,
    val en: String,
    val cc: String,
    val lat: Double,
    val lon: Double,
    val tz: String,
    val pop: Int,
    val elev: Int,
    val key: String
) {
    fun display(): String = if (ar.isNotEmpty()) ar else en
    fun place(): Place = Place(display(), lat, lon, tz, cc, elev.toDouble())
}

/**
 * قاعدة المدن. تُقرأ من assets/cities.txt (تُنزَّل من GeoNames أثناء البناء)،
 * وإذا غابت نستعمل قائمة مدمجة صغيرة.
 * صيغة السطر: عربي|English|رمز الدولة|خط العرض|خط الطول|المنطقة الزمنية|السكان|الارتفاع|أسماء عربية أخرى (;)
 */
object CityDb {

    @Volatile
    private var list: List<City>? = null

    fun all(ctx: Context): List<City> {
        list?.let { return it }
        synchronized(this) {
            list?.let { return it }
            val l = load(ctx.applicationContext)
            list = l
            return l
        }
    }

    private fun mk(
        ar: String, en: String, cc: String, lat: Double, lon: Double,
        tz: String, pop: Int, elev: Int, alts: String = ""
    ): City = City(
        ar, en, cc, lat, lon, tz, pop, elev,
        normalizeArabic("$ar $alts").lowercase() + " " + en.lowercase()
    )

    private fun load(ctx: Context): List<City> {
        val out = ArrayList<City>(30000)
        try {
            ctx.assets.open("cities.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (line.isEmpty() || line[0] == '#') continue
                    val p = line.split("|")
                    if (p.size < 8) continue
                    val la = p[3].toDoubleOrNull() ?: continue
                    val lo = p[4].toDoubleOrNull() ?: continue
                    out.add(
                        mk(
                            p[0].trim(), p[1].trim(), p[2].trim(), la, lo, p[5].trim(),
                            p[6].toIntOrNull() ?: 0, p[7].toIntOrNull() ?: 0,
                            if (p.size > 8) p[8].replace(';', ' ') else ""
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // نستعمل القائمة المدمجة
        }
        if (out.size < 100) {
            out.clear()
            out.addAll(builtin())
        }
        return out
    }

    /** مدن مدمجة تظهر عند فراغ البحث، وتكفي إذا لم تُنزَّل القاعدة الكاملة. */
    fun builtin(): List<City> = listOf(
        mk("الزرقاء", "Zarqa", "JO", 32.0728, 36.0876, "Asia/Amman", 635000, 600),
        mk("عمّان", "Amman", "JO", 31.9454, 35.9284, "Asia/Amman", 1200000, 780, "عمان"),
        mk("إربد", "Irbid", "JO", 32.5556, 35.85, "Asia/Amman", 502000, 620, "اربد"),
        mk("العقبة", "Aqaba", "JO", 29.5321, 35.0063, "Asia/Amman", 148000, 0),
        mk("القدس", "Jerusalem", "PS", 31.7683, 35.2137, "Asia/Jerusalem", 800000, 750),
        mk("دمشق", "Damascus", "SY", 33.5138, 36.2765, "Asia/Damascus", 1700000, 700),
        mk("بيروت", "Beirut", "LB", 33.8938, 35.5018, "Asia/Beirut", 360000, 20),
        mk("بغداد", "Baghdad", "IQ", 33.3152, 44.3661, "Asia/Baghdad", 7000000, 34),
        mk("الرياض", "Riyadh", "SA", 24.7136, 46.6753, "Asia/Riyadh", 5000000, 612),
        mk("مكة المكرمة", "Mecca", "SA", 21.4225, 39.8262, "Asia/Riyadh", 1500000, 277),
        mk("المدينة المنورة", "Medina", "SA", 24.4686, 39.6142, "Asia/Riyadh", 1000000, 608),
        mk("الكويت", "Kuwait City", "KW", 29.3759, 47.9774, "Asia/Kuwait", 60000, 10),
        mk("الدوحة", "Doha", "QA", 25.2854, 51.531, "Asia/Qatar", 950000, 10),
        mk("دبي", "Dubai", "AE", 25.2048, 55.2708, "Asia/Dubai", 3000000, 5),
        mk("القاهرة", "Cairo", "EG", 30.0444, 31.2357, "Africa/Cairo", 9500000, 23),
        mk("إسطنبول", "Istanbul", "TR", 41.0082, 28.9784, "Europe/Istanbul", 15000000, 40, "اسطنبول"),
        mk("لندن", "London", "GB", 51.5074, -0.1278, "Europe/London", 8900000, 11),
        mk("نيويورك", "New York", "US", 40.7128, -74.006, "America/New_York", 8400000, 10)
    )

    fun search(ctx: Context, query: String, limit: Int = 50): List<City> {
        val q = normalizeArabic(query).lowercase()
        val src = all(ctx)
        if (q.isEmpty()) return builtin()
        val starts = ArrayList<City>()
        val others = ArrayList<City>()
        for (c in src) {
            if (!c.key.contains(q)) continue
            val d = normalizeArabic(c.display()).lowercase()
            if (d.startsWith(q)) starts.add(c) else others.add(c)
            if (starts.size + others.size > 600) break
        }
        starts.sortByDescending { it.pop }
        others.sortByDescending { it.pop }
        val res = ArrayList<City>(limit)
        res.addAll(starts)
        res.addAll(others)
        return if (res.size > limit) res.subList(0, limit) else res
    }

    /** أقرب مدينة مع المسافة التقريبية بالكيلومتر. */
    fun nearest(ctx: Context, lat: Double, lon: Double): Pair<City, Double>? {
        var best: City? = null
        var bestD = Double.MAX_VALUE
        val k = cos(Math.toRadians(lat))
        for (c in all(ctx)) {
            val dy = c.lat - lat
            val dx = (c.lon - lon) * k
            val d = dx * dx + dy * dy
            if (d < bestD) {
                bestD = d
                best = c
            }
        }
        val b = best ?: return null
        return Pair(b, sqrt(bestD) * 111.2)
    }
}
