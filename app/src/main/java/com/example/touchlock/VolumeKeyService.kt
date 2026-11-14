package com.example.touchlock

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

class VolumeKeyService : AccessibilityService() {
    private var consumedKey = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = WeakReference(this)
        connected = true
        setKeyFiltering(LockService.locked)
    }

    fun setKeyFiltering(enabled: Boolean) {
        val info = serviceInfo ?: return
        val filterFlag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        info.flags = if (enabled) info.flags or filterFlag else info.flags and filterFlag.inv()
        serviceInfo = info
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        connected = false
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
        if (!LockService.locked) return false
        val key = event.keyCode

        if (key == KeyEvent.KEYCODE_BACK) {
            return true
        }

        if (key != KeyEvent.KEYCODE_VOLUME_UP && key != KeyEvent.KEYCODE_VOLUME_DOWN) return false

        val extras = UnlockPrefs.extras(this)
        val enabled = (key == KeyEvent.KEYCODE_VOLUME_UP && (extras and UnlockPrefs.EXTRA_VOLUME_UP) != 0) ||
                (key == KeyEvent.KEYCODE_VOLUME_DOWN && (extras and UnlockPrefs.EXTRA_VOLUME_DOWN) != 0)
        if (!enabled) return false

        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                consumedKey = 0
                if (!LockService.unlockFromVolumeKey()) return false
                consumedKey = key
                return true
            }
            return consumedKey == key
        }
        if (event.action == KeyEvent.ACTION_UP && consumedKey == key) {
            consumedKey = 0
            setKeyFiltering(false)
            return true
        }
        return false
    }

    companion object {
        @Volatile var connected = false
        @Volatile private var instance: WeakReference<VolumeKeyService>? = null
        fun setKeyFiltering(enabled: Boolean) { instance?.get()?.setKeyFiltering(enabled) }

        fun wantsVolumeKeys(context: android.content.Context): Boolean {
            val extras = UnlockPrefs.extras(context)
            return (extras and (UnlockPrefs.EXTRA_VOLUME_UP or UnlockPrefs.EXTRA_VOLUME_DOWN)) != 0
        }
    }
}
