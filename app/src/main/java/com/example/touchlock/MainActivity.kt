package com.example.touchlock

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var serviceButton: ImageView
    private lateinit var serviceLabel: TextView
    private lateinit var serviceStatus: TextView
    private lateinit var statusDot: View
    private val unlockRadios = mutableMapOf<Int, View>()
    private val extraChecks = mutableMapOf<Int, TextView>()
    private lateinit var extraNoteCard: LinearLayout
    private lateinit var extraNoteText: TextView

    private var currentThemePref = -1
    private var isDark = false
    private var pageBg = 0
    private var cardBg = 0
    private var border = 0
    private var ink = 0
    private var muted = 0
    private var ok = 0
    private var link = 0
    private var warnBg = 0
    private var warnText = 0
    private val accent = Color.parseColor("#2563EB")
    private val red = Color.parseColor("#DC2626")

    private fun initPalette() {
        currentThemePref = ThemePrefs.get(this)
        val sysDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        isDark = when (currentThemePref) {
            ThemePrefs.LIGHT -> false
            ThemePrefs.DARK -> true
            else -> sysDark
        }

        if (isDark) {
            pageBg = Color.parseColor("#0F172A")
            cardBg = Color.parseColor("#1E293B")
            border = Color.parseColor("#334155")
            ink = Color.parseColor("#F8FAFC")
            muted = Color.parseColor("#94A3B8")
            ok = Color.parseColor("#10B981")
            link = Color.parseColor("#60A5FA")
            warnBg = Color.parseColor("#451A03")
            warnText = Color.parseColor("#FBBF24")
        } else {
            pageBg = Color.parseColor("#F8FAFC")
            cardBg = Color.WHITE
            border = Color.parseColor("#E2E8F0")
            ink = Color.parseColor("#0F172A")
            muted = Color.parseColor("#64748B")
            ok = Color.parseColor("#059669")
            link = Color.parseColor("#2563EB")
            warnBg = Color.parseColor("#FFFBEB")
            warnText = Color.parseColor("#B45309")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initPalette()

        val rootScroll = ScrollView(this).apply {
            setBackgroundColor(pageBg)
            isFillViewport = true
            clipToPadding = false
        }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(36))
            setBackgroundColor(pageBg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(16))
        }

        val headerTitle = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 23f
            setTextColor(ink)
            setTypeface(null, Typeface.BOLD)
        }
        header.addView(headerTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val settingsBtn = ImageView(this).apply {
            setImageResource(R.drawable.ic_settings)
            setColorFilter(ink)
            background = rounded(if (isDark) Color.parseColor("#334155") else Color.parseColor("#E2E8F0"), dp(12))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
            contentDescription = getString(R.string.settings_title)
        }
        header.addView(settingsBtn, LinearLayout.LayoutParams(dp(42), dp(42)))
        page.addView(header)

        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = rounded(cardBg, dp(20), border)
            setPadding(dp(20), dp(20), dp(20), dp(22))
        }

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusDot = View(this).apply {
            background = rounded(ok, dp(4))
        }
        statusRow.addView(statusDot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(8) })
        serviceStatus = TextView(this).apply {
            textSize = 14f
            setTextColor(ok)
            setTypeface(null, Typeface.BOLD)
        }
        statusRow.addView(serviceStatus)
        heroCard.addView(statusRow)

        serviceButton = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener { toggleService() }
        }
        heroCard.addView(serviceButton, LinearLayout.LayoutParams(dp(112), dp(112)).apply {
            topMargin = dp(18)
            bottomMargin = dp(14)
        })

        serviceLabel = TextView(this).apply {
            textSize = 20f
            setTextColor(ink)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        heroCard.addView(serviceLabel)

        page.addView(heroCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        page.addView(sectionLabel("UNLOCK METHOD"))
        val unlockCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cardBg, dp(18), border)
            setPadding(dp(16), dp(2), dp(16), dp(2))
        }
        unlockRow(unlockCard, "Tap Stop Button", UnlockPrefs.MODE_BUTTON, true)
        unlockRow(unlockCard, "Hold Stop Button", UnlockPrefs.MODE_HOLD, true)
        unlockRow(unlockCard, "Triple Tap Screen", UnlockPrefs.MODE_TRIPLE, false)
        page.addView(unlockCard)

        page.addView(sectionLabel("ADDITIONAL UNLOCKS"))
        val extraCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cardBg, dp(18), border)
            setPadding(dp(16), dp(2), dp(16), dp(2))
        }
        extraRow(extraCard, "Volume Up Key", UnlockPrefs.EXTRA_VOLUME_UP, true)
        extraRow(extraCard, "Volume Down Key", UnlockPrefs.EXTRA_VOLUME_DOWN, true)
        extraRow(extraCard, "Shake Device", UnlockPrefs.EXTRA_SHAKE, false)
        page.addView(extraCard)

        extraNoteCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(warnBg, dp(12))
            setPadding(dp(14), dp(10), dp(14), dp(10))
            visibility = View.GONE
            setOnClickListener { showAccessibilityDisclosure() }
        }
        val warnIcon = TextView(this).apply {
            text = "⚠️"
            textSize = 14f
            setPadding(0, 0, dp(10), 0)
        }
        extraNoteCard.addView(warnIcon)
        extraNoteText = TextView(this).apply {
            textSize = 13f
            setTextColor(warnText)
            setLineSpacing(dp(1).toFloat(), 1.15f)
        }
        extraNoteCard.addView(extraNoteText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val arrowIcon = TextView(this).apply {
            text = "›"
            textSize = 18f
            setTextColor(warnText)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(6), 0, 0, 0)
        }
        extraNoteCard.addView(arrowIcon)
        page.addView(extraNoteCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        rootScroll.addView(page, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(rootScroll)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            rootScroll.setOnApplyWindowInsetsListener { _, insets ->
                val sysBars = insets.getInsets(WindowInsets.Type.systemBars())
                page.setPadding(dp(20), sysBars.top + dp(12), dp(20), sysBars.bottom + dp(24))
                insets
            }
        }

        configureSystemBars()
    }

    override fun onResume() {
        super.onResume()
        if (currentThemePref != -1 && currentThemePref != ThemePrefs.get(this)) {
            recreate()
            return
        }
        refresh()
    }

    private fun sectionLabel(label: String) = TextView(this).apply {
        text = label
        textSize = 12f
        setTypeface(null, Typeface.BOLD)
        setTextColor(muted)
        letterSpacing = 0.06f
        setPadding(dp(6), dp(16), 0, dp(8))
    }

    private fun unlockRow(parent: LinearLayout, title: String, mode: Int, divider: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(52)
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener {
                UnlockPrefs.setMode(this@MainActivity, mode)
                renderUnlockMode()
            }
        }
        row.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val radio = View(this)
        unlockRadios[mode] = radio
        row.addView(radio, LinearLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = dp(12) })

        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        if (divider) {
            parent.addView(View(this).apply { setBackgroundColor(border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        }
    }

    @SuppressLint("SetTextI18n")
    private fun renderUnlockMode() {
        val selected = UnlockPrefs.mode(this)
        unlockRadios.forEach { (mode, view) ->
            val on = mode == selected
            val ring = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), if (on) accent else muted)
            }
            view.background = if (on) {
                val dot = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
                LayerDrawable(arrayOf(ring, dot)).apply { setLayerInset(1, dp(5), dp(5), dp(5), dp(5)) }
            } else ring
            view.contentDescription = getString(if (on) R.string.state_selected else R.string.state_not_selected)
        }

        val extras = UnlockPrefs.extras(this)
        extraChecks.forEach { (flag, box) ->
            val on = (extras and flag) != 0
            box.text = if (on) getString(R.string.check_on) else ""
            box.background = GradientDrawable().apply {
                cornerRadius = dp(6).toFloat()
                if (on) setColor(accent) else { setColor(Color.TRANSPARENT); setStroke(dp(2), muted) }
            }
            box.contentDescription = getString(if (on) R.string.state_active else R.string.state_inactive)
        }

        val needsAccess = VolumeKeyService.wantsVolumeKeys(this) && !VolumeKeyService.connected
        if (needsAccess) {
            extraNoteText.setText(R.string.extra_note_accessibility)
            extraNoteCard.visibility = View.VISIBLE
        } else {
            extraNoteCard.visibility = View.GONE
        }
    }

    private fun extraRow(parent: LinearLayout, title: String, flag: Int, divider: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(52)
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener { toggleExtra(flag) }
        }
        row.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val check = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 13f
            typeface = Typeface.create(null as String?, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        extraChecks[flag] = check
        row.addView(check, LinearLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = dp(12) })

        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        if (divider) {
            parent.addView(View(this).apply { setBackgroundColor(border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        }
    }

    private fun hasAccelerometer(): Boolean {
        val sm = getSystemService(SENSOR_SERVICE) as? SensorManager
        return sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
    }

    private fun toggleExtra(flag: Int) {
        if (flag == UnlockPrefs.EXTRA_SHAKE && !hasAccelerometer()) {
            Toast.makeText(this, R.string.toast_shake_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        val current = UnlockPrefs.extras(this)
        val turningOn = (current and flag) == 0
        UnlockPrefs.setExtras(this, current xor flag)
        val isVolume = flag == UnlockPrefs.EXTRA_VOLUME_UP || flag == UnlockPrefs.EXTRA_VOLUME_DOWN
        if (turningOn && isVolume && !VolumeKeyService.connected) {
            showAccessibilityDisclosure()
        }
        renderUnlockMode()
    }

    private fun showAccessibilityDisclosure() {
        val theme = if (isDark) android.R.style.Theme_DeviceDefault_Dialog_Alert
        else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        AlertDialog.Builder(this, theme)
            .setTitle(getString(R.string.accessibility_disclosure_title))
            .setMessage(getString(R.string.accessibility_disclosure_message))
            .setNegativeButton(getString(R.string.disclosure_cancel), null)
            .setPositiveButton(getString(R.string.disclosure_agree)) { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
    }

    private fun refresh() {
        if (!::serviceButton.isInitialized) return
        renderServiceState(LockService.running)
        renderUnlockMode()
    }

    private fun renderServiceState(active: Boolean) {
        if (active) {
            serviceStatus.setText(R.string.service_active)
            serviceStatus.setTextColor(ok)
            statusDot.background = rounded(ok, dp(4))

            serviceLabel.setText(R.string.service_stop)
            serviceButton.contentDescription = getString(R.string.service_stop)
            serviceButton.background = rounded(red, dp(56))
            serviceButton.setPadding(dp(42), dp(42), dp(42), dp(42))
            serviceButton.setImageDrawable(GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(6).toFloat()
                setSize(dp(28), dp(28))
            })
        } else {
            serviceStatus.setText(R.string.service_ready)
            serviceStatus.setTextColor(link)
            statusDot.background = rounded(link, dp(4))

            serviceLabel.setText(R.string.service_start)
            serviceButton.contentDescription = getString(R.string.service_start)
            serviceButton.background = rounded(accent, dp(56))
            serviceButton.setPadding(dp(30), dp(30), dp(30), dp(30))
            serviceButton.setImageResource(R.drawable.ic_touch_lock)
        }
    }

    private fun toggleService() {
        if (LockService.running) {
            val stopping = stopService(Intent(this, LockService::class.java))
            if (stopping) renderServiceState(false) else refresh()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        try {
            startForegroundService(Intent(this, LockService::class.java).setAction(LockService.ACTION_START))
            refresh()
            moveTaskToBack(true)
        } catch (_: Exception) {
            serviceStatus.setText(R.string.service_start_error)
            serviceStatus.setTextColor(red)
        }
    }

    @Suppress("DEPRECATION")
    private fun configureSystemBars() {
        val light = !isDark
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
            if (Build.VERSION.SDK_INT < 35) {
                window.statusBarColor = pageBg
                window.navigationBarColor = pageBg
            }
        } else {
            window.statusBarColor = pageBg
            window.navigationBarColor = pageBg
            val flags = if (light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun rounded(color: Int, radius: Int, strokeColor: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        if (strokeColor != null) setStroke(dp(1), strokeColor)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
