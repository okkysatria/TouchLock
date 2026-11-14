package com.example.touchlock

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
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

class SettingsActivity : Activity() {
    private lateinit var overlayStatus: TextView
    private lateinit var notificationStatus: TextView
    private val themeRadios = mutableMapOf<Int, View>()

    private var isDark = false
    private var pageBg = 0
    private var cardBg = 0
    private var border = 0
    private var ink = 0
    private var muted = 0
    private var ok = 0
    private var okBg = 0
    private var link = 0
    private val accent = Color.parseColor("#2563EB")

    private fun initPalette() {
        val themePref = ThemePrefs.get(this)
        val sysDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        isDark = when (themePref) {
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
            okBg = Color.parseColor("#064E3B")
            link = Color.parseColor("#60A5FA")
        } else {
            pageBg = Color.parseColor("#F8FAFC")
            cardBg = Color.WHITE
            border = Color.parseColor("#E2E8F0")
            ink = Color.parseColor("#0F172A")
            muted = Color.parseColor("#64748B")
            ok = Color.parseColor("#059669")
            okBg = Color.parseColor("#ECFDF5")
            link = Color.parseColor("#2563EB")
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
            setPadding(0, dp(6), 0, dp(18))
        }

        val backBtn = ImageView(this).apply {
            setImageResource(R.drawable.ic_arrow_back)
            setColorFilter(ink)
            background = rounded(if (isDark) Color.parseColor("#334155") else Color.parseColor("#E2E8F0"), dp(12))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
            contentDescription = getString(R.string.nav_back)
        }
        header.addView(backBtn, LinearLayout.LayoutParams(dp(42), dp(42)))

        val headerTitle = TextView(this).apply {
            text = getString(R.string.settings_title)
            textSize = 21f
            setTextColor(ink)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), 0, 0, 0)
        }
        header.addView(headerTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        page.addView(header)

        page.addView(sectionLabel(getString(R.string.section_theme)))
        val themeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cardBg, dp(18), border)
            setPadding(dp(16), dp(2), dp(16), dp(2))
        }
        themeRow(themeCard, getString(R.string.theme_system), ThemePrefs.SYSTEM, true)
        themeRow(themeCard, getString(R.string.theme_light), ThemePrefs.LIGHT, true)
        themeRow(themeCard, getString(R.string.theme_dark), ThemePrefs.DARK, false)
        page.addView(themeCard)

        page.addView(sectionLabel(getString(R.string.section_access)))
        val permissionCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cardBg, dp(18), border)
            setPadding(dp(16), dp(2), dp(16), dp(2))
        }
        overlayStatus = permissionRow(permissionCard, getString(R.string.permission_overlay), true) { openOverlaySettings() }
        notificationStatus = permissionRow(permissionCard, getString(R.string.permission_notifications), false) { requestNotificationPermission() }
        page.addView(permissionCard)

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
        refresh()
    }

    private fun sectionLabel(label: String) = TextView(this).apply {
        text = label
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(muted)
        letterSpacing = 0.06f
        setPadding(dp(6), dp(18), 0, dp(8))
    }

    private fun themeRow(parent: LinearLayout, title: String, theme: Int, divider: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(52)
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener {
                if (ThemePrefs.get(this@SettingsActivity) != theme) {
                    ThemePrefs.set(this@SettingsActivity, theme)
                    recreate()
                }
            }
        }
        row.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val radio = View(this)
        themeRadios[theme] = radio
        row.addView(radio, LinearLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = dp(12) })

        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        if (divider) {
            parent.addView(View(this).apply { setBackgroundColor(border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        }
    }

    private fun permissionRow(
        parent: LinearLayout, title: String, divider: Boolean, onClick: () -> Unit
    ): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(52)
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener { onClick() }
        }
        row.addView(TextView(this).apply {
            this.text = title
            textSize = 15f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val state = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        row.addView(state)

        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        if (divider) {
            parent.addView(View(this).apply { setBackgroundColor(border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        }
        return state
    }

    private fun refresh() {
        val canOverlay = Settings.canDrawOverlays(this)
        setPermissionState(overlayStatus, canOverlay, getString(R.string.permission_setup))

        val hasNotifications = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        setPermissionState(notificationStatus, hasNotifications, getString(R.string.permission_allow))

        renderThemeSelection()
    }

    private fun renderThemeSelection() {
        val selected = ThemePrefs.get(this)
        themeRadios.forEach { (theme, view) ->
            val on = theme == selected
            val ring = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), if (on) accent else muted)
            }
            view.background = if (on) {
                val dot = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
                LayerDrawable(arrayOf(ring, dot)).apply { setLayerInset(1, dp(5), dp(5), dp(5), dp(5)) }
            } else ring
            view.contentDescription = if (on) "Selected" else "Not selected"
        }
    }

    @SuppressLint("SetTextI18n")
    private fun setPermissionState(view: TextView, granted: Boolean, action: String) {
        if (granted) {
            view.setText(R.string.permission_ready)
            view.setTextColor(ok)
            view.background = rounded(okBg, dp(12))
        } else {
            view.text = getString(R.string.permission_action, action)
            view.setTextColor(link)
            val pillBg = if (isDark) Color.parseColor("#172554") else Color.parseColor("#EFF6FF")
            view.background = rounded(pillBg, dp(12))
        }
    }

    private fun openOverlaySettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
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
