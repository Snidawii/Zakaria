package com.abood.zakariya

import android.content.Context

data class Dhikr(
    val category: String,
    val text: String,
    val source: String,
    val custom: Boolean = false
)

/** مكتبة الأذكار: تُقرأ من ملف assets/adhkar.txt، ويُضاف إليها ما يكتبه المستخدم. */
object Library {

    private var cached: List<Dhikr>? = null

    fun builtin(ctx: Context): List<Dhikr> {
        val existing = cached
        if (existing != null) return existing
        val list = ArrayList<Dhikr>()
        try {
            ctx.assets.open("adhkar.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val l = line.trim()
                    if (l.isEmpty() || l.startsWith("#")) continue
                    val p = l.split("|")
                    if (p.size >= 2) {
                        val src = if (p.size > 2) p[2].trim() else ""
                        list.add(Dhikr(p[0].trim(), p[1].trim(), src))
                    }
                }
            }
        } catch (e: Exception) {
            // إذا تعذّرت القراءة نكمل بقائمة فارغة
        }
        cached = list
        return list
    }

    fun all(): List<Dhikr> = Store.customList() + builtin(Store.appContext)
}
