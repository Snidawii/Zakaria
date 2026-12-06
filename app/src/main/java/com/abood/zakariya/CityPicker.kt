package com.abood.zakariya

import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import java.time.ZoneId

/** اختيار الموقع: بحث بأسماء المدن (عربي أو إنجليزي)، أو GPS، أو إحداثيات يدوية. */
object CityPicker {

    fun show(act: AppCompatActivity, gps: GpsHelper) {
        val d = act.resources.displayMetrics.density
        val main = Handler(Looper.getMainLooper())
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((16 * d).toInt(), (6 * d).toInt(), (16 * d).toInt(), 0)

        val search = EditText(act)
        search.hint = "ابحث عن مدينتك (عربي أو English)"
        search.inputType = InputType.TYPE_CLASS_TEXT
        search.maxLines = 1
        box.addView(search)

        val list = ListView(act)
        val adapter = ArrayAdapter<String>(act, android.R.layout.simple_list_item_1, ArrayList())
        list.adapter = adapter
        box.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (340 * d).toInt()))

        var results: List<City> = emptyList()
        var ready = false

        fun refresh(q: String) {
            val shown = if (ready) CityDb.search(act, q) else emptyList()
            results = shown
            adapter.clear()
            adapter.addAll(shown.map { it.display() + "  ·  " + it.cc })
            adapter.notifyDataSetChanged()
        }

        adapter.add("جارٍ تحميل المدن…")
        Thread {
            try {
                CityDb.all(act)
            } catch (e: Exception) {
                // سنعرض القائمة المدمجة
            }
            main.post {
                ready = true
                refresh(search.text.toString())
            }
        }.start()

        search.doAfterTextChanged { refresh(it?.toString() ?: "") }

        val dlg = AlertDialog.Builder(act)
            .setTitle("اختيار الموقع")
            .setView(box)
            .setNeutralButton("موقعي (GPS)") { _, _ -> gps.use() }
            .setPositiveButton("إحداثيات") { _, _ -> manual(act) }
            .setNegativeButton("إلغاء", null)
            .create()

        list.setOnItemClickListener { _, _, pos, _ ->
            if (ready && pos < results.size) {
                Loc.set(results[pos].place(), true)
                dlg.dismiss()
            }
        }
        dlg.show()
    }

    private fun manual(act: AppCompatActivity) {
        val d = act.resources.displayMetrics.density
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((20 * d).toInt(), (8 * d).toInt(), (20 * d).toInt(), 0)
        val name = EditText(act)
        name.hint = "اسم المكان (اختياري)"
        val lat = EditText(act)
        lat.hint = "خط العرض، مثال: 32.07"
        lat.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        val lon = EditText(act)
        lon.hint = "خط الطول، مثال: 36.08"
        lon.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        box.addView(name)
        box.addView(lat)
        box.addView(lon)
        AlertDialog.Builder(act)
            .setTitle("إحداثيات يدوية")
            .setView(box)
            .setPositiveButton("حفظ") { _, _ ->
                val la = westernDigits(lat.text.toString()).trim().toDoubleOrNull()
                val lo = westernDigits(lon.text.toString()).trim().toDoubleOrNull()
                if (la == null || lo == null || la < -90 || la > 90 || lo < -180 || lo > 180) {
                    Toast.makeText(act, "إحداثيات غير صالحة", Toast.LENGTH_LONG).show()
                } else {
                    val n = name.text.toString().trim().ifEmpty { "موقع مخصص" }
                    Loc.set(Place(n, la, lo, ZoneId.systemDefault().id, "", 0.0), true)
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
