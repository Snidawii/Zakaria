package com.abood.zakariya

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import android.widget.ImageView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment

/** الشاشة الرئيسية: أربع صفحات (المسبحة، المواقيت، القبلة، القرآن) وقائمة جانبية. */
class MainActivity : AppCompatActivity() {

    companion object {
        /** المقدمة تظهر مرة واحدة عند بدء العملية فقط. */
        private var introShown = false
    }

    private val tags = arrayOf("tasbih", "prayer", "qibla", "quran")
    private var current = 0
    private lateinit var items: Array<View>
    private lateinit var drawerItems: Array<View>
    private lateinit var drawer: DrawerLayout
    private lateinit var drawerPanel: View
    private lateinit var drawerTheme: ImageView

    val gps = GpsHelper(this)

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            Notifier.scheduleAll(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContentView(R.layout.activity_main)

        drawer = findViewById(R.id.drawer)
        drawerPanel = findViewById(R.id.drawerPanel)
        drawerTheme = findViewById(R.id.drawerTheme)

        items = arrayOf(
            findViewById(R.id.nav_tasbih),
            findViewById(R.id.nav_prayer),
            findViewById(R.id.nav_qibla),
            findViewById(R.id.nav_quran)
        )
        for ((i, v) in items.withIndex()) v.setOnClickListener { select(i) }

        drawerItems = arrayOf(
            findViewById(R.id.dr_tasbih),
            findViewById(R.id.dr_prayer),
            findViewById(R.id.dr_qibla),
            findViewById(R.id.dr_quran)
        )
        for ((i, v) in drawerItems.withIndex()) {
            v.setOnClickListener {
                closeDrawer()
                select(i)
            }
        }
        findViewById<View>(R.id.dr_library).setOnClickListener {
            closeDrawer()
            startActivity(Intent(this, LibraryActivity::class.java))
        }
        findViewById<View>(R.id.dr_stats).setOnClickListener {
            closeDrawer()
            startActivity(Intent(this, StatsActivity::class.java))
        }
        findViewById<View>(R.id.dr_settings).setOnClickListener {
            closeDrawer()
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.dr_about).setOnClickListener {
            closeDrawer()
            Dialogs.about(this)
        }

        // زر الوضع يدوّر: نفس الهاتف ← نهاري ← ليلي
        updateThemeIcon()
        drawerTheme.setOnClickListener {
            Store.themeMode = (Store.themeMode + 1) % 3
            Toast.makeText(this, "المظهر: " + Store.themeModeName(), Toast.LENGTH_SHORT).show()
            Store.applyTheme()
            updateThemeIcon()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    drawer.isDrawerOpen(drawerPanel) -> closeDrawer()
                    current != 0 -> select(0)
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })

        current = savedInstanceState?.getInt("tab", 0) ?: 0
        select(current)

        setupIntro(savedInstanceState == null)
        Notifier.scheduleAll(this)
    }

    private fun updateThemeIcon() {
        drawerTheme.setImageResource(
            when (Store.themeMode) {
                1 -> R.drawable.ic_sun
                2 -> R.drawable.ic_moon
                else -> R.drawable.ic_auto
            }
        )
    }

    private fun setupIntro(fresh: Boolean) {
        val intro = findViewById<IntroView>(R.id.intro)
        if (fresh) {
            intro.visibility = View.VISIBLE
            intro.onFinished = {
                introShown = true
                intro.visibility = View.GONE
                onIntroDone()
            }
            intro.post { intro.start() }
        } else {
            val first = !introShown
            introShown = true
            intro.visibility = View.GONE
            if (first) intro.post { onIntroDone() }
        }
    }

    /** بعد المقدمة: دليل الاستعمال مرة واحدة، ثم طلب إذن الإشعارات. */
    private fun onIntroDone() {
        if (isFinishing) return
        val sp = Store.sp
        if (!sp.getBoolean("guide_seen", false)) {
            sp.edit().putBoolean("guide_seen", true).apply()
            Dialogs.guide(this) { askNotifOnce() }
        } else {
            askNotifOnce()
        }
    }

    private fun askNotifOnce() {
        val sp = Store.sp
        if (sp.getBoolean("asked_notif", false)) return
        sp.edit().putBoolean("asked_notif", true).apply()
        askNotifPermission()
    }

    fun askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun openDrawer() {
        drawer.openDrawer(drawerPanel)
    }

    private fun closeDrawer() {
        drawer.closeDrawer(drawerPanel)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) LauncherIcon.sync(this)
    }

    override fun onResume() {
        super.onResume()
        VolumeService.blockCount = current != 0
    }

    override fun onPause() {
        // الشاشة مقفلة أو التطبيق بالخلفية: الجلسة تعدّ دائماً
        VolumeService.blockCount = false
        super.onPause()
    }

    private fun newFragment(i: Int): Fragment = when (i) {
        0 -> TasbihFragment()
        1 -> PrayerFragment()
        2 -> QiblaFragment()
        else -> QuranFragment()
    }

    fun select(i: Int) {
        current = i
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        for (k in tags.indices) {
            var f = fm.findFragmentByTag(tags[k])
            if (k == i) {
                if (f == null) {
                    f = newFragment(k)
                    tx.add(R.id.container, f, tags[k])
                }
                tx.show(f)
            } else if (f != null) {
                tx.hide(f)
            }
            items[k].isSelected = k == i
            drawerItems[k].isSelected = k == i
        }
        tx.commit()
        VolumeService.blockCount = i != 0
    }

    // ---------- الجلسة ----------

    fun startSession() {
        askNotifPermission()
        ContextCompat.startForegroundService(this, Intent(this, VolumeService::class.java))
    }

    fun stopSession() {
        stopService(Intent(this, VolumeService::class.java))
    }

    /** أثناء الجلسة: زرّا الصوت يعطيان +١ في صفحة المسبحة فقط، ولا يتغير صوت الجهاز. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (VolumeService.running &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (current == 0 && event.repeatCount == 0) Store.bump()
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
}
