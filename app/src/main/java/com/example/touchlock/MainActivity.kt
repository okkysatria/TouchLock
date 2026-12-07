package com.example.touchlock

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var ui: UiKit

    private lateinit var haloOuter: View
    private lateinit var haloInner: View
    private lateinit var actionButton: TextView
    private lateinit var serviceStatus: TextView
    private lateinit var statusPill: LinearLayout
    private lateinit var statusDot: View
    private lateinit var extraNoteCard: LinearLayout
    private lateinit var extraNoteText: TextView

    private val unlockRadios = mutableMapOf<Int, View>()
    private val unlockRows = mutableMapOf<Int, View>()
    private val extraToggles = mutableMapOf<Int, ToggleView>()

    private var currentThemePref = -1
    private var currentLangPref = ""
    private var pulse: ObjectAnimator? = null
    private var renderedOnce = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LangPrefs.applyLocale(newBase))
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangPrefs.updateResources(this)
        currentThemePref = ThemePrefs.get(this)
        currentLangPref = LangPrefs.get(this)
        p = Palette.from(this)
        ui = UiKit(this, p)

        val rootScroll = ScrollView(this).apply {
            setBackgroundColor(p.pageBg)
            isFillViewport = true
            clipToPadding = false
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(36))
            setBackgroundColor(p.pageBg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), 0, dp(18))
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 25f
            setTextColor(p.ink)
            typeface = fontBold()
        })
        titles.addView(TextView(this).apply {
            text = getString(R.string.app_tagline)
            textSize = 13.5f
            setTextColor(p.muted)
        })
        header.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(
            ui.iconButton(R.drawable.ic_settings, getString(R.string.settings_title)) {
                startActivity(Intent(this, SettingsActivity::class.java))
            },
            LinearLayout.LayoutParams(dp(46), dp(46))
        )
        page.addView(header)

        val hero = ui.card(padDp = 22, radiusDp = 32).apply { gravity = Gravity.CENTER_HORIZONTAL }

        statusPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 0)
        }
        statusDot = View(this)
        statusPill.addView(statusDot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(8) })
        serviceStatus = TextView(this).apply {
            textSize = 13f
            typeface = fontMedium()
        }
        statusPill.addView(serviceStatus)
        hero.addView(statusPill)

        val stage = FrameLayout(this)
        haloOuter = View(this)
        haloInner = View(this)
        val badge = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = circleDrawable(p.accent)
            setPadding(dp(28), dp(28), dp(28), dp(28))
            setImageResource(R.drawable.ic_touch_lock)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            elevation = dp(4).toFloat()
        }
        stage.addView(haloOuter, FrameLayout.LayoutParams(dp(172), dp(172), Gravity.CENTER))
        stage.addView(haloInner, FrameLayout.LayoutParams(dp(134), dp(134), Gravity.CENTER))
        stage.addView(badge, FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER))
        hero.addView(stage, LinearLayout.LayoutParams(dp(172), dp(172)).apply {
            topMargin = dp(10)
            bottomMargin = dp(4)
        })

        actionButton = ui.pillButton().apply {
            setOnClickListener { toggleService() }
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                }
                false
            }
        }
        hero.addView(actionButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(56)
        ).apply { topMargin = dp(16) })
        page.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        page.addView(ui.sectionLabel(getString(R.string.section_unlock_method)))
        val unlockCard = ui.card(padDp = 8)
        unlockRow(unlockCard, R.string.unlock_tap_title, UnlockPrefs.MODE_BUTTON)
        unlockRow(unlockCard, R.string.unlock_hold_title, UnlockPrefs.MODE_HOLD)
        unlockRow(unlockCard, R.string.unlock_triple_title, UnlockPrefs.MODE_TRIPLE)
        page.addView(unlockCard)

        page.addView(ui.sectionLabel(getString(R.string.section_additional_unlocks)))
        val extraCard = ui.card(padDp = 8)
        extraRow(extraCard, R.string.extra_volume_up_title, UnlockPrefs.EXTRA_VOLUME_UP)
        extraRow(extraCard, R.string.extra_volume_down_title, UnlockPrefs.EXTRA_VOLUME_DOWN)
        extraRow(extraCard, R.string.extra_shake_title, UnlockPrefs.EXTRA_SHAKE)
        page.addView(extraCard)

        extraNoteCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedDrawable(p.warnBg, dp(22))
            setPadding(dp(16), dp(12), dp(16), dp(12))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            setOnClickListener { showAccessibilityDisclosure() }
        }
        extraNoteCard.addView(TextView(this).apply {
            text = "⚠️"
            textSize = 14f
            setPadding(0, 0, dp(10), 0)
        })
        extraNoteText = TextView(this).apply {
            textSize = 13f
            setTextColor(p.warnText)
            setLineSpacing(dp(1).toFloat(), 1.15f)
        }
        extraNoteCard.addView(extraNoteText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        extraNoteCard.addView(TextView(this).apply {
            text = "›"
            textSize = 18f
            setTextColor(p.warnText)
            typeface = fontBold()
            setPadding(dp(6), 0, 0, 0)
        })
        page.addView(extraNoteCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        rootScroll.addView(page, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(rootScroll)
        applyInsets(rootScroll, page)
        applySystemBars(p)
    }

    override fun onResume() {
        super.onResume()
        if (currentThemePref != ThemePrefs.get(this) || currentLangPref != LangPrefs.get(this)) {
            currentThemePref = ThemePrefs.get(this)
            currentLangPref = LangPrefs.get(this)
            LangPrefs.updateResources(this)
            recreate()
            return
        }
        refresh()
    }

    override fun onPause() {
        pulse?.cancel()
        super.onPause()
    }

    private fun unlockRow(parent: LinearLayout, title: Int, mode: Int) {
        val radio = ui.radio()
        unlockRadios[mode] = radio
        unlockRows[mode] = ui.row(parent, getString(title), null, radio, dp(22), dp(22), false, 20) {
            UnlockPrefs.setMode(this, mode)
            renderUnlockMode()
        }
    }

    private fun extraRow(parent: LinearLayout, title: Int, flag: Int) {
        val toggle = ToggleView(this, p.accent, p.trackOff)
        extraToggles[flag] = toggle
        ui.row(parent, getString(title), null, toggle, dp(48), dp(28), false, 20) { toggleExtra(flag) }
    }

    private fun renderUnlockMode() {
        val selected = UnlockPrefs.mode(this)
        unlockRadios.forEach { (mode, view) -> ui.renderRadio(view, mode == selected) }
        unlockRows.forEach { (mode, row) -> ui.setRowSelected(row, mode == selected) }

        val extras = UnlockPrefs.extras(this)
        extraToggles.forEach { (flag, toggle) ->
            val on = (extras and flag) != 0
            toggle.setChecked(on, animate = renderedOnce)
            toggle.contentDescription = getString(if (on) R.string.state_active else R.string.state_inactive)
        }
        renderedOnce = true

        val needsAccess = VolumeKeyService.wantsVolumeKeys(this) && !VolumeKeyService.connected
        if (needsAccess) {
            extraNoteText.setText(R.string.extra_note_accessibility)
            extraNoteCard.visibility = View.VISIBLE
        } else {
            extraNoteCard.visibility = View.GONE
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
        if (turningOn && isVolume && !VolumeKeyService.connected) showAccessibilityDisclosure()
        renderUnlockMode()
    }

    private fun showAccessibilityDisclosure() {
        val theme = if (p.isDark) android.R.style.Theme_DeviceDefault_Dialog_Alert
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
        if (!::actionButton.isInitialized) return
        renderServiceState(LockService.running)
        renderUnlockMode()
    }

    private fun renderServiceState(active: Boolean) {
        haloOuter.background = circleDrawable(p.accent.withAlpha(if (p.isDark) 28 else 22))
        haloInner.background = circleDrawable(p.accent.withAlpha(if (p.isDark) 54 else 42))

        if (active) {
            serviceStatus.setText(R.string.service_active)
            serviceStatus.setTextColor(p.ok)
            statusPill.background = null
            statusDot.background = circleDrawable(p.ok)
            actionButton.setText(R.string.service_stop)
            ui.stylePillButton(actionButton, p.danger)
        } else {
            serviceStatus.setText(R.string.service_ready)
            serviceStatus.setTextColor(p.link)
            statusPill.background = null
            statusDot.background = circleDrawable(p.link)
            actionButton.setText(R.string.service_start)
            ui.stylePillButton(actionButton, p.accent)
        }
        setPulse(active)
    }

    private fun setPulse(on: Boolean) {
        pulse?.cancel()
        pulse = null
        haloOuter.scaleX = 1f
        haloOuter.scaleY = 1f
        if (!on || !ValueAnimator.areAnimatorsEnabled()) return
        pulse = ObjectAnimator.ofPropertyValuesHolder(
            haloOuter,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.86f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.86f)
        ).apply {
            duration = 1500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun toggleService() {
        if (LockService.running) {
            stopService(Intent(this, LockService::class.java))
            renderServiceState(false)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_need_overlay, Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        try {
            startForegroundService(Intent(this, LockService::class.java).setAction(LockService.ACTION_START))
            renderServiceState(true)
            moveTaskToBack(true)
        } catch (_: Exception) {
            serviceStatus.setText(R.string.service_start_error)
            serviceStatus.setTextColor(p.danger)
        }
    }
}
