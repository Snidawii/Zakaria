package com.abood.zakariya

import android.content.Context

data class Dhikr(
    val category: String,
    val text: String,
    val source: String,
    val custom: Boolean = false,
    /** عدد التكرار (نص جاهز للعرض) */
    val count: String = "",
    /** فضل الذكر */
    val fadl: String = ""
) {
    /** سطر العدد والفضل للعرض تحت الذكر. */
    fun extra(): String {
        val parts = ArrayList<String>()
        if (count.isNotEmpty()) parts.add("العدد: " + count)
        if (fadl.isNotEmpty()) parts.add("الفضل: " + fadl)
        return parts.joinToString("\n")
    }
}

/** مكتبة الأذكار: تُقرأ من ملف assets/adhkar.txt، ويُضاف إليها ما يكتبه المستخدم. */
object Library {

    private var cached: List<Dhikr>? = null

    fun builtin(ctx: Context): List<Dhikr> {
        val existing = cached
        if (existing != null) return existing
        val list = ArrayList<Dhikr>()
        val seen = HashSet<String>()
        for (name in arrayOf("adhkar2.txt", "adhkar.txt")) {
            try {
                ctx.assets.open(name).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        val l = line.trim()
                        if (l.isEmpty() || l.startsWith("#")) continue
                        val p = l.split("|")
                        if (p.size >= 2 && seen.add(p[1].trim())) {
                            list.add(
                                Dhikr(
                                    p[0].trim(), p[1].trim(),
                                    if (p.size > 2) p[2].trim() else "",
                                    false,
                                    if (p.size > 3) p[3].trim() else "",
                                    if (p.size > 4) p[4].trim() else ""
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                // الملف اختياري
            }
        }
        cached = list
        return list
    }

    fun all(): List<Dhikr> = Store.customList() + builtin(Store.appContext)
}
