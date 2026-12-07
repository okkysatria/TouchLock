package com.example.touchlock

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

internal class Palette(val isDark: Boolean) {
    private fun c(hex: String) = Color.parseColor(hex)
    private fun pick(light: String, dark: String) = if (isDark) c(dark) else c(light)

    val pageBg = pick("#F8FAFC", "#0F172A")
    val cardBg = pick("#FFFFFF", "#1E293B")
    val border = pick("#E2E8F0", "#334155")
    val ink = pick("#0F172A", "#F8FAFC")
    val muted = pick("#64748B", "#94A3B8")
    val ok = pick("#2563EB", "#3B82F6")
    val okBg = pick("#EFF6FF", "#1E3A8A")
    val link = pick("#2563EB", "#60A5FA")
    val linkBg = pick("#EFF6FF", "#1E3A8A")
    val warnBg = pick("#FEF3C7", "#451A03")
    val warnText = pick("#D97706", "#FBBF24")
    val accent = c("#2563EB")
    val danger = pick("#DC2626", "#F87171")
    val chipBg = pick("#F1F5F9", "#1E293B")
    val trackOff = pick("#CBD5E1", "#475569")
    val ripple = if (isDark) Color.argb(36, 255, 255, 255) else Color.argb(24, 15, 23, 42)

    companion object {
        fun from(context: Context): Palette {
            val sysDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            val dark = when (ThemePrefs.get(context)) {
                ThemePrefs.LIGHT -> false
                ThemePrefs.DARK -> true
                else -> sysDark
            }
            return Palette(dark)
        }
    }
}
