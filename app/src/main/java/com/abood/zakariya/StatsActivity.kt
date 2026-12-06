package com.abood.zakariya

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/** صفحة الإحصائيات. */
class StatsActivity : AppCompatActivity() {

    private val d get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContentView(R.layout.activity_stats)
        findViewById<TextView>(R.id.tbTitle).text = "الإحصائيات"
        findViewById<View>(R.id.tbBack).setOnClickListener { finish() }
        render()
    }

    private fun tile(title: String, value: String, unit: String = ""): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setBackgroundResource(R.drawable.card_bg)
        val p = (14 * d).toInt()
        box.setPadding(p, p, p, p)
        val v = TextView(this)
        v.text = value
        v.textSize = 26f
        v.setTypeface(v.typeface, android.graphics.Typeface.BOLD)
        v.setTextColor(ContextCompat.getColor(this, R.color.fg))
        v.gravity = Gravity.CENTER
        val t = TextView(this)
        t.text = if (unit.isEmpty()) title else "$title · $unit"
        t.textSize = 13f
        t.setTextColor(ContextCompat.getColor(this, R.color.muted))
        t.gravity = Gravity.CENTER
        box.addView(v)
        box.addView(t)
        return box
    }

    private fun row(a: View, b: View): View {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        val m = (4 * d).toInt()
        val lp1 = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp1.setMargins(m, m, m, m)
        val lp2 = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp2.setMargins(m, m, m, m)
        r.addView(a, lp1)
        r.addView(b, lp2)
        return r
    }

    private fun render() {
        val content = findViewById<LinearLayout>(R.id.content)
        content.removeAllViews()
        content.addView(row(tile("اليوم", arabicNum(Stats.today())), tile("آخر ٧ أيام", arabicNum(Stats.sum(7)))))
        content.addView(row(tile("آخر ٣٠ يوماً", arabicNum(Stats.sum(30))), tile("المجموع الكلي", arabicNum(Store.total()))))
        content.addView(row(tile("أيام متتالية", arabicNum(Stats.streak())), tile("أفضل يوم", arabicNum(Stats.best()))))

        val h = TextView(this)
        h.text = "آخر ١٤ يوماً"
        h.textSize = 16f
        h.setTextColor(ContextCompat.getColor(this, R.color.fg))
        h.setPadding((6 * d).toInt(), (18 * d).toInt(), 0, (6 * d).toInt())
        content.addView(h)

        val days = Stats.lastDays(14)
        val chart = BarChartView(this)
        chart.setBackgroundResource(R.drawable.card_bg)
        chart.setData(days.map { it.second }, days.map { arabicNum(it.first.dayOfMonth) })
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins((4 * d).toInt(), 0, (4 * d).toInt(), 0)
        content.addView(chart, lp)

        val note = TextView(this)
        note.text = "الإحصائيات تُحسب من تاريخ هذا التحديث، والمجموع الكلي يشمل ما قبله."
        note.textSize = 12f
        note.setTextColor(ContextCompat.getColor(this, R.color.muted))
        note.setPadding((6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt(), 0)
        content.addView(note)
    }
}
