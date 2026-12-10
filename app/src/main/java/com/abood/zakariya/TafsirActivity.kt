package com.abood.zakariya

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/** تفسير آية أو صفحة كاملة (التفسير الميسّر): قراءة ونسخ ومشاركة كنص. */
class TafsirActivity : AppCompatActivity() {

    private var pageMode = false
    private var page = 1
    private var surah = 1
    private var ayah = 1

    private lateinit var body: TextView
    private lateinit var head: TextView
    private val d get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        if (!Quran.load(this)) {
            Toast.makeText(this, "نص المصحف غير متوفر", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (!Tafsir.load(this)) {
            Toast.makeText(
                this,
                "التفسير غير متوفر في هذا الإصدار (لم يُحمَّل وقت البناء). أعد تشغيل البناء.",
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }
        pageMode = intent.getBooleanExtra("page", false)
        if (pageMode) {
            if (!Pages.load(this)) {
                Toast.makeText(this, "بيانات الصفحات غير متوفرة في هذا الإصدار", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            page = intent.getIntExtra("p", 1).coerceIn(1, Pages.TOTAL)
        }
        surah = intent.getIntExtra("s", 1).coerceIn(1, 114)
        ayah = intent.getIntExtra("a", 1).coerceIn(1, Quran.count(surah))

        setContentView(R.layout.activity_stats)
        findViewById<TextView>(R.id.tbTitle).text = if (pageMode) "تفسير الصفحة" else "تفسير الآية"
        findViewById<View>(R.id.tbBack).setOnClickListener { finish() }
        build()
        render()
    }

    private fun chip(text: String, onClick: () -> Unit): TextView {
        val t = TextView(this, null, 0, R.style.Chip)
        t.text = text
        t.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        t.layoutParams = lp
        return t
    }

    private fun row(vararg v: View): HorizontalScrollView {
        val sc = HorizontalScrollView(this)
        sc.isHorizontalScrollBarEnabled = false
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        for (x in v) r.addView(x)
        sc.addView(r)
        return sc
    }

    private fun build() {
        val content = findViewById<LinearLayout>(R.id.content)
        content.removeAllViews()

        head = TextView(this)
        head.gravity = Gravity.CENTER
        head.textSize = 15f
        head.setTextColor(ContextCompat.getColor(this, R.color.gold))
        head.setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        content.addView(head)

        val prev = chip(if (pageMode) "الصفحة السابقة" else "الآية السابقة") { step(-1) }
        val next = chip(if (pageMode) "الصفحة التالية" else "الآية التالية") { step(1) }
        val share = chip("مشاركة كنص") { shareText() }
        share.isSelected = true
        val copy = chip("نسخ") { copyText() }
        content.addView(row(share, copy, prev, next))

        body = TextView(this)
        body.setTextIsSelectable(true)
        body.setTextColor(ContextCompat.getColor(this, R.color.fg))
        body.textSize = 17f
        body.setLineSpacing(0f, 1.5f)
        body.setBackgroundResource(R.drawable.card_bg)
        val p = (16 * d).toInt()
        body.setPadding(p, p, p, p)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = (8 * d).toInt()
        content.addView(body, lp)

        val src = TextView(this)
        val s = Tafsir.source(this)
        src.text = Tafsir.NAME + (if (s.isNotEmpty()) " · المصدر: $s" else "")
        src.textSize = 12f
        src.gravity = Gravity.CENTER
        src.setTextColor(ContextCompat.getColor(this, R.color.muted))
        src.setPadding(0, (12 * d).toInt(), 0, 0)
        content.addView(src)
    }

    private fun items(): List<QuoteRenderer.Item> =
        if (pageMode) Pages.items(page) else listOf(QuoteRenderer.Item(surah, ayah))

    private fun title(items: List<QuoteRenderer.Item>): String =
        if (pageMode) QuoteRenderer.pageRef(page, items)
        else "سورة " + Quran.surahName(surah) + " · الآية " + arabicNum(ayah)

    private fun step(dir: Int) {
        if (pageMode) {
            page = (page + dir).coerceIn(1, Pages.TOTAL)
        } else {
            var s = surah
            var a = ayah + dir
            if (a > Quran.count(s)) {
                if (s < 114) {
                    s++
                    a = 1
                } else {
                    a = Quran.count(s)
                }
            } else if (a < 1) {
                if (s > 1) {
                    s--
                    a = Quran.count(s)
                } else {
                    a = 1
                }
            }
            surah = s
            ayah = a
        }
        render()
        findViewById<View>(R.id.content).parent.let { (it as? android.widget.ScrollView)?.scrollTo(0, 0) }
    }

    private fun render() {
        val items = items()
        head.text = title(items)
        val gold = ContextCompat.getColor(this, R.color.gold)
        val sb = SpannableStringBuilder()
        for ((i, it) in items.withIndex()) {
            if (i > 0) sb.append("\n\n")
            val a0 = sb.length
            sb.append("﴿").append(Quran.text(it.s, it.a)).append("﴾ ")
            val loc = "[" + Quran.surahName(it.s) + " " + arabicNum(it.a) + "]"
            sb.append(loc)
            sb.setSpan(ForegroundColorSpan(gold), a0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(StyleSpan(Typeface.BOLD), a0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append("\n")
            val t = Tafsir.get(it.s, it.a)
            if (t.isNullOrEmpty()) {
                val e0 = sb.length
                sb.append("(لا يوجد نص تفسير لهذه الآية في المصدر؛ قد تكون ضمن تفسير الآية التي قبلها)")
                sb.setSpan(RelativeSizeSpan(0.85f), e0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                sb.append(t)
            }
        }
        body.text = sb
    }

    private fun plain(): String {
        val items = items()
        val sb = StringBuilder()
        sb.append(Tafsir.NAME).append(" — ").append(title(items)).append("\n\n")
        for (it in items) {
            sb.append("﴿").append(Quran.text(it.s, it.a)).append("﴾ [")
                .append(Quran.surahName(it.s)).append(" ").append(arabicNum(it.a)).append("]\n")
            val t = Tafsir.get(it.s, it.a)
            if (!t.isNullOrEmpty()) sb.append(t).append("\n")
            sb.append("\n")
        }
        sb.append("— تطبيق زكريا")
        return sb.toString().trim()
    }

    private fun shareText() {
        try {
            val i = Intent(Intent.ACTION_SEND)
            i.type = "text/plain"
            i.putExtra(Intent.EXTRA_TEXT, plain())
            startActivity(Intent.createChooser(i, "مشاركة التفسير"))
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّرت المشاركة", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyText() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("تفسير", plain()))
        Toast.makeText(this, "تم النسخ", Toast.LENGTH_SHORT).show()
    }
}
