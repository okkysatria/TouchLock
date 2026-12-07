package com.example.touchlock

import android.content.Context

object UnlockPrefs {
    const val MODE_BUTTON = 0
    const val MODE_HOLD = 1
    const val MODE_TRIPLE = 2

    const val EXTRA_VOLUME_UP = 1
    const val EXTRA_VOLUME_DOWN = 2
    const val EXTRA_SHAKE = 4

    private const val FILE = "touch_lock"
    private const val KEY_MODE = "unlock_mode"
    private const val KEY_EXTRAS = "unlock_extras"
    private const val KEY_X = "control_x"
    private const val KEY_Y = "control_y"
    private const val KEY_NOTIF_ASKED = "notif_asked"

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun mode(context: Context): Int = prefs(context).getInt(KEY_MODE, MODE_BUTTON)
    fun setMode(context: Context, mode: Int) = prefs(context).edit().putInt(KEY_MODE, mode).apply()

    fun extras(context: Context): Int = prefs(context).getInt(KEY_EXTRAS, 0)
    fun setExtras(context: Context, extras: Int) = prefs(context).edit().putInt(KEY_EXTRAS, extras).apply()

    fun savedPosition(context: Context): Pair<Int, Int>? {
        val p = prefs(context)
        if (!p.contains(KEY_X) || !p.contains(KEY_Y)) return null
        return p.getInt(KEY_X, 0) to p.getInt(KEY_Y, 0)
    }

    fun savePosition(context: Context, x: Int, y: Int) =
        prefs(context).edit().putInt(KEY_X, x).putInt(KEY_Y, y).apply()

    fun notificationAsked(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIF_ASKED, false)
    fun setNotificationAsked(context: Context) = prefs(context).edit().putBoolean(KEY_NOTIF_ASKED, true).apply()
}
