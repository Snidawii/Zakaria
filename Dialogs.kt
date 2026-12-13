package com.abood.zakariya

import android.content.Context
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

object Dialogs {

    private fun scroll(ctx: Context, text: String): ScrollView {
        val d = ctx.resources.displayMetrics.density
        val sv = ScrollView(ctx)
        val t = TextView(ctx)
        t.text = text
        t.textSize = 15f
        t.setLineSpacing(0f, 1.25f)
        t.setPadding((22 * d).toInt(), (10 * d).toInt(), (22 * d).toInt(), (6 * d).toInt())
        sv.addView(t)
        return sv
    }

    fun guide(ctx: Context, onDismiss: (() -> Unit)? = null) {
        val text = """
            • المس الدائرة لتبدأ الجلسة وتبدأ العدّ.

            • أثناء الجلسة تعدّ أزرار الصوت أيضاً، حتى والشاشة مقفلة.

            • اضغط مطوّلاً على الدائرة لإنهاء الجلسة.

            • عند كل ٣٣ تسبيحة اهتزاز أطول وتبدأ دورة جديدة.

            • المس الذكر الظاهر في الأعلى لتبديله، ومن الأيقونتين تضيف ذكراً أو تفتح المكتبة.

            • تقدر تضيف ويدجت للمسبحة وآخر للأذكار على شاشة الجوال الخارجية.

            • كل الصفحات والإعدادات من زر القائمة (≡) في الأعلى.
        """.trimIndent()
        val b = AlertDialog.Builder(ctx)
            .setTitle("طريقة الاستعمال")
            .setView(scroll(ctx, text))
            .setPositiveButton("فهمت", null)
        if (onDismiss != null) b.setOnDismissListener { onDismiss() }
        b.show()
    }

    fun about(ctx: Context) {
        var quranSrc = ""
        try {
            quranSrc = ctx.assets.open("quran_source.txt").bufferedReader().readText().trim()
        } catch (e: Exception) {
            // الملف اختياري
        }
        val text = buildString {
            append("زكريا — مسبحة وقبلة ومواقيت وقرآن.\n\n")
            append("مواقيت الصلاة: تُحسب فلكياً على جهازك لأي مدينة في العالم، بدون إنترنت. ")
            append("الإعدادات الافتراضية للأردن (فجر وعشاء ١٨°) مطابقة لجدول طقس العرب للزرقاء. ")
            append("للمدن الأخرى تُختار الطريقة حسب البلد، ويمكنك تغييرها من الإعدادات. ")
            append("يُنصح بمقارنتها مع جدول جهتك الرسمية.\n\n")
            append("المدن: بيانات GeoNames (geonames.org) برخصة CC-BY 4.0.\n\n")
            append("القرآن الكريم: ")
            append(if (quranSrc.isNotEmpty()) quranSrc else "نص المصحف المضمّن في التطبيق")
            append("\nالتفسير: التفسير الميسّر (مجمع الملك فهد لطباعة المصحف الشريف) عبر مصدر مفتوح، ويُحمَّل وقت البناء.\n")
            append("حدود الصفحات: ترقيم مصحف المدينة من بيانات Tanzil.\n")
            append("الخط: Amiri Quran (رخصة SIL OFL).\n\n")
            append("التلاوة: تُبثّ آية آية من cdn.islamic.network (Islamic Network) وتُحفظ مؤقتاً على جهازك. ")
            append("حقوق التلاوات محفوظة لأصحابها من القرّاء.\n\n")
            append("لا يجمع التطبيق أي بيانات عنك، والموقع يُستعمل داخل جهازك فقط، والإنترنت لتحميل التلاوة والتفسير فقط.")
        }
        AlertDialog.Builder(ctx)
            .setTitle("عن التطبيق والمصادر")
            .setView(scroll(ctx, text))
            .setPositiveButton("حسناً", null)
            .show()
    }
}
