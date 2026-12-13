package com.abood.zakariya

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat

/** حالة التلاوة المشتركة بين الخدمة وواجهة القراءة، وقائمة القرّاء. */
object Recitation {

    /** id = اسم المجلد في everyayah.com */
    class Reciter(val id: String, val name: String)

    /** قائمة احتياطية صغيرة تُستعمل إن لم يُحمَّل assets/reciters.txt وقت البناء. */
    private val FALLBACK: List<Reciter> = listOf(
        Reciter("Husary_128kbps", "محمود خليل الحصري (مرتّل)"),
        Reciter("Abdul_Basit_Murattal_192kbps", "عبد الباسط عبد الصمد (مرتّل)"),
        Reciter("Minshawy_Murattal_128kbps", "محمد صديق المنشاوي (مرتّل)"),
        Reciter("Abdurrahmaan_As-Sudais_192kbps", "عبد الرحمن السديس"),
        Reciter("Saood_ash-Shuraym_128kbps", "سعود الشريم"),
        Reciter("Maher_AlMuaiqly_64kbps", "ماهر المعيقلي"),
        Reciter("Ghamadi_40kbps", "سعد الغامدي"),
        Reciter("Hudhaify_128kbps", "علي الحذيفي"),
        Reciter("Yasser_Ad-Dussary_128kbps", "ياسر الدوسري"),
        Reciter("Salah_Al_Budair_128kbps", "صلاح البدير"),
        Reciter("Muhammad_Ayyoub_128kbps", "محمد أيوب"),
        Reciter("Muhammad_Jibreel_128kbps", "محمد جبريل")
    )

    @Volatile
    var RECITERS: List<Reciter> = FALLBACK
        private set
    private var loaded = false

    /** يقرأ assets/reciters.txt (folder|name). آمن للاستدعاء أكثر من مرة. */
    @Synchronized
    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        try {
            val out = ArrayList<Reciter>()
            ctx.applicationContext.assets.open("reciters.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val l = raw.trim()
                    if (l.isEmpty() || l.startsWith("#")) continue
                    val p = l.split('|', limit = 2)
                    if (p.size == 2 && p[0].isNotBlank() && p[1].isNotBlank()) out.add(Reciter(p[0].trim(), p[1].trim()))
                }
            }
            if (out.size >= 3) RECITERS = out
        } catch (e: Exception) {
            // نبقى على القائمة الاحتياطية
        }
    }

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

    private fun currentIndex(): Int {
        val saved = Store.sp.getString("rc_rec", null)
        val i = RECITERS.indexOfFirst { it.id == saved }
        return if (i >= 0) i else 0
    }

    fun reciter(): Reciter = RECITERS[currentIndex()]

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
        val list = RECITERS
        val cur = currentIndex()
        AlertDialog.Builder(ctx)
            .setTitle("اختر القارئ")
            .setSingleChoiceItems(list.map { it.name }.toTypedArray(), cur) { dlg, i ->
                Store.sp.edit().putString("rc_rec", list[i].id).apply()
                dlg.dismiss()
                if (active) start(ctx, surah, ayah)
                onDone?.invoke()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }
}
