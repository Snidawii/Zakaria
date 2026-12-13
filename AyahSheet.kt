package com.abood.zakariya

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

/** قائمة سفلية تظهر عند الضغط المطوّل على آية: إجراءات سريعة وخيارات التفسير والصفحة. */
object AyahSheet {

    fun show(act: Activity, s: Int, a: Int) {
        val d = act.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        fun col(id: Int) = ContextCompat.getColor(act, id)

        val dialog = Dialog(act)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(act)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setBackgroundResource(R.drawable.sheet_bg)
        root.setPadding(dp(16), dp(10), dp(16), dp(18))

        // مقبض
        val grab = View(act)
        grab.setBackgroundColor(col(R.color.line))
        root.addView(grab, LinearLayout.LayoutParams(dp(42), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(10)
        })

        // الرأس: المرجع + إغلاق
        val head = LinearLayout(act)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val ref = TextView(act)
        ref.text = "سورة " + Quran.surahName(s) + " · الآية " + arabicNum(a)
        ref.textSize = 14f
        ref.setTextColor(col(R.color.gold))
        head.addView(ref, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val close = TextView(act)
        close.text = "✕"
        close.textSize = 20f
        close.setTextColor(col(R.color.muted))
        close.setPadding(dp(10), dp(4), dp(10), dp(4))
        close.setOnClickListener { dialog.dismiss() }
        head.addView(close)
        root.addView(head)

        // نص الآية
        val ayah = TextView(act)
        ayah.text = Quran.text(s, a) + " ﴿" + arabicNum(a) + "﴾"
        ayah.typeface = Quran.typeface(act)
        ayah.textSize = 24f
        ayah.gravity = Gravity.CENTER
        ayah.setLineSpacing(0f, 1.4f)
        ayah.maxLines = 4
        ayah.ellipsize = TextUtils.TruncateAt.END
        ayah.setTextColor(col(R.color.fg))
        ayah.setPadding(dp(4), dp(10), dp(4), dp(14))
        root.addView(ayah)

        // أزرار سريعة
        val tiles = LinearLayout(act)
        tiles.orientation = LinearLayout.HORIZONTAL
        fun tile(icon: Int, label: String, onClick: () -> Unit) {
            val t = LinearLayout(act)
            t.orientation = LinearLayout.VERTICAL
            t.gravity = Gravity.CENTER
            t.setBackgroundResource(R.drawable.card_bg)
            t.setPadding(dp(4), dp(12), dp(4), dp(10))
            t.setOnClickListener {
                dialog.dismiss()
                onClick()
            }
            val iv = ImageView(act)
            iv.setImageResource(icon)
            iv.setColorFilter(col(R.color.gold))
            t.addView(iv, LinearLayout.LayoutParams(dp(28), dp(28)))
            val tv = TextView(act)
            tv.text = label
            tv.textSize = 12f
            tv.gravity = Gravity.CENTER
            tv.setTextColor(col(R.color.fg))
            tv.setPadding(0, dp(6), 0, 0)
            t.addView(tv)
            tiles.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(4), 0, dp(4), 0)
            })
        }
        tile(R.drawable.ic_p_play, "تلاوة") { Recitation.start(act, s, a) }
        tile(R.drawable.ic_a_copy, "نسخ") { copy(act, s, a) }
        tile(R.drawable.ic_a_share, "مشاركة") { shareText(act, s, a) }
        tile(R.drawable.ic_a_image, "اقتباس") {
            act.startActivity(Intent(act, QuoteActivity::class.java).putExtra("s", s).putExtra("a", a))
        }
        tile(R.drawable.ic_a_mark, "علامة") {
            Store.sp.edit().putInt("q_last_s", s).putInt("q_last_a", a).apply()
            (act as? QuranReaderActivity)?.markSet = true
            Toast.makeText(act, "تم حفظ العلامة، تجدها في «متابعة القراءة»", Toast.LENGTH_LONG).show()
        }
        root.addView(tiles)

        // العنوان
        val h = TextView(act)
        h.text = "التفسير والصفحة"
        h.textSize = 16f
        h.setTypeface(h.typeface, android.graphics.Typeface.BOLD)
        h.setTextColor(col(R.color.fg))
        h.setPadding(dp(4), dp(18), 0, dp(8))
        root.addView(h)

        // قائمة الخيارات
        val list = LinearLayout(act)
        list.orientation = LinearLayout.VERTICAL
        list.setBackgroundResource(R.drawable.card_bg)
        val barColors = intArrayOf(
            Color.parseColor("#D9B24C"), Color.parseColor("#B88A22"),
            Color.parseColor("#E8CF8A"), Color.parseColor("#8C6A1C")
        )
        var idx = 0
        fun rowItem(title: String, onClick: () -> Unit) {
            if (idx > 0) {
                val sep = View(act)
                sep.setBackgroundColor(col(R.color.line))
                list.addView(sep, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
            }
            val r = LinearLayout(act)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(dp(14), dp(14), dp(14), dp(14))
            r.setOnClickListener {
                dialog.dismiss()
                onClick()
            }
            val bar = View(act)
            bar.setBackgroundColor(barColors[idx % barColors.size])
            r.addView(bar, LinearLayout.LayoutParams(dp(3), dp(26)).apply { marginEnd = dp(12) })
            val t = TextView(act)
            t.text = title
            t.textSize = 16f
            t.setTextColor(col(R.color.fg))
            r.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val ch = ImageView(act)
            ch.setImageResource(R.drawable.ic_a_chev)
            ch.setColorFilter(col(R.color.muted))
            r.addView(ch, LinearLayout.LayoutParams(dp(22), dp(22)))
            list.addView(r)
            idx++
        }
        rowItem("التفسير الميسّر (هذه الآية)") {
            act.startActivity(Intent(act, TafsirActivity::class.java).putExtra("s", s).putExtra("a", a))
        }
        rowItem("تفسير الصفحة كاملة") {
            act.startActivity(
                Intent(act, TafsirActivity::class.java)
                    .putExtra("s", s).putExtra("a", a).putExtra("page", true)
                    .putExtra("p", if (Pages.load(act)) Pages.pageOf(s, a) else 1)
            )
        }
        rowItem("مشاركة الصفحة كاملة (صورة)") {
            act.startActivity(
                Intent(act, QuoteActivity::class.java).putExtra("s", s).putExtra("a", a).putExtra("page", true)
            )
        }
        rowItem("مشاركة نص الصفحة كاملة") { sharePageText(act, s, a) }
        root.addView(list)

        val sv = ScrollView(act)
        sv.addView(root)
        dialog.setContentView(sv)
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.BOTTOM)
            w.setDimAmount(0.55f)
            w.setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        dialog.show()
    }

    private fun body(s: Int, a: Int): String =
        Quran.text(s, a) + " ﴿" + arabicNum(a) + "﴾ [" + Quran.surahName(s) + "]"

    private fun copy(act: Activity, s: Int, a: Int) {
        val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("آية", body(s, a)))
        Toast.makeText(act, "تم نسخ الآية", Toast.LENGTH_SHORT).show()
    }

    private fun send(act: Activity, text: String, chooser: String) {
        try {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, text)
            act.startActivity(Intent.createChooser(i, chooser))
        } catch (e: Exception) {
            Toast.makeText(act, "تعذّرت المشاركة", Toast.LENGTH_LONG).show()
        }
    }

    private fun shareText(act: Activity, s: Int, a: Int) =
        send(act, body(s, a) + "\n— تطبيق زكريا", "مشاركة الآية")

    private fun sharePageText(act: Activity, s: Int, a: Int) {
        if (!Pages.load(act)) {
            Toast.makeText(act, "بيانات الصفحات غير متوفرة في هذا الإصدار", Toast.LENGTH_LONG).show()
            return
        }
        val p = Pages.pageOf(s, a)
        val items = Pages.items(p)
        send(
            act,
            QuoteRenderer.plainText(items) + "\n[" + QuoteRenderer.pageRef(p, items) + "]\n— تطبيق زكريا",
            "مشاركة الصفحة"
        )
    }
}
