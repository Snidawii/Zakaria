package com.abood.zakariya

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * الاهتزاز. نستعمل نوع "منبّه" لأنه الأكثر موثوقية: يعمل والشاشة مقفلة
 * ومن الخدمة ولا يتأثر بإعداد "اهتزاز اللمس" الذي يعطّله كثير من المستخدمين.
 */
object Haptics {

    private fun vibrator(ctx: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    } catch (e: Exception) {
        null
    }

    fun available(ctx: Context): Boolean = vibrator(ctx)?.hasVibrator() == true

    private fun play(ctx: Context, effect: VibrationEffect, force: Boolean = false) {
        if (!force && !Store.sp.getBoolean("vibe_on", true)) return
        val v = vibrator(ctx) ?: return
        try {
                @Suppress("DEPRECATION")
            v.vibrate(
                effect,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        } catch (e: Exception) {
            try {
                v.vibrate(effect)
            } catch (e2: Exception) {
                // الاهتزاز اختياري
            }
        }
    }

    /** اختبار من الإعدادات: يعمل حتى لو الاهتزاز مطفأ. */
    fun test(ctx: Context) {
        play(
            ctx,
            VibrationEffect.createWaveform(longArrayOf(0L, 240L, 110L, 460L), intArrayOf(0, 255, 0, 255), -1),
            true
        )
    }

    /** اهتزازة قصيرة مع كل تسبيحة. */
    fun tick(ctx: Context) {
        play(ctx, VibrationEffect.createOneShot(40L, 255))
    }

    /** اهتزازة طويلة (نبضتان) عند ٣٣ وكل مضاعفاتها. */
    fun milestone(ctx: Context) {
        play(
            ctx,
            VibrationEffect.createWaveform(
                longArrayOf(0L, 240L, 110L, 460L),
                intArrayOf(0, 255, 0, 255),
                -1
            )
        )
    }

    /** عند التوجّه الصحيح للقبلة. */
    fun aligned(ctx: Context) {
        play(ctx, VibrationEffect.createOneShot(80L, 200))
    }
}
