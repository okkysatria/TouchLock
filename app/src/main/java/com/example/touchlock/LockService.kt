package com.example.touchlock

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.sqrt

class LockService : Service() {
    private var wm: WindowManager? = null
    private var buttonView: ControlLayout? = null
    private var buttonParams: WindowManager.LayoutParams? = null
    private var buttonBg: GradientDrawable? = null
    private var buttonIcon: ImageView? = null
    private var buttonText: TextView? = null
    private var buttonAdded = false
    private var touchBlocker: View? = null

    private var controlX = 0
    private var controlY = 0
    private var controlPositionInitialized = false
    private val handler = Handler(Looper.getMainLooper())
    private val tapStamps = ArrayDeque<Long>()

    private var lockMode = UnlockPrefs.MODE_BUTTON

    private var sensorManager: SensorManager? = null
    private var shakeWanted = false
    private var screenReceiverRegistered = false
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> unregisterShakeSensor()
                Intent.ACTION_SCREEN_ON -> if (shakeWanted && locked) registerShakeSensor()
            }
        }
    }
    private var shakeCount = 0
    private var shakeStart = 0L
    private var lastSpike = 0L
    private val shakeListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val g = sqrt(
                e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]
            ) / SensorManager.GRAVITY_EARTH
            if (g < SHAKE_G) return
            val now = SystemClock.elapsedRealtime()
            if (now - lastSpike < SHAKE_DEBOUNCE_MS) return
            lastSpike = now
            if (now - shakeStart > SHAKE_WINDOW_MS) { shakeStart = now; shakeCount = 0 }
            shakeCount++
            if (shakeCount >= SHAKE_COUNT) {
                shakeCount = 0
                if (locked) unlockScreen()
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        instance = WeakReference(this)
        running = true
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_LOW)
        )
        val notification = buildNotification(statusMessage())
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = UnlockPrefs.mode(this)
        when (intent?.action) {
            ACTION_START -> showIdleControl()
            ACTION_LOCK -> lockScreen()
            ACTION_UNLOCK -> if (locked && mode == UnlockPrefs.MODE_BUTTON) unlockScreen()
            ACTION_STOP -> if (!locked || mode == UnlockPrefs.MODE_BUTTON) stopLockService()
            else -> { updateNotification(); showIdleControl() }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!locked) stopLockService()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!running) return
        clampControl(dp(CONTROL_WIDTH), dp(CONTROL_HEIGHT))
        val btn = buttonView ?: return
        val params = buttonParams ?: return
        params.x = controlX
        params.y = controlY
        if (buttonAdded) try { wm?.updateViewLayout(btn, params) } catch (_: Exception) {}
    }

    private fun statusMessage(): String = if (!locked) {
        getString(R.string.notif_ready)
    } else when (UnlockPrefs.mode(this)) {
        UnlockPrefs.MODE_HOLD -> getString(R.string.notif_locked_hold)
        UnlockPrefs.MODE_TRIPLE -> getString(R.string.notif_locked_triple)
        else -> getString(R.string.notif_locked_button)
    }

    private fun pending(code: Int, action: String) = PendingIntent.getService(
        this, code,
        Intent(this, LockService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun action(icon: Int, title: String, intent: PendingIntent) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), title, intent).build()

    private fun buildNotification(message: String): Notification {
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(message)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)

        if (!locked) {
            builder.addAction(action(android.R.drawable.ic_lock_lock, getString(R.string.notif_action_lock), pending(1, ACTION_LOCK)))
            builder.addAction(action(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.notif_action_stop), pending(2, ACTION_STOP)))
        } else if (UnlockPrefs.mode(this) == UnlockPrefs.MODE_BUTTON) {
            builder.addAction(action(android.R.drawable.ic_lock_lock, getString(R.string.notif_action_unlock), pending(1, ACTION_UNLOCK)))
        }
        return builder.build()
    }

    private fun updateNotification(message: String = statusMessage()) {
        if (!running) return
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun ensureButtonCreated() {
        if (buttonView != null) return
        initializeControlPosition()
        val w = dp(CONTROL_WIDTH)
        val h = dp(CONTROL_HEIGHT)
        clampControl(w, h)

        buttonBg = GradientDrawable().apply {
            setColor(BLUE)
            cornerRadius = dp(CONTROL_HEIGHT / 2).toFloat()
            setStroke(dp(1), Color.argb(70, 255, 255, 255))
        }

        buttonIcon = ImageView(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setImageResource(R.drawable.ic_touch_lock)
        }

        val startText = getString(R.string.btn_start)
        buttonText = TextView(this).apply {
            text = startText
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.create(null as String?, Typeface.BOLD)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val btn = ControlLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = startText
            isClickable = true
            background = buttonBg
            setPadding(dp(12), 0, dp(14), 0)
            addView(buttonIcon, LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(8) })
            addView(buttonText)
        }

        btn.setOnClickListener {
            if (!locked) {
                lockScreen()
            } else {
                when (UnlockPrefs.mode(this)) {
                    UnlockPrefs.MODE_HOLD -> Toast.makeText(this, R.string.toast_hold_to_unlock, Toast.LENGTH_SHORT).show()
                    UnlockPrefs.MODE_TRIPLE -> registerTap()
                    else -> unlockScreen()
                }
            }
        }

        val params = overlayParams(w, h).apply {
            gravity = Gravity.TOP or Gravity.START
            x = controlX
            y = controlY
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        makeDraggable(btn, w, h,
            onHold = { if (locked && UnlockPrefs.mode(this) == UnlockPrefs.MODE_HOLD) unlockScreen() },
            onDragEnd = { UnlockPrefs.savePosition(this, controlX, controlY) }
        ) { x, y ->
            params.x = x
            params.y = y
            if (buttonAdded) try { wm?.updateViewLayout(btn, params) } catch (_: Exception) {}
        }

        buttonView = btn
        buttonParams = params
    }

    private fun showIdleControl() {
        if (!running || locked) return
        ensureButtonCreated()
        val btn = buttonView ?: return
        val params = buttonParams ?: return

        updateButtonUi(locked = false)

        if (!buttonAdded) {
            try {
                wm?.addView(btn, params)
                buttonAdded = true
            } catch (_: Exception) {
                updateNotification(getString(R.string.notif_overlay_failed))
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBlocker(): View {
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downTime = 0L
        var downX = 0f
        var downY = 0f
        return View(this).apply {
            isClickable = true
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downTime = event.eventTime
                        downX = event.rawX
                        downY = event.rawY
                    }
                    MotionEvent.ACTION_UP -> {
                        v.performClick()
                        val isTap = event.eventTime - downTime <= TAP_MAX_MS &&
                                abs(event.rawX - downX) <= slop * 2 && abs(event.rawY - downY) <= slop * 2
                        if (isTap && lockMode == UnlockPrefs.MODE_TRIPLE) registerTap()
                    }
                }
                true
            }
        }
    }

    private fun blockerParams() = overlayParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun removeBlocker() {
        touchBlocker?.let { try { wm?.removeViewImmediate(it) } catch (_: Exception) {} }
        touchBlocker = null
    }

    private fun lockScreen() {
        if (locked) return
        lockMode = UnlockPrefs.mode(this)
        ensureButtonCreated()
        val btn = buttonView ?: return
        val params = buttonParams ?: return

        if (touchBlocker == null) {
            val blocker = buildBlocker()
            try {
                wm?.addView(blocker, blockerParams())
                touchBlocker = blocker
            } catch (_: Exception) {
                updateNotification(getString(R.string.notif_overlay_failed))
                return
            }
        }

        try {
            if (buttonAdded) {
                wm?.removeViewImmediate(btn)
                buttonAdded = false
            }
            wm?.addView(btn, params)
            buttonAdded = true
        } catch (_: Exception) {
            buttonAdded = false
            removeBlocker()
            updateNotification(getString(R.string.notif_lock_failed))
            showIdleControl()
            return
        }

        locked = true
        tapStamps.clear()
        updateButtonUi(locked = true)
        VolumeKeyService.setKeyFiltering(true)
        if ((UnlockPrefs.extras(this) and UnlockPrefs.EXTRA_SHAKE) != 0) startShake()
        updateNotification()
    }

    private fun unlockScreen(keepVolumeKeyFilter: Boolean = false) {
        removeBlocker()
        locked = false
        tapStamps.clear()
        stopShake()
        if (!keepVolumeKeyFilter) VolumeKeyService.setKeyFiltering(false)

        if (running) {
            updateButtonUi(locked = false)
            updateNotification()
        }
    }

    private fun updateButtonUi(locked: Boolean) {
        val btn = buttonView ?: return
        if (locked) {
            val label = when (UnlockPrefs.mode(this)) {
                UnlockPrefs.MODE_HOLD -> getString(R.string.btn_hold)
                UnlockPrefs.MODE_TRIPLE -> getString(R.string.btn_triple)
                else -> getString(R.string.btn_stop)
            }
            buttonBg?.setColor(RED)
            btn.alpha = 0.78f
            val stopIcon = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(3).toFloat()
                setSize(dp(15), dp(15))
            }
            buttonIcon?.setImageDrawable(stopIcon)
            buttonIcon?.layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(8) }
            buttonText?.text = label
            btn.contentDescription = label
        } else {
            val startText = getString(R.string.btn_start)
            buttonBg?.setColor(BLUE)
            btn.alpha = 1f
            buttonIcon?.setImageResource(R.drawable.ic_touch_lock)
            buttonIcon?.layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(8) }
            buttonText?.text = startText
            btn.contentDescription = startText
        }
    }

    private fun stopLockService() {
        removeOverlay()
        locked = false
        VolumeKeyService.setKeyFiltering(false)
        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun overlayParams(width: Int, height: Int, format: Int = PixelFormat.TRANSLUCENT) =
        WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            format
        )

    private fun removeOverlay() {
        handler.removeCallbacksAndMessages(null)
        stopShake()
        removeBlocker()
        buttonView?.let { try { wm?.removeViewImmediate(it) } catch (_: Exception) {} }
        buttonAdded = false
        buttonView = null
        buttonParams = null
        buttonBg = null
        buttonIcon = null
        buttonText = null
    }

    private fun screenSize(): Pair<Int, Int> {
        val manager = wm
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && manager != null) {
            val b = manager.currentWindowMetrics.bounds
            return b.width() to b.height()
        }
        val m = resources.displayMetrics
        return m.widthPixels to m.heightPixels
    }

    private fun initializeControlPosition() {
        if (controlPositionInitialized) return
        val saved = UnlockPrefs.savedPosition(this)
        if (saved != null) {
            controlX = saved.first
            controlY = saved.second
        } else {
            val (sw, sh) = screenSize()
            controlX = sw - dp(CONTROL_WIDTH) - dp(20)
            controlY = sh - dp(CONTROL_HEIGHT) - dp(140)
        }
        controlPositionInitialized = true
    }

    private fun clampControl(w: Int, h: Int) {
        val (sw, sh) = screenSize()
        controlX = controlX.coerceIn(0, (sw - w).coerceAtLeast(0))
        controlY = controlY.coerceIn(0, (sh - h).coerceAtLeast(0))
    }

    private fun startShake() {
        stopShake()
        shakeWanted = true
        registerShakeSensor()
        if (!screenReceiverRegistered) {
            registerReceiver(screenReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            })
            screenReceiverRegistered = true
        }
    }

    private fun registerShakeSensor() {
        if (sensorManager != null) return
        val sm = getSystemService(SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        shakeCount = 0
        shakeStart = 0L
        lastSpike = 0L
        sm.registerListener(shakeListener, sensor, SensorManager.SENSOR_DELAY_UI)
        sensorManager = sm
    }

    private fun unregisterShakeSensor() {
        sensorManager?.unregisterListener(shakeListener)
        sensorManager = null
    }

    private fun stopShake() {
        shakeWanted = false
        unregisterShakeSensor()
        if (screenReceiverRegistered) {
            try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
            screenReceiverRegistered = false
        }
    }

    private fun registerTap() {
        val now = SystemClock.elapsedRealtime()
        tapStamps.addLast(now)
        while (tapStamps.isNotEmpty() && now - tapStamps.first() > TRIPLE_WINDOW_MS) tapStamps.removeFirst()
        if (tapStamps.size >= 3) {
            tapStamps.clear()
            if (locked) unlockScreen()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggable(
        view: View, w: Int, h: Int,
        onHold: (() -> Unit)? = null,
        onDragEnd: (() -> Unit)? = null,
        move: (Int, Int) -> Unit
    ) {
        var held = false
        val holdRunnable = Runnable {
            held = true
            onHold?.invoke()
        }
        var downRawX = 0f
        var downRawY = 0f
        var downX = 0
        var downY = 0
        var dragged = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    downX = controlX
                    downY = controlY
                    dragged = false
                    held = false
                    if (locked && lockMode == UnlockPrefs.MODE_HOLD) {
                        handler.postDelayed(holdRunnable, HOLD_MS)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > slop || abs(dy) > slop) {
                        dragged = true
                        handler.removeCallbacks(holdRunnable)
                    }
                    if (dragged) {
                        val (sw, sh) = screenSize()
                        controlX = (downX + dx).coerceIn(0, (sw - w).coerceAtLeast(0))
                        controlY = (downY + dy).coerceIn(0, (sh - h).coerceAtLeast(0))
                        move(controlX, controlY)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(holdRunnable)
                    if (dragged) onDragEnd?.invoke()
                    else if (!held) v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(holdRunnable)
                    true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() {
        if (instance?.get() === this) {
            removeOverlay()
            locked = false
            VolumeKeyService.setKeyFiltering(false)
            running = false
            instance = null
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.touchlock.START"
        const val ACTION_LOCK = "com.example.touchlock.LOCK"
        const val ACTION_UNLOCK = "com.example.touchlock.UNLOCK"
        const val ACTION_STOP = "com.example.touchlock.STOP"
        private const val CHANNEL = "touch_lock_status"
        private const val NOTIFICATION_ID = 42
        private const val HOLD_MS = 1200L
        private const val TRIPLE_WINDOW_MS = 1000L
        private const val TAP_MAX_MS = 350L
        private const val SHAKE_G = 2.2f
        private const val SHAKE_COUNT = 3
        private const val SHAKE_WINDOW_MS = 1500L
        private const val SHAKE_DEBOUNCE_MS = 150L
        private const val KEY_FILTER_RELEASE_MS = 2000L

        private const val CONTROL_HEIGHT = 48
        private const val CONTROL_WIDTH = 118

        private val BLUE = Color.parseColor("#2563EB")
        private val RED = Color.parseColor("#DC2626")

        @Volatile private var instance: WeakReference<LockService>? = null
        @Volatile var running = false
        @Volatile var locked = false

        fun unlockFromVolumeKey(): Boolean {
            val service = instance?.get() ?: return false
            if (!running || !locked) return false
            service.unlockScreen(keepVolumeKeyFilter = true)
            service.handler.postDelayed({
                if (!locked) VolumeKeyService.setKeyFiltering(false)
            }, KEY_FILTER_RELEASE_MS)
            return true
        }
    }
}

private class ControlLayout(context: Context) : LinearLayout(context) {
    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
