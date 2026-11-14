package com.example.touchlock

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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

class LockService : Service() {
    private var window: WindowManager? = null
    private var buttonView: ControlLayout? = null
    private var buttonParams: WindowManager.LayoutParams? = null
    private var buttonBg: GradientDrawable? = null
    private var buttonIcon: ImageView? = null
    private var buttonText: TextView? = null
    private var touchBlocker: View? = null

    private var controlX = 0
    private var controlY = 0
    private var controlPositionInitialized = false
    private val handler = Handler(Looper.getMainLooper())
    private val tapStamps = ArrayDeque<Long>()

    private var sensorManager: SensorManager? = null
    private var shakeCount = 0
    private var shakeStart = 0L
    private var lastSpike = 0L
    private val shakeListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val g = kotlin.math.sqrt(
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
        window = getSystemService(WINDOW_SERVICE) as WindowManager
        showNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> showIdleControl()
            ACTION_LOCK -> lockScreen()
            ACTION_UNLOCK -> if (locked) unlockScreen()
            ACTION_STOP -> stopLockService()
            else -> { showNotification(); showIdleControl() }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopLockService()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!running) return
        val w = dp(CONTROL_WIDTH)
        val h = dp(CONTROL_HEIGHT)
        clampControl(w, h)
        buttonParams?.x = controlX
        buttonParams?.y = controlY
        buttonView?.let { btn ->
            buttonParams?.let { params ->
                try { window?.updateViewLayout(btn, params) } catch (_: Exception) {}
            }
        }
    }

    private fun showNotification(message: String = "Touch Lock ready") {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Touch Lock", NotificationManager.IMPORTANCE_LOW))
        val lock = PendingIntent.getService(
            this, 1,
            Intent(this, LockService::class.java).setAction(if (locked) ACTION_UNLOCK else ACTION_LOCK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 2,
            Intent(this, LockService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Touch Lock")
            .setContentText(message)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_lock_lock),
                    (if (locked) "Unlock" else "Lock touch"),
                    lock
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "Stop",
                    stop
                ).build()
            )
            .build()
        startForeground(NOTIFICATION_ID, notification)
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
                    UnlockPrefs.MODE_HOLD -> {
                        Toast.makeText(this, R.string.toast_hold_to_unlock, Toast.LENGTH_SHORT).show()
                    }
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

        makeDraggable(btn, w, h, onHold = {
            if (locked && UnlockPrefs.mode(this) == UnlockPrefs.MODE_HOLD) {
                unlockScreen()
            }
        }) { x, y ->
            params.x = x
            params.y = y
            try { window?.updateViewLayout(btn, params) } catch (_: Exception) {}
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

        if (!btn.isAttachedToWindow) {
            try {
                window?.addView(btn, params)
            } catch (_: Exception) {
                showNotification("Overlay button failed to display. Check permissions.")
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun lockScreen() {
        if (locked) return
        ensureButtonCreated()

        val btn = buttonView ?: return
        val params = buttonParams ?: return

        if (touchBlocker == null) {
            val blocker = View(this).apply {
                setBackgroundColor(Color.TRANSPARENT)
                isClickable = true
                isFocusable = true
            }
            val blockerParams = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            @SuppressLint("ClickableViewAccessibility")
            val touchListener = View.OnTouchListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    v.performClick()
                    if (UnlockPrefs.mode(this@LockService) == UnlockPrefs.MODE_TRIPLE) {
                        registerTap()
                    }
                }
                true
            }
            blocker.setOnTouchListener(touchListener)

            try {
                window?.addView(blocker, blockerParams)
                touchBlocker = blocker
            } catch (_: Exception) {
                showNotification("Failed to lock touches. Check overlay permission.")
                return
            }
        }

        try {
            if (btn.isAttachedToWindow) {
                window?.removeView(btn)
            }
            window?.addView(btn, params)
        } catch (_: Exception) {}

        updateButtonUi(locked = true)

        locked = true
        tapStamps.clear()
        VolumeKeyService.setKeyFiltering(true)
        val extras = UnlockPrefs.extras(this)
        if ((extras and UnlockPrefs.EXTRA_SHAKE) != 0) startShake()
        showNotification("Touch locked. Tap overlay or notification to unlock.")
    }

    private fun unlockScreen(keepVolumeKeyFilter: Boolean = false) {
        touchBlocker?.let {
            try { window?.removeView(it) } catch (_: Exception) {}
        }
        touchBlocker = null

        locked = false
        tapStamps.clear()
        stopShake()
        if (!keepVolumeKeyFilter) VolumeKeyService.setKeyFiltering(false)

        if (running) {
            updateButtonUi(locked = false)
            showNotification()
        }
    }

    private fun updateButtonUi(locked: Boolean) {
        val btn = buttonView ?: return
        if (locked) {
            val mode = UnlockPrefs.mode(this)
            val label = when (mode) {
                UnlockPrefs.MODE_HOLD -> getString(R.string.btn_hold)
                UnlockPrefs.MODE_TRIPLE -> getString(R.string.btn_triple)
                else -> getString(R.string.btn_stop)
            }
            buttonBg?.setColor(RED)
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

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    )

    private fun removeOverlay() {
        handler.removeCallbacksAndMessages(null)
        stopShake()
        touchBlocker?.let { try { window?.removeView(it) } catch (_: Exception) {} }
        touchBlocker = null
        buttonView?.let { try { window?.removeView(it) } catch (_: Exception) {} }
        buttonView = null
        buttonParams = null
        buttonBg = null
        buttonIcon = null
        buttonText = null
    }

    private fun initializeControlPosition() {
        if (!controlPositionInitialized) {
            val m = resources.displayMetrics
            controlX = (m.widthPixels - dp(CONTROL_WIDTH) - dp(20)).coerceAtLeast(0)
            controlY = (m.heightPixels - dp(CONTROL_HEIGHT) - dp(140)).coerceAtLeast(0)
            controlPositionInitialized = true
        }
    }

    private fun clampControl(w: Int, h: Int) {
        val m = resources.displayMetrics
        controlX = controlX.coerceIn(0, (m.widthPixels - w).coerceAtLeast(0))
        controlY = controlY.coerceIn(0, (m.heightPixels - h).coerceAtLeast(0))
    }

    private fun startShake() {
        val sm = getSystemService(SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        shakeCount = 0
        shakeStart = 0L
        lastSpike = 0L
        sm.registerListener(shakeListener, sensor, SensorManager.SENSOR_DELAY_GAME)
        sensorManager = sm
    }

    private fun stopShake() {
        sensorManager?.unregisterListener(shakeListener)
        sensorManager = null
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
    private fun makeDraggable(view: View, w: Int, h: Int, onHold: (() -> Unit)? = null, move: (Int, Int) -> Unit) {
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
                    if (locked && UnlockPrefs.mode(this) == UnlockPrefs.MODE_HOLD) {
                        handler.postDelayed(holdRunnable, HOLD_MS)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop) {
                        dragged = true
                        handler.removeCallbacks(holdRunnable)
                    }
                    if (dragged) {
                        val maxX = (resources.displayMetrics.widthPixels - w).coerceAtLeast(0)
                        val maxY = (resources.displayMetrics.heightPixels - h).coerceAtLeast(0)
                        controlX = (downX + dx).coerceIn(0, maxX)
                        controlY = (downY + dy).coerceIn(0, maxY)
                        move(controlX, controlY)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(holdRunnable)
                    if (!dragged && !held) {
                        v.performClick()
                    }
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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
        private const val SHAKE_G = 2.5f
        private const val SHAKE_COUNT = 3
        private const val SHAKE_WINDOW_MS = 1500L
        private const val SHAKE_DEBOUNCE_MS = 150L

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

object UnlockPrefs {
    const val MODE_BUTTON = 0
    const val MODE_HOLD = 1
    const val MODE_TRIPLE = 2
    private const val FILE = "touch_lock"
    private const val KEY = "unlock_mode"

    fun mode(context: Context): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY, MODE_BUTTON)

    const val EXTRA_VOLUME_UP = 1
    const val EXTRA_VOLUME_DOWN = 2
    const val EXTRA_SHAKE = 4
    private const val KEY_EXTRAS = "unlock_extras"

    fun extras(context: Context): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_EXTRAS, 0)

    fun setExtras(context: Context, extras: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(KEY_EXTRAS, extras).apply()
    }

    fun setMode(context: Context, mode: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(KEY, mode).apply()
    }
}
