package com.abood.zakariya

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** صفحة المواقيت: الصلاة القادمة مع عدّاد، وأوقات اليوم، وتفعيل التنبيه لكل صلاة. */
class PrayerFragment : Fragment(R.layout.fragment_prayer) {

    private lateinit var cityText: TextView
    private lateinit var dateText: TextView
    private lateinit var nextLabel: TextView
    private lateinit var nextName: TextView
    private lateinit var nextTime: TextView
    private lateinit var countdown: TextView
    private lateinit var info: TextView
    private lateinit var listBox: LinearLayout

    private val rowViews = ArrayList<View>()
    private val handler = Handler(Looper.getMainLooper())
    private var nextAt: ZonedDateTime? = null
    private var resumed = false

    private val locListener: () -> Unit = { if (isAdded && view != null) rebuild() }

    private val tick = object : Runnable {
        override fun run() {
            if (!resumed || isHidden) return
            updateCountdown()
            handler.postDelayed(this, 1000L)
        }
    }

    private val dayNames = arrayOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
    private val monthNames = arrayOf(
        "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
        "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"
    )
    private val hijriNames = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        wireMenu(view)
        cityText = view.findViewById(R.id.pCity)
        dateText = view.findViewById(R.id.pDate)
        nextLabel = view.findViewById(R.id.pNextLabel)
        nextName = view.findViewById(R.id.pNextName)
        nextTime = view.findViewById(R.id.pNextTime)
        countdown = view.findViewById(R.id.pCountdown)
        info = view.findViewById(R.id.pInfo)
        listBox = view.findViewById(R.id.pList)

        val inflater = LayoutInflater.from(requireContext())
        for (i in 0 until 6) {
            val row = inflater.inflate(R.layout.item_prayer, listBox, false)
            row.findViewById<TextView>(R.id.r_name).text = PrayerCalc.NAMES[i]
            row.findViewById<View>(R.id.r_bell).setOnClickListener { toggleBell(i) }
            listBox.addView(row)
            rowViews.add(row)
        }

        view.findViewById<View>(R.id.pLocBtn).setOnClickListener {
            val a = activity as? MainActivity ?: return@setOnClickListener
            CityPicker.show(a as AppCompatActivity, a.gps)
        }
        view.findViewById<View>(R.id.pSetBtn).setOnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
        rebuild()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        Loc.addListener(locListener)
        rebuild()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onPause() {
        resumed = false
        Loc.removeListener(locListener)
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && isAdded && view != null) {
            rebuild()
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
    }

    private fun toggleBell(i: Int) {
        val sp = Store.sp
        val on = !sp.getBoolean("pn_$i", i != 1)
        sp.edit().putBoolean("pn_$i", on).apply()
        if (on) {
            sp.edit().putBoolean("pn_on", true).apply()
            (activity as? MainActivity)?.askNotifPermission()
        }
        Notifier.scheduleAll(requireContext())
        refreshBells()
    }

    private fun refreshBells() {
        val sp = Store.sp
        val master = sp.getBoolean("pn_on", true)
        for (i in 0 until 6) {
            val bell = rowViews[i].findViewById<ImageView>(R.id.r_bell)
            val on = master && sp.getBoolean("pn_$i", i != 1)
            bell.alpha = if (on) 1f else 0.3f
        }
    }

    private fun rebuild() {
        if (!isAdded || view == null) return
        val place = Loc.current()
        val zone = place.zone()
        val now = ZonedDateTime.now(zone)
        val today = now.toLocalDate()
        val times = PrayerCalc.forDate(today, place)
        val h24 = use24h()

        cityText.text = place.name
        dateText.text = dateLine(today)

        var next = -1
        for (i in 0 until 6) {
            val t = times[i]
            if (t != null && t.isAfter(now)) {
                next = i
                break
            }
        }
        var nextT: ZonedDateTime? = null
        if (next >= 0) {
            nextT = times[next]
        } else {
            val tomorrow = PrayerCalc.forDate(today.plusDays(1), place)
            nextT = tomorrow[0]
            next = 0
        }
        nextAt = nextT

        for (i in 0 until 6) {
            val row = rowViews[i]
            val t = times[i]
            row.findViewById<TextView>(R.id.r_time).text = if (t != null) fmtZoned(t, h24) else "—"
            row.isSelected = i == next
        }
        refreshBells()

        nextLabel.text = "الصلاة القادمة"
        nextName.text = PrayerCalc.NAMES[next]
        nextTime.text = if (nextT != null) fmtZoned(nextT, h24) else "—"

        val method = PrayerCalc.methodFor(Store.sp.getString("pm_method", "auto") ?: "auto", place.cc)
        val auto = (Store.sp.getString("pm_method", "auto") ?: "auto") == "auto"
        val asr = if (Store.sp.getInt("pm_asr", 0) == 1) "حنفي" else "شافعي"
        info.text = "طريقة الحساب: ${method.name}${if (auto) " (تلقائي)" else ""}\n" +
            "${method.describe()} · العصر $asr\n" +
            "تُحسب على جهازك بدون إنترنت. قارنها بجدول جهتك الرسمية."
        updateCountdown()
    }

    private fun updateCountdown() {
        if (!isAdded || view == null) return
        val t = nextAt
        if (t == null) {
            countdown.text = "—"
            return
        }
        val ms = Duration.between(ZonedDateTime.now(t.zone), t).toMillis()
        if (ms <= 0L) {
            rebuild()
            return
        }
        val secs = (ms + 999L) / 1000L
        val h = secs / 3600
        val m = (secs % 3600) / 60
        val s = secs % 60
        countdown.text = arabicDigits(
            h.toString().padStart(2, '0') + ":" + m.toString().padStart(2, '0') + ":" + s.toString().padStart(2, '0')
        )
    }

    private fun dateLine(d: LocalDate): String {
        val g = dayNames[d.dayOfWeek.value - 1] + " " + arabicNum(d.dayOfMonth) + " " +
            monthNames[d.monthValue - 1] + " " + arabicNum(d.year)
        return try {
            val h = HijrahDate.from(d)
            val hd = h.get(ChronoField.DAY_OF_MONTH)
            val hm = h.get(ChronoField.MONTH_OF_YEAR)
            val hy = h.get(ChronoField.YEAR)
            g + " · " + arabicNum(hd) + " " + hijriNames[hm - 1] + " " + arabicNum(hy) + " هـ"
        } catch (e: Exception) {
            g
        }
    }
}
