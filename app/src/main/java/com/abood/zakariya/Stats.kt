package com.abood.zakariya

import java.time.LocalDate

/** إحصائيات التسبيح اليومية. تُخزَّن كل يوم بمفتاح d_yyyyMMdd. */
object Stats {

    private fun key(d: LocalDate): String = "d_" + d.toString().replace("-", "")

    fun add(n: Int = 1) {
        val sp = Store.sp
        val k = key(LocalDate.now())
        sp.edit().putInt(k, sp.getInt(k, 0) + n).apply()
    }

    fun on(d: LocalDate): Int = Store.sp.getInt(key(d), 0)

    fun today(): Int = on(LocalDate.now())

    fun lastDays(n: Int): List<Pair<LocalDate, Int>> {
        val today = LocalDate.now()
        val out = ArrayList<Pair<LocalDate, Int>>()
        for (i in n - 1 downTo 0) {
            val d = today.minusDays(i.toLong())
            out.add(Pair(d, on(d)))
        }
        return out
    }

    fun sum(n: Int): Int = lastDays(n).sumOf { it.second }

    /** عدد الأيام المتتالية التي سبّحت فيها (اليوم لا يكسر السلسلة إن لم تبدأ بعد). */
    fun streak(): Int {
        var d = LocalDate.now()
        if (on(d) == 0) d = d.minusDays(1)
        var s = 0
        while (on(d) > 0 && s < 5000) {
            s++
            d = d.minusDays(1)
        }
        return s
    }

    fun best(): Int {
        var b = 0
        for ((k, v) in Store.sp.all) {
            if (k.startsWith("d_") && v is Int && v > b) b = v
        }
        return b
    }

    fun activeDays(): Int = Store.sp.all.count { it.key.startsWith("d_") && (it.value as? Int ?: 0) > 0 }
}
