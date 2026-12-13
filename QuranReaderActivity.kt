package com.abood.zakariya

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** قراءة سورة: الآيات بخط المصحف، تكبير وتصغير، وحفظ آخر موضع تلقائياً. */
class QuranReaderActivity : AppCompatActivity() {

    private var surah = 1
    private var size = 28f
    /** صار للمستخدم علامة يدوية: لا نكتب فوقها موضع القراءة التلقائي. */
    var markSet = false
    private lateinit var list: RecyclerView
    private lateinit var lm: LinearLayoutManager
    private lateinit var adapter: AyahAdapter
    private var shownAyah = -1
    private val recListener: () -> Unit = { onRecitationChanged() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        Recitation.init(this)
        setContentView(R.layout.activity_quran_reader)
        window.statusBarColor = ContextCompat.getColor(this, R.color.qr_bg)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.qr_bg)

        surah = intent.getIntExtra("s", 1).coerceIn(1, 114)
        val ayah = intent.getIntExtra("a", 1)
        size = Store.sp.getFloat("q_size", 28f)

        if (!Quran.load(this)) {
            Toast.makeText(this, "نص المصحف غير متوفر", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        findViewById<TextView>(R.id.rdTitle).text = "سورة " + Quran.surahName(surah)
        findViewById<View>(R.id.rdBack).setOnClickListener { finish() }
        findViewById<View>(R.id.rdMinus).setOnClickListener { changeSize(-2f) }
        findViewById<View>(R.id.rdPlus).setOnClickListener { changeSize(2f) }

        findViewById<View>(R.id.rdListen).setOnClickListener {
            val first = if (::lm.isInitialized) lm.findFirstVisibleItemPosition() else 1
            Recitation.start(this, surah, first.coerceAtLeast(1))
        }
        findViewById<View>(R.id.rdPlay).setOnClickListener { Recitation.send(this, Recitation.ACTION_TOGGLE) }
        findViewById<View>(R.id.rdNext).setOnClickListener { Recitation.send(this, Recitation.ACTION_NEXT) }
        findViewById<View>(R.id.rdPrev).setOnClickListener { Recitation.send(this, Recitation.ACTION_PREV) }
        findViewById<View>(R.id.rdStop).setOnClickListener { Recitation.send(this, Recitation.ACTION_STOP) }
        findViewById<View>(R.id.rdPlayerInfo).setOnClickListener { Recitation.pickReciter(this) }

        if (!Store.sp.getBoolean("q_quote_hint", false)) {
            Toast.makeText(this, "اضغط مطولاً على أي آية لعرض الخيارات: نسخ، تفسير، اقتباس صورة، مشاركة الصفحة", Toast.LENGTH_LONG).show()
            Store.sp.edit().putBoolean("q_quote_hint", true).apply()
        }

        list = findViewById(R.id.rdList)
        lm = LinearLayoutManager(this)
        list.layoutManager = lm
        adapter = AyahAdapter()
        list.adapter = adapter
        // الموضع 0 هو عنوان السورة، والآية n في الموضع n
        list.post { lm.scrollToPositionWithOffset(if (ayah <= 1) 0 else ayah, 0) }
    }

    private fun showAyahMenu(n: Int) {
        AyahSheet.show(this, surah, n)
    }

    private fun copyAyah(n: Int) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val body = Quran.text(surah, n) + " ﴿" + arabicNum(n) + "﴾ [" + Quran.surahName(surah) + "]"
        cm.setPrimaryClip(ClipData.newPlainText("آية", body))
        Toast.makeText(this, "تم نسخ الآية", Toast.LENGTH_SHORT).show()
    }

    private fun changeSize(delta: Float) {
        size = (size + delta).coerceIn(18f, 48f)
        Store.sp.edit().putFloat("q_size", size).apply()
        adapter.notifyDataSetChanged()
    }

    override fun onResume() {
        super.onResume()
        VolumeService.blockCount = true
        Recitation.addListener(recListener)
        onRecitationChanged()
    }

