package com.abood.zakariya

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment

/** الصفحة الرئيسية: المسبحة (دائرة واحدة مفتوحة العدّ) والذكر العشوائي. */
class TasbihFragment : Fragment(R.layout.fragment_tasbih) {

    private lateinit var ring: TapRingView
    private lateinit var ringBox: View
    private lateinit var countText: TextView
    private lateinit var roundText: TextView
    private lateinit var statusText: TextView
    private lateinit var statusDot: View
    private lateinit var totalText: TextView
    private lateinit var resetBtn: TextView
    private lateinit var shownText: TextView
    private lateinit var shownMeta: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var lastCount = 0
    private var touchX = -1f
    private var touchY = -1f
    private var touchAt = 0L
    private var resetArmed = false
    private val disarm = Runnable {
        resetArmed = false
        render(false)
    }
    private val listener: () -> Unit = { render(true) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        ring = view.findViewById(R.id.ring)
        ringBox = view.findViewById(R.id.ringBox)
        countText = view.findViewById(R.id.countText)
        roundText = view.findViewById(R.id.roundText)
        statusText = view.findViewById(R.id.statusText)
        statusDot = view.findViewById(R.id.statusDot)
        totalText = view.findViewById(R.id.totalText)
        resetBtn = view.findViewById(R.id.resetBtn)
        shownText = view.findViewById(R.id.shownText)
        shownMeta = view.findViewById(R.id.shownMeta)

        view.findViewById<View>(R.id.themeBtn).setOnClickListener {
            Store.darkTheme = !Store.darkTheme
            Store.applyTheme()
        }
        view.findViewById<View>(R.id.shownCard).setOnClickListener { Store.nextRandom() }
        view.findViewById<View>(R.id.addBtn).setOnClickListener { showAddDialog() }
        view.findViewById<View>(R.id.libBtn).setOnClickListener {
            startActivity(Intent(requireContext(), LibraryActivity::class.java))
        }
        resetBtn.setOnClickListener { onReset() }
        view.findViewById<View>(R.id.vibeBtn).setOnClickListener { testVibration() }

        ring.onPress = { down ->
            val s = if (down) 0.95f else 1f
            ringBox.animate().cancel()
            ringBox.animate().scaleX(s).scaleY(s).setDuration(if (down) 70L else 150L).start()
        }
        ring.onTap = { x, y ->
            touchX = x
            touchY = y
            touchAt = SystemClock.uptimeMillis()
            if (!VolumeService.running) (activity as? MainActivity)?.startSession()
            Store.bump()
        }
        ring.onLongPress = {
            if (VolumeService.running) {
                Haptics.milestone(requireContext())
                (activity as? MainActivity)?.stopSession()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Store.addListener(listener)
        lastCount = Store.count()
        render(false)
    }

    override fun onStop() {
        Store.removeListener(listener)
        handler.removeCallbacks(disarm)
        super.onStop()
    }

    private fun render(animate: Boolean) {
        if (!isAdded || view == null) return
        val c = Store.count()
        val m = Store.MILESTONE
        val rounds = c / m
        val inc = c > lastCount

        countText.text = arabicNum(c)
        roundText.text = if (rounds > 0) arabicNum(m) + " × " + arabicNum(rounds) else "دورة من " + arabicNum(m)
        val p = if (c > 0 && c % m == 0) 1f else (c % m).toFloat() / m
        ring.setProgress(p, animate)
        ring.active = VolumeService.running

        if (inc && animate) {
            val milestone = c % m == 0
            val fresh = SystemClock.uptimeMillis() - touchAt < 500L && touchX >= 0f
            val ox = if (fresh) touchX else ring.width / 2f
            val oy = if (fresh) touchY else ring.height / 2f
            ring.burst(ox, oy, milestone)
            val pop = if (milestone) 1.4f else 1.16f
            countText.animate().cancel()
            countText.scaleX = pop
            countText.scaleY = pop
            countText.animate().scaleX(1f).scaleY(1f).setDuration(220L)
                .setInterpolator(OvershootInterpolator(2f)).start()
        }
        lastCount = c

        val on = VolumeService.running
        statusText.text = if (on) {
            "الجلسة نشطة · أزرار الصوت تعدّ · اضغط مطوّلاً للإنهاء"
        } else {
            "المس الدائرة لتبدأ الجلسة"
        }
        val dot = ContextCompat.getColor(requireContext(), if (on) R.color.ok else R.color.muted)
        statusDot.backgroundTintList = ColorStateList.valueOf(dot)

        totalText.text = "المجموع الكلي: " + arabicNum(Store.total())
        resetBtn.text = if (resetArmed) "اضغط للتأكيد" else "تصفير"

        val d = Store.shownDhikr()
        shownText.text = d.text
        shownMeta.text = if (d.source.isNotEmpty()) d.category + " · " + d.source else d.category
    }

    private fun onReset() {
        if (resetArmed) {
            handler.removeCallbacks(disarm)
            resetArmed = false
            Store.resetCount()
        } else {
            resetArmed = true
            render(false)
            handler.postDelayed(disarm, 3000L)
        }
    }

    private fun testVibration() {
        val ctx = requireContext()
        if (!Haptics.available(ctx)) {
            Toast.makeText(ctx, "هذا الجهاز لا يدعم الاهتزاز", Toast.LENGTH_LONG).show()
            return
        }
        Haptics.milestone(ctx)
        Toast.makeText(
            ctx,
            "إذا ما اهتزّ الجوال: افحص إعدادات الاهتزاز، ووضع توفير الطاقة، والوضع الصامت",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun showAddDialog() {
        val ctx = requireContext()
        val d = resources.displayMetrics.density
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((20 * d).toInt(), (8 * d).toInt(), (20 * d).toInt(), 0)
        val text = EditText(ctx)
        text.hint = "نص الذكر"
        text.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        text.minLines = 3
        val src = EditText(ctx)
        src.hint = "المصدر (اختياري)"
        box.addView(text)
        box.addView(src)
        AlertDialog.Builder(ctx)
            .setTitle("إضافة ذكر")
            .setView(FrameLayout(ctx).also { it.addView(box) })
            .setPositiveButton("حفظ") { _, _ ->
                val t = text.text.toString().trim()
                if (t.isNotEmpty()) Store.addCustom(t, src.text.toString().trim())
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
