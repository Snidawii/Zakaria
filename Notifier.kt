package com.abood.zakariya

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** جدولة وعرض تنبيهات الصلاة وتذكيرات التسبيح. */
object Notifier {

    const val ACTION = "com.abood.zakariya.ALARM"
    private const val CH_PRAYER = "prayer"
    private const val CH_REMIND = "remind"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH_PRAYER, "تنبيهات الصلاة", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_REMIND, "تذكير التسبيح", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    private fun baseIntent(ctx: Context): Intent =
        Intent(ctx, AlarmReceiver::class.java).setAction(ACTION)

    private fun cancelAll(ctx: Context, am: AlarmManager) {
        val codes = ArrayList<Int>()
        for (day in 0..2) {
            for (i in 0..5) {
                codes.add(1000 + day * 10 + i)
                codes.add(1500 + day * 10 + i)
                codes.add(2000 + day * 10 + i)
            }
        }
        for (c in codes) {
            val pi = PendingIntent.getBroadcast(
                ctx, c, baseIntent(ctx), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
    }

    private fun setAlarm(
        ctx: Context, am: AlarmManager, code: Int, at: Long, exact: Boolean,
        kind: String, idx: Int, text: String, zoneId: String, place: String
    ) {
        val intent = baseIntent(ctx)
            .putExtra("kind", kind)
            .putExtra("idx", idx)
            .putExtra("at", at)
            .putExtra("text", text)
            .putExtra("zone", zoneId)
            .putExtra("place", place)
        val pi = PendingIntent.getBroadcast(
            ctx, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        try {
            if (exact && canExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } catch (e2: Exception) {
                // لا نستطيع الجدولة
            }
        }
    }

    /** يلغي القديم ويجدول اليوم ويومين بعده. يُستدعى عند التغيير وبعد كل تنبيه وعند إقلاع الجهاز. */
    fun scheduleAll(ctx0: Context) {
        try {
            val ctx = ctx0.applicationContext
            Store.init(ctx)
            channels(ctx)
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            cancelAll(ctx, am)
            val sp = Store.sp
            val prayerOn = sp.getBoolean("pn_on", true)
            val before = sp.getInt("pn_before", 0)
            val remOn = sp.getBoolean("rm_on", true)
            if (!prayerOn && !remOn) return
            val now = System.currentTimeMillis()
            val place = Loc.current()
            val zone = place.zone()
            val today = LocalDate.now(zone)
            for (day in 0..2) {
                val date = today.plusDays(day.toLong())
                val times = PrayerCalc.forDate(date, place)
                if (prayerOn) {
                    for (i in 0..5) {
                        if (!sp.getBoolean("pn_$i", i != 1)) continue
                        val t = times[i] ?: continue
                        val at = t.toInstant().toEpochMilli()
                        if (at > now) {
                            setAlarm(ctx, am, 1000 + day * 10 + i, at, true, "prayer", i, "", zone.id, place.name)
                        }
                        if (before > 0 && i != 1) {
                            val bt = at - before * 60_000L
                            if (bt > now) {
                                setAlarm(ctx, am, 1500 + day * 10 + i, bt, true, "before", i, before.toString(), zone.id, place.name)
                            }
                        }
                    }
                }
                if (remOn) {
                    val rts = Reminders.times(date, zone, times)
                    for ((i, t) in rts.withIndex()) {
                        val at = t.toInstant().toEpochMilli()
                        if (at > now) {
                            val m = Reminders.message(ctx, date, i)
                            setAlarm(ctx, am, 2000 + day * 10 + i, at, false, "remind", i, m.body(), zone.id, place.name)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // التنبيهات اختيارية ولا يجب أن توقف التطبيق
        }
    }

    // ---------- العرض ----------

    fun show(ctx: Context, intent: Intent) {
        Store.init(ctx)
        channels(ctx)
        val kind = intent.getStringExtra("kind") ?: return
        val idx = intent.getIntExtra("idx", 0).coerceIn(0, 5)
        val at = intent.getLongExtra("at", 0L)
        val late = System.currentTimeMillis() - at
        val zone = try {
            ZoneId.of(intent.getStringExtra("zone") ?: "")
        } catch (e: Exception) {
            ZoneId.systemDefault()
        }
        val place = intent.getStringExtra("place") ?: ""
        val timeText = fmtZoned(Instant.ofEpochMilli(at).atZone(zone), use24h())
        val name = PrayerCalc.NAMES[idx]
        val title: String
        val text: String
        val channel: String
        when (kind) {
            "prayer" -> {
                if (late > 15 * 60_000L) return
                title = if (idx == 1) "الشروق · انتهى وقت الفجر" else "حان الآن موعد صلاة $name"
                text = "$place · $timeText"
                channel = CH_PRAYER
            }
            "before" -> {
                if (late > 5 * 60_000L) return
                val mins = intent.getStringExtra("text") ?: ""
                title = "بقي " + arabicDigits(mins) + " دقيقة على صلاة $name"
                text = "$place · $timeText"
                channel = CH_PRAYER
            }
            else -> {
                if (late > 3 * 3_600_000L) return
                title = "زكريا · وقت التسبيح"
                text = intent.getStringExtra("text") ?: "سبحان الله وبحمده"
                channel = CH_REMIND
            }
        }
        post(ctx, channel, intent.getIntExtra("code", (at % 100000).toInt()), title, text)
    }

    /** إشعار تجريبي من الإعدادات. */
    fun showTest(ctx: Context) {
        Store.init(ctx)
        channels(ctx)
        val m = Reminders.message(ctx, LocalDate.now(), 0)
        post(ctx, CH_REMIND, 3999, "زكريا · وقت التسبيح", m.body())
    }

    private fun post(ctx: Context, channel: String, id: Int, title: String, text: String) {
        if (!canNotify(ctx)) return
        val open = PendingIntent.getActivity(
            ctx, 7, Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFFD9B24C.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(if (channel == CH_PRAYER) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (channel == CH_PRAYER) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (e: SecurityException) {
            // لا إذن للإشعارات
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Notifier.ACTION) return
        try {
            Notifier.show(context, intent)
        } catch (e: Exception) {
            // نكمل الجدولة
        }
        Notifier.scheduleAll(context)
    }
}

/** بعد إعادة التشغيل أو تحديث التطبيق أو تغيّر الوقت: نعيد الجدولة. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notifier.scheduleAll(context)
    }
}
