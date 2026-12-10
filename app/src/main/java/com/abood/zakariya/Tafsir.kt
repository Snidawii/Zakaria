package com.abood.zakariya

import android.content.Context

/** التفسير الميسّر: يُحمَّل وقت البناء إلى assets/tafsir_muyassar.txt (surah|ayah|text). */
object Tafsir {

    const val NAME = "التفسير الميسّر"

    private var table: Array<Array<String?>>? = null

    @Synchronized
    fun load(ctx: Context): Boolean {
        if (table != null) return true
        if (!Quran.load(ctx)) return false
        val t = Array(114) { arrayOfNulls<String>(Quran.count(it + 1)) }
        var n = 0
        try {
            ctx.assets.open("tafsir_muyassar.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val l = raw.trim()
                    if (l.isEmpty()) continue
                    val p = l.split('|', limit = 3)
                    if (p.size < 3) continue
                    val s = p[0].trim().toIntOrNull() ?: continue
                    val a = p[1].trim().toIntOrNull() ?: continue
                    if (s !in 1..114 || a !in 1..t[s - 1].size) continue
                    t[s - 1][a - 1] = p[2].trim()
                    n++
                }
            }
        } catch (e: Exception) {
            return false
        }
        if (n < 1000) return false
        table = t
        return true
    }

    fun get(s: Int, a: Int): String? = table?.getOrNull(s - 1)?.getOrNull(a - 1)

    fun source(ctx: Context): String =
        try {
            ctx.assets.open("tafsir_source.txt").bufferedReader().readText().trim()
        } catch (e: Exception) {
            ""
        }
}
