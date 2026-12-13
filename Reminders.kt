package com.abood.zakariya

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** تذكيرات التسبيح: رسائل من assets/reminders.txt بأوقات عشوائية ثابتة لكل يوم. */
object Reminders {

    class Msg(val text: String, val source: String, val count: String = "", val fadl: String = "") {
        /** يظهر السطر الأول في الإشعار المطوي، والباقي عند فتحه. */
        fun body(): String {
            val sb = StringBuilder(text)
            if (source.isNotEmpty()) sb.append("\n— ").append(source)
            if (count.isNotEmpty()) sb.append("\nالعدد: ").append(count)
            if (fadl.isNotEmpty()) sb.append("\n").append(fadl)
            return sb.toString()
        }
    }

    private var cached: List<Msg>? = null

    fun messages(ctx: Context): List<Msg> {
        cached?.let { return it }
        val out = ArrayList<Msg>()
        try {
            ctx.assets.open("reminders.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val l = line.trim()
                    if (l.isEmpty() || l.startsWith("#")) continue
                    val p = l.split("|")
                    out.add(Msg(p[0].trim(), if (p.size > 1) p[1].trim() else ""))
                }
            }
        } catch (e: Exception) {
            // نكمل بقائمة احتياطية
        }
        // أذكار المكتبة القصيرة التي لها عدد وفضل، فتناسب حجم الإشعار
        try {
            for (d in Library.builtin(ctx)) {
                if (d.count.isNotEmpty() && d.fadl.isNotEmpty() && d.text.length <= 170 && d.fadl.length <= 140) {
                    out.add(Msg(d.text, d.source, d.count, d.fadl))
                }
            }
        } catch (e: Exception) {
            // نكتفي بالرسائل الأساسية
        }
        if (out.isEmpty()) out.add(Msg("سبحان الله وبحمده، سبحان الله العظيم", ""))
        cached = out
        return out
    }

    private fun seed(): Int {
        val sp = Store.sp
        var s = sp.getInt("rm_seed", -1)
        if (s < 0) {
            s = (Math.random() * 1_000_000).toInt()
            sp.edit().putInt("rm_seed", s).apply()
        }
        return s
    }

    /** أوقات تذكيرات يوم معيّن. تتجنب ±١٥ دقيقة من الصلوات وتحافظ على فاصل بينها. */
    fun times(date: LocalDate, zone: ZoneId, prayers: Array<ZonedDateTime?>): List<ZonedDateTime> {
        val sp = Store.sp
        val n = sp.getInt("rm_n", 3).coerceIn(1, 6)
        val from = sp.getInt("rm_from", 540)
        var to = sp.getInt("rm_to", 1260)
        if (to - from < 60) to = from + 60
        val rnd = java.util.Random(date.toEpochDay() * 31L + seed())
        val busy = ArrayList<Int>()
        for (p in prayers) if (p != null) busy.add(p.hour * 60 + p.minute)
        val seg = (to - from).toFloat() / n
        val out = ArrayList<ZonedDateTime>()
        for (i in 0 until n) {
            val base = from + seg * (0.1f + 0.8f * rnd.nextFloat()) + seg * i
            var m = base.toInt()
            for (shift in intArrayOf(0, 20, -20, 40, -40)) {
                val c = base.toInt() + shift
                if (c < from || c > to) continue
                if (busy.none { abs(it - c) < 15 }) {
                    m = c
                    break
                }
            }
            m = m.coerceIn(0, 1439)
            out.add(date.atTime(m / 60, m % 60).atZone(zone))
        }
        return out
    }

    fun message(ctx: Context, date: LocalDate, i: Int): Msg {
        val list = messages(ctx)
        val n = Store.sp.getInt("rm_n", 3).coerceIn(1, 6)
        val idx = Math.floorMod(date.toEpochDay() * n + i + seed(), list.size.toLong()).toInt()
        return list[idx]
    }
}