    private fun onRecitationChanged() {
        val bar = findViewById<View>(R.id.rdPlayer)
        bar.visibility = if (Recitation.active) View.VISIBLE else View.GONE
        findViewById<ImageView>(R.id.rdPlay).setImageResource(
            if (Recitation.playing) R.drawable.ic_p_pause else R.drawable.ic_p_play
        )
        findViewById<TextView>(R.id.rdPlayerName).text = Recitation.reciter().name
        findViewById<TextView>(R.id.rdPlayerStatus).text = when {
            Recitation.error != null -> Recitation.error
            Recitation.loading -> "جارٍ التحميل…"
            else -> "سورة " + Quran.surahName(Recitation.surah) + " · الآية " + arabicNum(Recitation.ayah)
        }
        if (!::adapter.isInitialized) return
        val cur = if (Recitation.active && Recitation.surah == surah) Recitation.ayah else -1
        if (cur != shownAyah) {
            val old = shownAyah
            shownAyah = cur
            if (old > 0) adapter.notifyItemChanged(old)
            if (cur > 0) {
                adapter.notifyItemChanged(cur)
                val first = lm.findFirstCompletelyVisibleItemPosition()
                val last = lm.findLastCompletelyVisibleItemPosition()
                if (cur < first || cur > last) {
                    lm.scrollToPositionWithOffset(cur, (80 * resources.displayMetrics.density).toInt())
                }
            }
        }
    }

    override fun onPause() {
        Recitation.removeListener(recListener)
        VolumeService.blockCount = false
        if (::lm.isInitialized && !markSet) {
            val p = lm.findFirstVisibleItemPosition()
            if (p >= 0) {
                Store.sp.edit()
                    .putInt("q_last_s", surah)
                    .putInt("q_last_a", p.coerceAtLeast(1))
                    .apply()
            }
        }
        super.onPause()
    }

    private inner class AyahAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = Quran.count(surah) + 1
        override fun getItemViewType(position: Int): Int = if (position == 0) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 0) {
                object : RecyclerView.ViewHolder(inf.inflate(R.layout.item_surah_header, parent, false)) {}
            } else {
                object : RecyclerView.ViewHolder(inf.inflate(R.layout.item_ayah, parent, false)) {}
            }
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            val tf = Quran.typeface(this@QuranReaderActivity)
            if (position == 0) {
                h.itemView.findViewById<TextView>(R.id.h_name).apply {
                    text = "سورة " + Quran.surahName(surah)
                    typeface = tf
                }
                h.itemView.findViewById<TextView>(R.id.h_bism).apply {
                    visibility = if (surah == 1 || surah == 9) View.GONE else View.VISIBLE
                    text = Quran.BISM
                    typeface = tf
                    textSize = size
                }
                return
            }
            val n = position
            val tv = h.itemView as TextView
            val mark = " ﴿" + arabicNum(n) + "﴾"
            val sb = SpannableStringBuilder(Quran.text(surah, n))
            val start = sb.length
            sb.append(mark)
            sb.setSpan(
                ForegroundColorSpan(ContextCompat.getColor(this@QuranReaderActivity, R.color.qr_accent)),
                start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            sb.setSpan(RelativeSizeSpan(0.8f), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            tv.text = sb
            tv.typeface = tf
            tv.textSize = size
            tv.justificationMode = Layout.JUSTIFICATION_MODE_INTER_WORD
            val hl = Recitation.active && Recitation.surah == surah && Recitation.ayah == n
            tv.setBackgroundColor(
                if (hl) ColorUtils.setAlphaComponent(
                    ContextCompat.getColor(this@QuranReaderActivity, R.color.qr_accent), 48
                ) else Color.TRANSPARENT
            )
            tv.setOnClickListener(null)
            tv.isClickable = false
            tv.setOnLongClickListener {
                showAyahMenu(n)
                true
            }
        }
    }
}
