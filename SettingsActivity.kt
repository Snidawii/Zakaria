package com.abood.zakariya

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

/** الإعدادات: الاهتزاز، المواقيت، تنبيهات الصلاة، تذكير التسبيح، معلومات الجهاز. */
class SettingsActivity : AppCompatActivity() {

    private val dp by lazy { resources.displayMetrics.density }
    private lateinit var box: LinearLayout
    private val gps = GpsHelper(this)
    private val locListener: () -> Unit = { render() }

    private val notifPerm =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            Notifier.scheduleAll(this)
            render()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContentView(R.layout.activity_settings)
        findViewById<TextView>(R.id.tbTitle).text = "الإعدادات والتنبيهات"
        findViewById<View>(R.id.tbBack).setOnClickListener { finish() }
        box = findViewById(R.id.content)
    }

    override fun onResume() {
        super.onResume()
        Loc.addListener(locListener)
        render()
    }

    override fun onPause() {
        Loc.removeListener(locListener)
        Notifier.scheduleAll(this)
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) LauncherIcon.sync(this)
    }

    // ---------- بناء الواجهة ----------

    private fun px(v: Int) = (v * dp).toInt()

    private fun section(title: String) {
        val t = TextView(this)
        t.text = title
        t.textSize = 14f
        t.setTextColor(ContextCompat.getColor(this, R.color.gold))
        t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(px(6), px(18), px(6), px(6))
        box.addView(t, lp)
    }

    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setBackgroundResource(R.drawable.card_bg)
        box.addView(
            c,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        return c
    }

    private fun divider(c: LinearLayout) {
        if (c.childCount == 0) return
        val v = View(this)
        v.setBackgroundColor(ContextCompat.getColor(this, R.color.line))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        lp.setMargins(px(14), 0, px(14), 0)
        c.addView(v, lp)
    }

    private fun textCol(title: String, sub: String?): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val t = TextView(this)
        t.text = title
        t.textSize = 16f
        t.setTextColor(ContextCompat.getColor(this, R.color.fg))
        col.addView(t)
        if (!sub.isNullOrEmpty()) {
            val s = TextView(this)
            s.text = sub
            s.textSize = 13f
            s.setTextColor(ContextCompat.getColor(this, R.color.muted))
            col.addView(s)
        }
        return col
    }

    private fun rowBase(c: LinearLayout): LinearLayout {
        divider(c)
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(px(16), px(12), px(16), px(12))
        val tv = TypedValue()
        if (theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            r.setBackgroundResource(tv.resourceId)
        }
        c.addView(
            r,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        return r
    }

    private fun row(c: LinearLayout, title: String, sub: String?, onClick: () -> Unit) {
        val r = rowBase(c)
        r.addView(textCol(title, sub), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        r.isClickable = true
        r.isFocusable = true
        r.setOnClickListener { onClick() }
    }

    private fun switchRow(
        c: LinearLayout, title: String, sub: String?, key: String, def: Boolean,
        after: (() -> Unit)? = null
    ) {
        val r = rowBase(c)
        r.addView(textCol(title, sub), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val sw = SwitchCompat(this)
        sw.isChecked = Store.sp.getBoolean(key, def)
        sw.setOnCheckedChangeListener { _, on ->
            Store.sp.edit().putBoolean(key, on).apply()
            after?.invoke()
        }
        r.addView(sw)
        r.setOnClickListener { sw.toggle() }
    }

    private fun choice(title: String, items: List<String>, current: Int, onPick: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(items.toTypedArray(), current) { dlg, i ->
                onPick(i)
                dlg.dismiss()
                render()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun info(c: LinearLayout, text: String) {
        divider(c)
        val t = TextView(this)
        t.text = text
        t.textSize = 13f
        t.setLineSpacing(0f, 1.2f)
        t.setTextColor(ContextCompat.getColor(this, R.color.muted))
        t.setPadding(px(16), px(12), px(16), px(12))
        c.addView(t)
    }

    // ---------- المحتوى ----------

    private fun render() {
        if (!::box.isInitialized) return
        box.removeAllViews()
        val sp = Store.sp
        val place = Loc.current()

        // المظهر
        section("المظهر")
        val ac = card()
        row(ac, "مظهر التطبيق", Store.themeModeName()) {
            choice("مظهر التطبيق", listOf("نفس الهاتف", "نهاري (أبيض وذهبي)", "ليلي (أسود وذهبي)"), Store.themeMode) {
                Store.themeMode = it
                Store.applyTheme()
            }
        }
        switchRow(
            ac, "أيقونة الهاتف حسب المظهر",
            "تتحوّل بين أسود وذهبي وأبيض وذهبي عند الخروج من التطبيق، وقد تتأخر بعض اللانشرات في إظهارها",
            "icon_follow", true
        )

        // عام
        section("عام")
        var c = card()
        switchRow(c, "اهتزاز المسبحة", "اهتزاز قصير مع كل تسبيحة وأطول عند ٣٣", "vibe_on", true)
        row(c, "اختبار الاهتزاز", "إذا ما اهتز الجوال افحص وضع توفير الطاقة والوضع الصامت") {
            if (Haptics.available(this)) {
                Haptics.test(this)
            } else {
                Toast.makeText(this, "هذا الجهاز لا يدعم الاهتزاز", Toast.LENGTH_LONG).show()
            }
        }
        switchRow(c, "نظام ٢٤ ساعة", "عرض الأوقات بدون ص/م", "p_24h", false)
        row(c, "طريقة الاستعمال", null) { Dialogs.guide(this) }

        // المواقيت
        section("مواقيت الصلاة")
        c = card()
        val elevTxt = if (place.elev > 0) " · ارتفاع ${arabicNum(place.elev.toInt())} م" else ""
        row(c, "الموقع", place.name + elevTxt) { CityPicker.show(this, gps) }

        val methodId = sp.getString("pm_method", "auto") ?: "auto"
        val methodNames = ArrayList<String>()
        methodNames.add("تلقائي حسب البلد")
        for (m in PrayerCalc.METHODS) methodNames.add(m.name + " (" + m.describe() + ")")
        val curM = PrayerCalc.methodFor(methodId, place.cc)
        row(
            c, "طريقة الحساب",
            if (methodId == "auto") "تلقائي: ${curM.name}" else curM.name
        ) {
            val idx = if (methodId == "auto") 0 else PrayerCalc.METHODS.indexOfFirst { it.id == methodId } + 1
            choice("طريقة الحساب", methodNames, idx) { i ->
                sp.edit().putString("pm_method", if (i == 0) "auto" else PrayerCalc.METHODS[i - 1].id).apply()
                Notifier.scheduleAll(this)
            }
        }
        val asrItems = listOf("الشافعي والجمهور (ظل المثل)", "الحنفي (ظل المثلين)")
        row(c, "وقت العصر", asrItems[sp.getInt("pm_asr", 0).coerceIn(0, 1)]) {
            choice("وقت العصر", asrItems, sp.getInt("pm_asr", 0).coerceIn(0, 1)) { i ->
                sp.edit().putInt("pm_asr", i).apply()
                Notifier.scheduleAll(this)
            }
        }
        val roundItems = listOf("إسقاط الثواني (كما في جداول طقس العرب)", "تقريب لأقرب دقيقة")
        row(c, "تقريب الدقائق", roundItems[sp.getInt("pm_round", 0).coerceIn(0, 1)]) {
            choice("تقريب الدقائق", roundItems, sp.getInt("pm_round", 0).coerceIn(0, 1)) { i ->
                sp.edit().putInt("pm_round", i).apply()
                Notifier.scheduleAll(this)
            }
        }
        switchRow(
            c, "احتساب ارتفاع المدينة", "يعدّل الشروق والغروب قليلاً في المدن المرتفعة", "pm_elev", true
        ) { Notifier.scheduleAll(this) }
        row(c, "تعديل دقائق كل صلاة", offsetsSummary()) { offsetsDialog() }

        // تنبيهات الصلاة
        section("تنبيهات الصلاة")
        c = card()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            row(c, "السماح بالإشعارات", "مطلوب لتنبيهات الصلاة والتذكير") {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        switchRow(c, "تنبيه عند دخول الوقت", null, "pn_on", true) { Notifier.scheduleAll(this) }
        for (i in 0 until 6) {
            switchRow(c, PrayerCalc.NAMES[i], null, "pn_$i", i != 1) { Notifier.scheduleAll(this) }
        }
        val beforeVals = intArrayOf(0, 5, 10, 15, 20, 30)
        val beforeItems = beforeVals.map { if (it == 0) "بدون" else arabicNum(it) + " دقيقة" }
        val curB = beforeVals.indexOf(sp.getInt("pn_before", 0)).coerceAtLeast(0)
        row(c, "تنبيه مسبق قبل الصلاة", beforeItems[curB]) {
            choice("تنبيه قبل الصلاة بـ", beforeItems, curB) { i ->
                sp.edit().putInt("pn_before", beforeVals[i]).apply()
                Notifier.scheduleAll(this)
            }
        }
        if (Build.VERSION.SDK_INT >= 31 && !Notifier.canExact(this)) {
            row(c, "السماح بالمنبّهات الدقيقة", "بدونه قد يتأخر التنبيه بضع دقائق") {
                try {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                    )
                } catch (e: Exception) {
                    Toast.makeText(this, "افتح إعدادات التطبيق من الجوال وفعّل المنبّهات", Toast.LENGTH_LONG).show()
                }
            }
        }

        // التلاوة
        section("التلاوة")
        c = card()
        row(c, "القارئ", Recitation.reciter().name) { Recitation.pickReciter(this) { render() } }
        switchRow(c, "متابعة تلقائية", "بعد انتهاء الآية تبدأ التالية حتى نهاية السورة", "rc_auto", true)
        val mb = AudioCache.size(this) / (1024 * 1024)
        row(c, "مسح التلاوات المحفوظة مؤقتاً", arabicNum(mb.toInt()) + " ميغابايت") {
            AudioCache.clear(this)
            render()
        }
        info(c, "تُبثّ التلاوة آية آية من everyayah.com وتُحفظ مؤقتاً على الجهاز بعد أول استماع.")

        // تذكير التسبيح
        section("تذكير التسبيح")
        c = card()
        switchRow(
            c, "تذكير بأوقات عشوائية", "رسالة هادئة بآية أو حديث أو كلمة طيبة", "rm_on", true
        ) { Notifier.scheduleAll(this) }
        val nCur = sp.getInt("rm_n", 3).coerceIn(1, 6)
        row(c, "عدد التذكيرات يومياً", arabicNum(nCur)) {
            choice("عدد التذكيرات يومياً", (1..6).map { arabicNum(it) }, nCur - 1) { i ->
                sp.edit().putInt("rm_n", i + 1).apply()
                Notifier.scheduleAll(this)
            }
        }
        row(c, "من الساعة", clockOf(sp.getInt("rm_from", 540))) { pickTime("rm_from", 540) }
        row(c, "إلى الساعة", clockOf(sp.getInt("rm_to", 1260))) { pickTime("rm_to", 1260) }
        row(c, "جرّب تذكيراً الآن", "يظهر إشعار تجريبي") {
            if (!Notifier.canNotify(this)) {
                Toast.makeText(this, "فعّل الإشعارات للتطبيق أولاً", Toast.LENGTH_LONG).show()
            } else {
                Notifier.showTest(this)
            }
        }

        // الجهاز
        section("معلومات الجهاز")
        c = card()
        info(c, sensorReport())
        row(c, "عن التطبيق والمصادر", null) { Dialogs.about(this) }
    }

    private fun clockOf(mins: Int): String = fmtClock(mins / 60, mins % 60, use24h())

    private fun pickTime(key: String, def: Int) {
        val cur = Store.sp.getInt(key, def)
        TimePickerDialog(this, { _, h, m ->
            Store.sp.edit().putInt(key, h * 60 + m).apply()
            Notifier.scheduleAll(this)
            render()
        }, cur / 60, cur % 60, use24h()).show()
    }

    private fun offsetsSummary(): String {
        val parts = ArrayList<String>()
        for (i in 0 until 6) {
            val v = Store.sp.getInt("pm_off_$i", 0)
            if (v != 0) parts.add(PrayerCalc.NAMES[i] + " " + (if (v > 0) "+" else "") + arabicNum(v))
        }
        return if (parts.isEmpty()) "بدون تعديل" else parts.joinToString("، ")
    }

    private fun offsetsDialog() {
        val sp = Store.sp
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(px(20), px(8), px(20), 0)
        for (i in 0 until 6) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            val name = TextView(this)
            name.text = PrayerCalc.NAMES[i]
            name.textSize = 16f
            val val_ = TextView(this)
            val_.textSize = 16f
            val_.gravity = Gravity.CENTER
            fun show() {
                val v = sp.getInt("pm_off_$i", 0)
                val_.text = (if (v > 0) "+" else "") + arabicNum(v) + " د"
            }
            fun step(delta: Int) {
                val v = (sp.getInt("pm_off_$i", 0) + delta).coerceIn(-30, 30)
                sp.edit().putInt("pm_off_$i", v).apply()
                show()
            }
            show()
            val minus = TextView(this)
            minus.text = "−"
            minus.textSize = 24f
            minus.gravity = Gravity.CENTER
            minus.setBackgroundResource(R.drawable.round_btn)
            minus.setOnClickListener { step(-1) }
            val plus = TextView(this)
            plus.text = "+"
            plus.textSize = 24f
            plus.gravity = Gravity.CENTER
            plus.setBackgroundResource(R.drawable.round_btn)
            plus.setOnClickListener { step(1) }
            r.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            r.addView(minus, LinearLayout.LayoutParams(px(40), px(40)))
            r.addView(val_, LinearLayout.LayoutParams(px(70), LinearLayout.LayoutParams.WRAP_CONTENT))
            r.addView(plus, LinearLayout.LayoutParams(px(40), px(40)))
            col.addView(r, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.bottomMargin = px(8) })
        }
        AlertDialog.Builder(this)
            .setTitle("تعديل دقائق كل صلاة")
            .setView(col)
            .setPositiveButton("تم") { _, _ ->
                Notifier.scheduleAll(this)
                render()
            }
            .setNeutralButton("تصفير الكل") { _, _ ->
                val e = Store.sp.edit()
                for (i in 0 until 6) e.remove("pm_off_$i")
                e.apply()
                Notifier.scheduleAll(this)
                render()
            }
            .show()
    }

    private fun sensorReport(): String {
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        fun has(t: Int) = if (sm?.getDefaultSensor(t) != null) "✓" else "✗"
        return "حسّاسات البوصلة في جوالك:\n" +
            "المغناطيس: " + has(Sensor.TYPE_MAGNETIC_FIELD) + "   التسارع: " + has(Sensor.TYPE_ACCELEROMETER) + "\n" +
            "متجه الدوران: " + has(Sensor.TYPE_ROTATION_VECTOR) + "   الدوران المغناطيسي: " +
            has(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR) + "\n" +
            "إذا كان المغناطيس ✗ فجوالك لا يحتوي بوصلة، وصفحة القبلة تعرض الاتجاه ثابتاً."
    }
}
