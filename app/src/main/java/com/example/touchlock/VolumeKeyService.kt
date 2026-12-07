package com.example.touchlock

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

class VolumeKeyService : AccessibilityService() {
    private var consumedKey = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = WeakReference(this)
        connected = true
        consumedKey = 0
        setKeyFiltering(LockService.locked)
    }

    fun setKeyFiltering(enabled: Boolean) {
        val info = serviceInfo ?: return
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        if (((info.flags and flag) != 0) == enabled) return
        info.flags = if (enabled) info.flags or flag else info.flags and flag.inv()
        serviceInfo = info
    }

    override fun onUnbind(intent: Intent?): Boolean {
        connected = false
        consumedKey = 0
        if (instance?.get() === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance?.get() === this) instance = null
        connected = false
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val key = event.keyCode

        if (consumedKey != 0 && key == consumedKey) {
            if (event.action == KeyEvent.ACTION_UP) {
                consumedKey = 0
                setKeyFiltering(LockService.locked)
                return true
            }
            if (event.repeatCount > 0) return true
            consumedKey = 0
        }

        if (!LockService.locked) return false

        if (key == KeyEvent.KEYCODE_BACK) return true
        if (key != KeyEvent.KEYCODE_VOLUME_UP && key != KeyEvent.KEYCODE_VOLUME_DOWN) return false

        val extras = UnlockPrefs.extras(this)
        val enabled = (key == KeyEvent.KEYCODE_VOLUME_UP && (extras and UnlockPrefs.EXTRA_VOLUME_UP) != 0) ||
                (key == KeyEvent.KEYCODE_VOLUME_DOWN && (extras and UnlockPrefs.EXTRA_VOLUME_DOWN) != 0)
        if (!enabled) return false

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (!LockService.unlockFromVolumeKey()) return false
            consumedKey = key
            return true
        }
        return false
    }

    companion object {
        @Volatile var connected = false
        @Volatile private var instance: WeakReference<VolumeKeyService>? = null

        fun setKeyFiltering(enabled: Boolean) {
            instance?.get()?.setKeyFiltering(enabled)
        }

        fun wantsVolumeKeys(context: Context): Boolean {
            val extras = UnlockPrefs.extras(context)
            return (extras and (UnlockPrefs.EXTRA_VOLUME_UP or UnlockPrefs.EXTRA_VOLUME_DOWN)) != 0
        }
    }
}
