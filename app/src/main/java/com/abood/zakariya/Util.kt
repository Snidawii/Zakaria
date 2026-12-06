package com.abood.zakariya

import android.view.View
import androidx.fragment.app.Fragment
import java.time.ZonedDateTime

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

/** وقت بالساعة والدقيقة بأرقام عربية: ١٢ ساعة (ص/م) أو ٢٤ ساعة. */
fun fmtClock(h: Int, m: Int, h24: Boolean): String {
    val mm = m.toString().padStart(2, '0')
    return if (h24) {
        arabicDigits(h.toString().padStart(2, '0') + ":" + mm)
    } else {
        val hh = if (h % 12 == 0) 12 else h % 12
        arabicDigits("$hh:$mm") + (if (h < 12) " ص" else " م")
    }
}

fun fmtZoned(z: ZonedDateTime, h24: Boolean): String = fmtClock(z.hour, z.minute, h24)

fun use24h(): Boolean = Store.sp.getBoolean("p_24h", false)

/** زر القائمة (≡) في رأس الصفحة يفتح القائمة الجانبية. */
fun Fragment.wireMenu(root: View) {
    root.findViewById<View>(R.id.menuBtn)?.setOnClickListener {
        (activity as? MainActivity)?.openDrawer()
    }
}
