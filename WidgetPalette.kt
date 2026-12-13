package com.abood.zakariya

import android.graphics.Color

/** ألوان الويدجت: نفس ثيم التطبيق (أسود وذهبي ليلًا، أبيض وذهبي نهارًا، أو نفس الهاتف). */
object WidgetPalette {
    val dark: Boolean get() = Store.darkTheme

    val bgRes: Int get() = if (dark) R.drawable.widget_bg_night else R.drawable.widget_bg_day
    val fg: Int get() = Color.parseColor(if (dark) "#F3E9CF" else "#1C1710")
    val muted: Int get() = Color.parseColor(if (dark) "#A99B76" else "#7A6B4A")
    val accent: Int get() = Color.parseColor(if (dark) "#D9B24C" else "#A67C1A")
    val gold: Int get() = Color.parseColor(if (dark) "#E2B84A" else "#B88A22")
    val track: Int get() = Color.parseColor(if (dark) "#2B2515" else "#EFE6CB")
}
