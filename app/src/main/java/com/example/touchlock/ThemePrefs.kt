package com.example.touchlock

import android.content.Context

object ThemePrefs {
    const val SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2
    private const val FILE = "touch_lock"
    private const val KEY = "theme_mode"

    fun get(context: Context): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY, SYSTEM)

    fun set(context: Context, theme: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(KEY, theme).apply()
    }
}
