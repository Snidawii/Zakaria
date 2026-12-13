package com.abood.zakariya

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import org.json.JSONArray
import org.json.JSONObject

/** مخزن واحد لكل البيانات. تستعمله الشاشة والخدمة والويدجت. */
object Store {

    /** كل ٣٣ تسبيحة: اهتزاز طويل وإكمال دورة. */
    const val MILESTONE = 33

    // نُبقي المفتاح القديم حتى لا يضيع العدّ السابق
    private const val ID = "tasbih"

    lateinit var appContext: Context
        private set
    private lateinit var prefs: SharedPreferences
    private var inited = false
    private val listeners = mutableListOf<() -> Unit>()

    /** للإعدادات الصغيرة (القبلة والقرآن). */
    val sp: SharedPreferences get() = prefs

    fun init(ctx: Context) {
        if (inited) return
        appContext = ctx.applicationContext
        prefs = appContext.getSharedPreferences("zakariya", Context.MODE_PRIVATE)
        inited = true
    }

    // ---------- المسبحة ----------

    fun count(): Int = prefs.getInt("c_$ID", 0)
    fun total(): Int = prefs.getInt("t_$ID", 0)

    fun resetCount() {
        prefs.edit().putInt("c_$ID", 0).apply()
        notifyChanged()
    }

    /** يزيد واحدة. يرجع true عند ٣٣ وكل مضاعفاتها. */
    fun bump(): Boolean {
        val c = count() + 1
        prefs.edit()
            .putInt("c_$ID", c)
            .putInt("t_$ID", total() + 1)
            .apply()
        Stats.add()
        val hit = c % MILESTONE == 0
        if (hit) Haptics.milestone(appContext) else Haptics.tick(appContext)
        notifyChanged()
        return hit
    }

    // ---------- الاهتزاز ----------

    var vibrationOn: Boolean
        get() = prefs.getBoolean("vibe_on", true)
        set(v) {
            prefs.edit().putBoolean("vibe_on", v).apply()
        }

    // ---------- الثيم ----------

    /** ٠ = نفس الهاتف، ١ = نهاري، ٢ = ليلي */
    var themeMode: Int
        get() {
            if (prefs.contains("theme_mode")) return prefs.getInt("theme_mode", 0).coerceIn(0, 2)
            if (prefs.contains("dark")) return if (prefs.getBoolean("dark", false)) 2 else 1
            return 0
        }
        set(v) {
            prefs.edit().putInt("theme_mode", v.coerceIn(0, 2)).apply()
            notifyChanged()
        }

    /** الوضع الليلي الفعلي الآن (يراعي «نفس الهاتف»). */
    val darkTheme: Boolean
        get() = when (themeMode) {
            1 -> false
            2 -> true
            else -> (appContext.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }

    fun themeModeName(m: Int = themeMode): String = when (m) {
        1 -> "نهاري"
        2 -> "ليلي"
        else -> "نفس الهاتف"
    }

    fun applyTheme() {
        AppCompatDelegate.setDefaultNightMode(
            when (themeMode) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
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
            CounterWidget.updateAll(appContext)
        } catch (e: Exception) {
            // الويدجت اختياري
        }
    }
}
