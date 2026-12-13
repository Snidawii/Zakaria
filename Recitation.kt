package com.abood.zakariya

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat

/** حالة التلاوة المشتركة بين الخدمة وواجهة القراءة، وقائمة القرّاء. */
object Recitation {

    class Reciter(val id: String, val name: String, val kbps: Int)

    /** معرّفات النسخ من cdn.islamic.network (تلاوة آية آية). */
    val RECITERS: List<Reciter> = listOf(
        Reciter("ar.alafasy", "مشاري العفاسي", 128),
        Reciter("ar.husary", "محمود خليل الحصري", 128),
        Reciter("ar.minshawi", "محمد صديق المنشاوي (مرتّل)", 128),
        Reciter("ar.minshawimujawwad", "محمد صديق المنشاوي (مجوّد)", 64),
        Reciter("ar.abdulbasit", "عبد الباسط عبد الصمد (مرتّل)", 192),
        Reciter("ar.abdulbasitmujawwad", "عبد الباسط عبد الصمد (مجوّد)", 192),
        Reciter("ar.sudais", "عبد الرحمن السديس", 192),
        Reciter("ar.shuraim", "سعود الشريم", 128),
        Reciter("ar.hudhaify", "علي الحذيفي", 128),
        Reciter("ar.ajamy", "أحمد بن علي العجمي", 128),
        Reciter("ar.muhammadayoub", "محمد أيوب", 128),
        Reciter("ar.muhammadjibreel", "محمد جبريل", 128)
    )

    const val ACTION_PLAY = "com.abood.zakariya.REC_PLAY"
    const val ACTION_TOGGLE = "com.abood.zakariya.REC_TOGGLE"
    const val ACTION_NEXT = "com.abood.zakariya.REC_NEXT"
    const val ACTION_PREV = "com.abood.zakariya.REC_PREV"
    const val ACTION_STOP = "com.abood.zakariya.REC_STOP"

    @Volatile var active = false
    @Volatile var playing = false
    @Volatile var loading = false
    @Volatile var surah = 1
    @Volatile var ayah = 1
    @Volatile var error: String? = null

    private val listeners = ArrayList<() -> Unit>()

    fun addListener(l: () -> Unit) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    /** تُستدعى من الخيط الرئيسي فقط. */
    fun notifyChanged() {
        for (l in ArrayList(listeners)) l()
    }

    fun reciter(): Reciter =
        RECITERS[Store.sp.getInt("rc_reciter", 0).coerceIn(0, RECITERS.size - 1)]

    var autoNext: Boolean
        get() = Store.sp.getBoolean("rc_auto", true)
        set(v) {
            Store.sp.edit().putBoolean("rc_auto", v).apply()
        }

    private var cum: IntArray? = null

    /** الرقم المتسلسل للآية في المصحف (١..٦٢٣٦). */
    @Synchronized
    fun number(s: Int, a: Int): Int {
        var c = cum
        if (c == null) {
            c = IntArray(116)
            var t = 0
            for (i in 1..114) {
                c[i] = t
                t += Quran.count(i)
            }
            cum = c
        }
        return c[s] + a
    }

    fun start(ctx: Context, s: Int, a: Int) {
        val i = Intent(ctx, RecitationService::class.java)
            .setAction(ACTION_PLAY).putExtra("s", s).putExtra("a", a)
        ContextCompat.startForegroundService(ctx, i)
    }

    fun send(ctx: Context, action: String) {
        if (!active && action != ACTION_STOP) return
        ContextCompat.startForegroundService(ctx, Intent(ctx, RecitationService::class.java).setAction(action))
    }

    fun pickReciter(ctx: Context, onDone: (() -> Unit)? = null) {
        val cur = Store.sp.getInt("rc_reciter", 0).coerceIn(0, RECITERS.size - 1)
        AlertDialog.Builder(ctx)
            .setTitle("اختر القارئ")
            .setSingleChoiceItems(RECITERS.map { it.name }.toTypedArray(), cur) { dlg, i ->
                Store.sp.edit().putInt("rc_reciter", i).apply()
                dlg.dismiss()
                if (active) start(ctx, surah, ayah)
                onDone?.invoke()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
