package com.abood.zakariya

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

/** صفحات العدّادات (الاستغفار والتسبيح) داخل ViewPager2. */
class CounterAdapter(private val onTap: (String) -> Unit) :
    RecyclerView.Adapter<CounterAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.c_title)
        val text: TextView = view.findViewById(R.id.c_text)
        val ring: RingView = view.findViewById(R.id.c_ring)
        val count: TextView = view.findViewById(R.id.c_count)
        val of: TextView = view.findViewById(R.id.c_of)
        var id: String = ""
    }

    private val holders = mutableListOf<VH>()

    override fun getItemCount(): Int = Store.counters.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_counter, parent, false)
        val vh = VH(v)
        v.setOnClickListener { onTap(vh.id) }
        holders.add(vh)
        return vh
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.id = Store.counters[position].id
        bind(holder)
    }

    private fun bind(h: VH) {
        val info = Store.counters.first { it.id == h.id }
        val c = Store.count(h.id)
        val tg = Store.target(h.id)
        val milestone = if (tg > 0) tg else 33
        h.title.text = info.title
        h.text.text = info.text
        h.count.text = arabicNum(c)
        h.of.text = if (tg > 0) "من " + arabicNum(tg) else "مفتوح"
        h.ring.progress =
            if (c > 0 && c % milestone == 0) 1f else (c % milestone).toFloat() / milestone
    }

    fun refreshAll() {
        for (h in holders) {
            if (h.id.isNotEmpty()) bind(h)
        }
    }
}

class MainActivity : AppCompatActivity() {

    private lateinit var pager: ViewPager2
    private lateinit var counterAdapter: CounterAdapter
    private lateinit var dots: TextView
    private lateinit var totalText: TextView
    private lateinit var targetRow: LinearLayout
    private lateinit var sessionBtn: TextView
    private lateinit var shownText: TextView
    private lateinit var shownMeta: TextView
    private lateinit var pocketOverlay: View
    private lateinit var openChip: TextView
    private lateinit var customChip: TextView
    private lateinit var resetChip: TextView
    private val presetChips = mutableListOf<Pair<TextView, Int>>()

    private val handler = Handler(Looper.getMainLooper())
    private var resetArmed = false
    private val disarm = Runnable {
        resetArmed = false
        render()
    }
    private val exitRunnable = Runnable { exitPocket() }
    private val storeListener: () -> Unit = { render() }
    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // في وضع الجيب نتجاهل زر الرجوع
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContentView(R.layout.activity_main)

        pager = findViewById(R.id.pager)
        dots = findViewById(R.id.dots)
        totalText = findViewById(R.id.total)
        targetRow = findViewById(R.id.targetRow)
        sessionBtn = findViewById(R.id.sessionBtn)
        shownText = findViewById(R.id.shownText)
        shownMeta = findViewById(R.id.shownMeta)
        pocketOverlay = findViewById(R.id.pocketOverlay)

        onBackPressedDispatcher.addCallback(this, backCallback)

        // أزرار الأعلى
        findViewById<View>(R.id.themeBtn).setOnClickListener {
            Store.darkTheme = !Store.darkTheme
            Store.applyTheme()
        }
        findViewById<View>(R.id.pocketBtn).setOnClickListener { enterPocket() }
        findViewById<View>(R.id.addBtn).setOnClickListener { showAddDialog() }
        findViewById<View>(R.id.libBtn).setOnClickListener {
            startActivity(Intent(this, LibraryActivity::class.java))
        }

        // رقاقات الهدف
        for (v in listOf(33, 100, 1000)) {
            val c = chip(arabicNum(v)) { Store.setTarget(Store.currentId, v) }
            presetChips.add(c to v)
            targetRow.addView(c)
        }
        openChip = chip("مفتوح") { Store.setTarget(Store.currentId, 0) }
        customChip = chip("مخصص") { askCustomTarget() }
        resetChip = chip("تصفير") { onReset() }
        targetRow.addView(openChip)
        targetRow.addView(customChip)
        targetRow.addView(resetChip)

