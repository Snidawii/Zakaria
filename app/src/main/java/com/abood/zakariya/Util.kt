package com.abood.zakariya

fun arabicDigits(s: String): String =
    s.map { if (it in '0'..'9') "٠١٢٣٤٥٦٧٨٩"[it - '0'] else it }.joinToString("")

fun arabicNum(n: Int): String = arabicDigits(n.toString())

fun westernDigits(s: String): String =
    s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")

private val diacritics = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")

/** يزيل التشكيل ويوحّد بعض الحروف حتى يعمل البحث بدون تشكيل. */
fun normalizeArabic(s: String): String =
    s.replace(diacritics, "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ٱ', 'ا')
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .trim()
