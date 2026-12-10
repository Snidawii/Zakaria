package com.abood.zakariya

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/** بطاقة الآية: اختيار النمط والمقاس، ثم مشاركة كصورة (قصة واتساب/إنستجرام) أو حفظ. */
class QuoteActivity : AppCompatActivity() {

    private val maxVerses = 6
    private var surah = 1
    private var origin = 1
    private var from = 1
    private var to = 1
    private var styleIdx = 0
    private var story = true
    private var pageMode = false
    private var page = 1
    private var bmp: Bitmap? = null

    private lateinit var preview: ImageView
    private lateinit var warn: TextView
    private lateinit var refView: TextView
    private val styleChips = ArrayList<TextView>()
    private val fmtChips = ArrayList<TextView>()

    private val d get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        if (!Quran.load(this)) {
            Toast.makeText(this, "نص المصحف غير متوفر", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        setContentView(R.layout.activity_stats)
        findViewById<TextView>(R.id.tbTitle).text = "بطاقة الآية"
        findViewById<View>(R.id.tbBack).setOnClickListener { finish() }

        surah = intent.getIntExtra("s", 1).coerceIn(1, 114)
        origin = intent.getIntExtra("a", 1).coerceIn(1, Quran.count(surah))
        from = origin
        to = origin
        pageMode = intent.getBooleanExtra("page", false)
        if (pageMode) {
            if (!Pages.load(this)) {
                Toast.makeText(this, "بيانات الصفحات غير متوفرة في هذا الإصدار", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            page = Pages.pageOf(surah, origin)
            findViewById<TextView>(R.id.tbTitle).text = "مشاركة الصفحة"
        }
        styleIdx = Store.sp.getInt("qt_style", 0).coerceIn(0, QuoteRenderer.STYLES.size - 1)
        story = Store.sp.getBoolean("qt_story", true)

        buildUi()
        refresh()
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

    private fun label(text: String): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 14f
        t.setTextColor(ContextCompat.getColor(this, R.color.muted))
        t.setPadding((6 * d).toInt(), (14 * d).toInt(), 0, (2 * d).toInt())
        return t
    }

    private fun buildUi() {
        val content = findViewById<LinearLayout>(R.id.content)
        content.removeAllViews()

        preview = ImageView(this)
        preview.scaleType = ImageView.ScaleType.FIT_CENTER
        preview.adjustViewBounds = true
        content.addView(
            preview,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (430 * d).toInt())
        )

        refView = TextView(this)
        refView.gravity = Gravity.CENTER
        refView.textSize = 15f
        refView.setTextColor(ContextCompat.getColor(this, R.color.gold))
        refView.setPadding(0, (8 * d).toInt(), 0, 0)
        content.addView(refView)

        warn = TextView(this)
        warn.gravity = Gravity.CENTER
        warn.textSize = 13f
        warn.setTextColor(ContextCompat.getColor(this, R.color.muted))
        warn.text = "النص طويل: صُغّر الخط للحد الأدنى وقد لا يتسع. جرّب «منشور» أو قلّل الآيات."
        warn.visibility = View.GONE
        content.addView(warn)

        if (pageMode) {
            content.addView(label("الصفحة"))
            content.addView(
                row(
                    chip("◀ الصفحة التالية") {
                        if (page < Pages.TOTAL) {
                            page++
                            refresh()
                        }
                    },
                    chip("الصفحة السابقة ▶") {
                        if (page > 1) {
                            page--
                            refresh()
                        }
                    },
                    chip("تفسير الصفحة") {
                        startActivity(
                            Intent(this, TafsirActivity::class.java)
                                .putExtra("page", true)
                                .putExtra("p", page)
                        )
                    }
                )
            )
        } else {
            content.addView(label("الآيات"))
            content.addView(
                row(
                    chip("+ آية قبلها") {
                        if (to - from + 1 < maxVerses && from > 1) {
                            from--
                            refresh()
                        }
                    },
                    chip("+ آية بعدها") {
                        if (to - from + 1 < maxVerses && to < Quran.count(surah)) {
                            to++
                            refresh()
                        }
                    },
                    chip("آية واحدة") {
                        from = origin
                        to = origin
                        refresh()
                    }
                )
            )
        }

        content.addView(label("النمط"))
        val styleViews = ArrayList<View>()
        for ((i, s) in QuoteRenderer.STYLES.withIndex()) {
            val c = chip(s.name) {
                styleIdx = i
                Store.sp.edit().putInt("qt_style", i).apply()
                refresh()
            }
            styleChips.add(c)
            styleViews.add(c)
        }
        content.addView(row(*styleViews.toTypedArray()))

        content.addView(label("المقاس"))
        val c1 = chip("قصة ٩:١٦") {
            story = true
            Store.sp.edit().putBoolean("qt_story", true).apply()
            refresh()
        }
        val c2 = chip("منشور ٤:٥") {
            story = false
            Store.sp.edit().putBoolean("qt_story", false).apply()
            refresh()
        }
        fmtChips.add(c1)
        fmtChips.add(c2)
        content.addView(row(c1, c2))

        val shareChip = chip("مشاركة") { share() }
        shareChip.isSelected = true
        val save = chip("حفظ بالمعرض") { saveToGallery() }
        val copy = chip("نسخ النص") { copyText() }
        content.addView(label(""))
        content.addView(row(shareChip, save, copy))
    }

    private fun refresh() {
        val items = currentItems()
        val ref = currentRef(items)
        val res = QuoteRenderer.render(this, items, ref, styleIdx, story, pageMode)
        bmp = res.bitmap
        preview.setImageBitmap(res.bitmap)
        warn.visibility = if (res.fits) View.GONE else View.VISIBLE
        refView.text = ref
        for ((i, c) in styleChips.withIndex()) c.isSelected = i == styleIdx
        fmtChips[0].isSelected = story
        fmtChips[1].isSelected = !story
    }

    private fun currentItems(): List<QuoteRenderer.Item> =
        if (pageMode) Pages.items(page) else QuoteRenderer.range(surah, from, to)

    private fun currentRef(items: List<QuoteRenderer.Item>): String =
        if (pageMode) QuoteRenderer.pageRef(page, items) else QuoteRenderer.refText(surah, from, to)

    private fun writeCache(): File? {
        val b = bmp ?: return null
        return try {
            val dir = File(cacheDir, "quotes")
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val f = File(dir, if (pageMode) "zakariya_page_$page.png" else "zakariya_${surah}_${from}.png")
            FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f
        } catch (e: Exception) {
            null
        }
    }

    private fun share() {
        val f = writeCache()
        if (f == null) {
            Toast.makeText(this, "تعذّر تجهيز الصورة", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
            val i = Intent(Intent.ACTION_SEND)
            i.type = "image/png"
            i.putExtra(Intent.EXTRA_STREAM, uri)
            i.clipData = ClipData.newRawUri("", uri)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, if (pageMode) "مشاركة الصفحة" else "مشاركة الآية"))
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّرت المشاركة", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveToGallery() {
        val b = bmp ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(this, "الحفظ بالمعرض يحتاج أندرويد ١٠ أو أحدث، استعمل المشاركة", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val v = ContentValues()
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "zakariya_${if (pageMode) "page_$page" else "${surah}_$from"}_${System.currentTimeMillis()}.png")
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Zakariya")
            v.put(MediaStore.Images.Media.IS_PENDING, 1)
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
            if (uri == null) {
                Toast.makeText(this, "تعذّر الحفظ", Toast.LENGTH_LONG).show()
                return
            }
            contentResolver.openOutputStream(uri)?.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            v.clear()
            v.put(MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, v, null, null)
            Toast.makeText(this, "تم الحفظ في المعرض (Pictures/Zakariya)", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "تعذّر الحفظ", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyText() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val items = currentItems()
        val body = QuoteRenderer.plainText(items) + " [" + currentRef(items) + "]"
        cm.setPrimaryClip(ClipData.newPlainText("آية", body))
        Toast.makeText(this, "تم نسخ النص", Toast.LENGTH_SHORT).show()
    }
}
