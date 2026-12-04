package com.abood.zakariya

import android.graphics.Color

/** ألوان الويدجت تتبع ثيم التطبيق (وليس ثيم النظام). */
object WidgetPalette {
    val dark: Boolean get() = Store.darkTheme

    val bgRes: Int get() = if (dark) R.drawable.widget_bg_night else R.drawable.widget_bg_day
    val fg: Int get() = Color.parseColor(if (dark) "#EAF3FB" else "#1D2B23")
    val muted: Int get() = Color.parseColor(if (dark) "#93B3CF" else "#566A5F")
    val accent: Int get() = Color.parseColor(if (dark) "#8FC9F2" else "#2C6E4F")
    val gold: Int get() = Color.parseColor(if (dark) "#E2B96B" else "#B98A2E")
    val track: Int get() = Color.parseColor(if (dark) "#1A4068" else "#D5E2D6")
}
