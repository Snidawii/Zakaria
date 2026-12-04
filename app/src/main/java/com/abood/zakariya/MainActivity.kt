package com.abood.zakariya

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment

/** الشاشة الرئيسية: ثلاث صفحات (المسبحة، القبلة، القرآن) وشريط تنقل سفلي. */
class MainActivity : AppCompatActivity() {

    private val tags = arrayOf("tasbih", "qibla", "quran")
    private var current = 0
    private lateinit var items: Array<View>

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContentView(R.layout.activity_main)

        items = arrayOf(
            findViewById(R.id.nav_tasbih),
            findViewById(R.id.nav_qibla),
            findViewById(R.id.nav_quran)
        )
        for ((i, v) in items.withIndex()) v.setOnClickListener { select(i) }

        current = savedInstanceState?.getInt("tab", 0) ?: 0
        select(current)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current)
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
        1 -> QiblaFragment()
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
        }
        tx.commit()
        VolumeService.blockCount = i != 0
    }

    // ---------- الجلسة ----------

    fun startSession() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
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
