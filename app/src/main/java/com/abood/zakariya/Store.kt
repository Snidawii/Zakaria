package com.abood.zakariya

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.appcompat.app.AppCompatDelegate
import org.json.JSONArray
import org.json.JSONObject

data class CounterInfo(val id: String, val title: String, val text: String)

/** مخزن واحد لكل البيانات. تستعمله الشاشة والخدمة والويدجت. */
object Store {

    const val ISTIGHFAR = "istighfar"
    const val TASBIH = "tasbih"

    val counters = listOf(
        CounterInfo(ISTIGHFAR, "الاستغفار", "أستغفر الله العظيم وأتوب إليه"),
        CounterInfo(TASBIH, "التسبيح", "سبحان الله وبحمده")
    )

    lateinit var appContext: Context
        private set
    private lateinit var prefs: SharedPreferences
    private var inited = false
    private val listeners = mutableListOf<() -> Unit>()

    fun init(ctx: Context) {
        if (inited) return
        appContext = ctx.applicationContext
        prefs = appContext.getSharedPreferences("zakariya", Context.MODE_PRIVATE)
        inited = true
    }

    // ---------- العدّادات ----------

    var currentId: String
        get() = prefs.getString("cur", ISTIGHFAR) ?: ISTIGHFAR
        set(v) {
            prefs.edit().putString("cur", v).apply()
        }

    fun count(id: String): Int = prefs.getInt("c_$id", 0)
    fun total(id: String): Int = prefs.getInt("t_$id", 0)
    fun target(id: String): Int = prefs.getInt("tg_$id", 33)

    fun setTarget(id: String, value: Int) {
        prefs.edit().putInt("tg_$id", value).apply()
        notifyChanged()
    }

    fun resetCount(id: String) {
        prefs.edit().putInt("c_$id", 0).apply()
        notifyChanged()
    }

    /** يزيد واحدة. يرجع true إذا وصل إلى الهدف (أو مضاعفاته). */
    fun bump(id: String): Boolean {
        val c = count(id) + 1
        prefs.edit()
            .putInt("c_$id", c)
            .putInt("t_$id", total(id) + 1)
            .apply()
        val tg = target(id)
        val milestone = if (tg > 0) tg else 33
        val hit = c % milestone == 0
        vibrate(if (hit) 400L else 25L)
        notifyChanged()
        return hit
    }

    private fun vibrate(ms: Long) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
            // الاهتزاز اختياري
        }
    }

    // ---------- الثيم ----------

    var darkTheme: Boolean
        get() = prefs.getBoolean("dark", false)
        set(v) {
            prefs.edit().putBoolean("dark", v).apply()
        }

    fun applyTheme() {
        AppCompatDelegate.setDefaultNightMode(
            if (darkTheme) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    // ---------- الأذكار الخاصة ----------

    fun customList(): List<Dhikr> {
        val out = ArrayList<Dhikr>()
        try {
            val arr = JSONArray(prefs.getString("custom", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Dhikr("خاص", o.getString("t"), o.optString("s", ""), true))
            }
        } catch (e: Exception) {
            // نتجاهل البيانات التالفة
        }
        return out
    }

    private fun customArray(): JSONArray =
        try {
            JSONArray(prefs.getString("custom", "[]") ?: "[]")
        } catch (e: Exception) {
            JSONArray()
        }

    fun addCustom(text: String, source: String) {
        val arr = customArray()
        val o = JSONObject()
        o.put("t", text)
        o.put("s", source)
        arr.put(o)
        prefs.edit()
            .putString("custom", arr.toString())
            .putString("shown", text)
            .apply()
        notifyChanged()
    }

    fun removeCustom(text: String) {
        val arr = customArray()
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("t") != text) out.put(o)
        }
        prefs.edit().putString("custom", out.toString()).apply()
        notifyChanged()
    }

    // ---------- الذكر المعروض (الشاشة والويدجت) ----------

    fun shownDhikr(): Dhikr {
        val all = Library.all()
        val t = prefs.getString("shown", null)
        return all.firstOrNull { it.text == t }
            ?: all.firstOrNull()
            ?: Dhikr("", "سبحان الله وبحمده", "")
    }

    fun setShown(text: String) {
        prefs.edit().putString("shown", text).apply()
        notifyChanged()
    }

    fun nextRandom() {
        val all = Library.all()
        if (all.isEmpty()) return
        val cur = prefs.getString("shown", null)
        val pool = all.filter { it.text != cur }
        val pick = (if (pool.isEmpty()) all else pool).random()
        prefs.edit().putString("shown", pick.text).apply()
        notifyChanged()
    }

    // ---------- المستمعون ----------

    fun addListener(l: () -> Unit) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    fun notifyChanged() {
        for (l in listeners.toList()) l()
        try {
            ZakariyaWidget.updateAll(appContext)
        } catch (e: Exception) {
            // الويدجت اختياري
        }
    }
}