        // العدّادات
        counterAdapter = CounterAdapter { id -> Store.bump(id) }
        pager.adapter = counterAdapter
        pager.offscreenPageLimit = 1
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                Store.currentId = Store.counters[position].id
                render()
            }
        })
        val startIndex = Store.counters.indexOfFirst { it.id == Store.currentId }.coerceAtLeast(0)
        pager.setCurrentItem(startIndex, false)

        // الجلسة
        sessionBtn.setOnClickListener {
            val intent = Intent(this, VolumeService::class.java)
            if (VolumeService.running) {
                stopService(intent)
            } else {
                askNotificationPermission()
                ContextCompat.startForegroundService(this, intent)
            }
        }

        // الذكر العشوائي: الضغط عليه يبدّله
        findViewById<View>(R.id.shownCard).setOnClickListener { Store.nextRandom() }

        // وضع الجيب: لمسة طويلة ثانيتين للخروج
        pocketOverlay.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> handler.postDelayed(exitRunnable, 2000L)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(exitRunnable)
            }
            true
        }

        render()
    }

    override fun onStart() {
        super.onStart()
        Store.addListener(storeListener)
        render()
    }

    override fun onStop() {
        Store.removeListener(storeListener)
        super.onStop()
    }

    /** أثناء الجلسة: زرّا الصوت يعطيان +١ ولا يتغير صوت الجهاز. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (VolumeService.running &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event.repeatCount == 0) Store.bump(Store.currentId)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (VolumeService.running &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    // ---------- وضع الجيب ----------

    private fun enterPocket() {
        pocketOverlay.visibility = View.VISIBLE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val lp = window.attributes
        lp.screenBrightness = 0.01f
        window.attributes = lp
        backCallback.isEnabled = true
    }

    private fun exitPocket() {
        pocketOverlay.visibility = View.GONE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val lp = window.attributes
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
        backCallback.isEnabled = false
    }

    // ---------- بناء الواجهة ----------

    private fun chip(label: String, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        val tv = TextView(this)
        tv.text = label
        tv.setBackgroundResource(R.drawable.chip_bg)
        tv.setTextColor(ContextCompat.getColorStateList(this, R.color.chip_text)!!)
        tv.textSize = 14f
        tv.setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        tv.isClickable = true
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.marginStart = (4 * d).toInt()
        lp.marginEnd = (4 * d).toInt()
        tv.layoutParams = lp
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun render() {
        val id = Store.currentId
        val tg = Store.target(id)
        for ((v, value) in presetChips) v.isSelected = value == tg
        openChip.isSelected = tg == 0
        val isCustom = tg != 0 && tg != 33 && tg != 100 && tg != 1000
        customChip.isSelected = isCustom
        customChip.text = if (isCustom) "مخصص (" + arabicNum(tg) + ")" else "مخصص"
        resetChip.text = if (resetArmed) "اضغط للتأكيد" else "تصفير"

        counterAdapter.refreshAll()
        val idx = Store.counters.indexOfFirst { it.id == id }
        dots.text = Store.counters.indices.joinToString("  ") { if (it == idx) "●" else "○" }
        totalText.text = "المجموع الكلي: " + arabicNum(Store.total(id))

        val active = VolumeService.running
        sessionBtn.isSelected = active
        sessionBtn.text = if (active) "الجلسة نشطة · اضغط للإنهاء" else "ابدأ الجلسة"

        val d = Store.shownDhikr()
        shownText.text = d.text
        shownMeta.text = if (d.source.isNotEmpty()) d.category + " · " + d.source else d.category
    }

    // ---------- الحوارات ----------

    private fun onReset() {
        if (resetArmed) {
            handler.removeCallbacks(disarm)
            resetArmed = false
            Store.resetCount(Store.currentId)
        } else {
            resetArmed = true
            render()
            handler.postDelayed(disarm, 3000L)
        }
    }

    private fun askCustomTarget() {
        val d = resources.displayMetrics.density
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.hint = "مثلًا 50"
        val box = FrameLayout(this)
        box.setPadding((24 * d).toInt(), (8 * d).toInt(), (24 * d).toInt(), 0)
        box.addView(input)
        AlertDialog.Builder(this)
            .setTitle("هدف مخصص")
            .setView(box)
            .setPositiveButton("حفظ") { _, _ ->
                val v = westernDigits(input.text.toString().trim()).toIntOrNull()
                if (v != null && v in 1..100000) Store.setTarget(Store.currentId, v)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showAddDialog() {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((20 * d).toInt(), (8 * d).toInt(), (20 * d).toInt(), 0)
        val text = EditText(this)
        text.hint = "نص الذكر"
        text.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        text.minLines = 3
        val src = EditText(this)
        src.hint = "المصدر (اختياري)"
        box.addView(text)
        box.addView(src)
        AlertDialog.Builder(this)
            .setTitle("إضافة ذكر")
            .setView(box)
            .setPositiveButton("حفظ") { _, _ ->
                val t = text.text.toString().trim()
                if (t.isNotEmpty()) Store.addCustom(t, src.text.toString().trim())
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10
            )
        }
    }
}
