package com.abood.zakariya

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * أيقونة التطبيق على شاشة الهاتف: أسود وذهبي في الوضع الليلي، أبيض وذهبي في النهاري.
 * تُبدَّل بتفعيل أحد اسمين بديلين (activity-alias) عند خروج المستخدم من التطبيق،
 * لأن بعض اللانشرات تغلق التطبيق أو تُعيد رسم الشاشة عند التبديل.
 */
object LauncherIcon {
    private const val DARK = "com.abood.zakariya.LauncherDark"
    private const val LIGHT = "com.abood.zakariya.LauncherLight"

    var follow: Boolean
        get() = Store.sp.getBoolean("icon_follow", true)
        set(v) {
            Store.sp.edit().putBoolean("icon_follow", v).apply()
        }

    fun sync(ctx: Context) {
        try {
            val wantLight = follow && !Store.darkTheme
            val want = if (wantLight) 1 else 0
            if (Store.sp.getInt("icon_applied", 0) == want && Store.sp.contains("icon_applied")) return
            val pm = ctx.packageManager
            val on = ComponentName(ctx.packageName, if (wantLight) LIGHT else DARK)
            val off = ComponentName(ctx.packageName, if (wantLight) DARK else LIGHT)
            pm.setComponentEnabledSetting(on, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            pm.setComponentEnabledSetting(off, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            Store.sp.edit().putInt("icon_applied", want).apply()
        } catch (e: Exception) {
            // إذا فشل التبديل تبقى الأيقونة الحالية
        }
    }
}
