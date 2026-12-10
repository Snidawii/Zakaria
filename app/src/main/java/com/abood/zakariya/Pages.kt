package com.abood.zakariya

import android.content.Context

/** حدود صفحات مصحف المدينة (٦٠٤ صفحة). تُقرأ من assets/pages.txt: page|surah|ayah. */
object Pages {

    const val TOTAL = 604

    private var startAbs: IntArray? = null
    private val cum = IntArray(116) // cum[s] = عدد الآيات قبل السورة s

    private fun abs(s: Int, a: Int): Int = cum[s] + a

    @Synchronized
    fun load(ctx: Context): Boolean {
        if (startAbs != null) return true
        if (!Quran.load(ctx)) return false
        var c = 0
        for (s in 1..114) {
            cum[s] = c
            c += Quran.count(s)
        }
        val arr = IntArray(TOTAL)
        var n = 0
        try {
            ctx.assets.open("pages.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val l = raw.trim()
                    if (l.isEmpty() || l.startsWith("#")) continue
                    val p = l.split('|')
                    if (p.size < 3) continue
                    val pg = p[0].trim().toIntOrNull() ?: continue
                    val s = p[1].trim().toIntOrNull() ?: continue
                    val a = p[2].trim().toIntOrNull() ?: continue
                    if (pg != n + 1 || pg > TOTAL || s !in 1..114 || a !in 1..Quran.count(s)) return@useLines
                    arr[n++] = abs(s, a)
                }
            }
        } catch (e: Exception) {
            return false
        }
        if (n != TOTAL) return false
        startAbs = arr
        return true
    }

    fun available(): Boolean = startAbs != null

    private fun at(abs: Int): Pair<Int, Int> {
        var s = 114
        while (s > 1 && cum[s] >= abs) s--
        return Pair(s, abs - cum[s])
    }

    /** رقم الصفحة التي فيها الآية. */
    fun pageOf(s: Int, a: Int): Int {
        val st = startAbs ?: return 1
        val x = abs(s, a)
        var lo = 0
        var hi = TOTAL - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (st[mid] <= x) lo = mid else hi = mid - 1
        }
        return lo + 1
    }

    /** كل آيات الصفحة بالترتيب. */
    fun items(page: Int): List<QuoteRenderer.Item> {
        val st = startAbs ?: return emptyList()
        val p = page.coerceIn(1, TOTAL)
        val from = st[p - 1]
        val to = if (p == TOTAL) cum[114] + Quran.count(114) else st[p] - 1
        val out = ArrayList<QuoteRenderer.Item>()
        for (x in from..to) {
            val (s, a) = at(x)
            out.add(QuoteRenderer.Item(s, a))
        }
        return out
    }

    /** أسماء السور الموجودة في الصفحة. */
    fun surahsOf(items: List<QuoteRenderer.Item>): List<Int> = items.map { it.s }.distinct()
}
