package com.example.touchlock

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SettingsActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var ui: UiKit
    private lateinit var overlayStatus: TextView
    private lateinit var notificationStatus: TextView
    private val themeSegments = mutableMapOf<Int, TextView>()
    private val langSegments = mutableMapOf<String, TextView>()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LangPrefs.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangPrefs.updateResources(this)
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
            setPadding(0, dp(6), 0, dp(8))
        }
        header.addView(
            ui.iconButton(R.drawable.ic_arrow_back, getString(R.string.nav_back)) { finish() },
            LinearLayout.LayoutParams(dp(46), dp(46))
        )
        header.addView(TextView(this).apply {
            text = getString(R.string.settings_title)
            textSize = 22f
            setTextColor(p.ink)
            typeface = fontBold()
            setPadding(dp(16), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        page.addView(header)

        // ----- Tema -----
        page.addView(ui.sectionLabel(getString(R.string.section_theme)))
        val themeCard = ui.card(padDp = 10)
        val segmented = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedDrawable(p.chipBg, dp(PILL_DP))
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        listOf(
            ThemePrefs.SYSTEM to R.string.theme_system,
            ThemePrefs.LIGHT to R.string.theme_light,
            ThemePrefs.DARK to R.string.theme_dark
        ).forEach { (theme, label) ->
            val seg = TextView(this).apply {
                text = getString(label)
                textSize = 14f
                typeface = fontMedium()
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (ThemePrefs.get(this@SettingsActivity) != theme) {
                        ThemePrefs.set(this@SettingsActivity, theme)
                        recreate()
                    }
                }
            }
            themeSegments[theme] = seg
            segmented.addView(seg, LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        themeCard.addView(segmented, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        page.addView(themeCard)

        // ----- Bahasa -----
        page.addView(ui.sectionLabel(getString(R.string.section_language)))
        val langCard = ui.card(padDp = 10)
        val langSegmented = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedDrawable(p.chipBg, dp(PILL_DP))
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        listOf(
            LangPrefs.INDONESIAN to R.string.lang_indonesian,
            LangPrefs.ENGLISH to R.string.lang_english
        ).forEach { (lang, label) ->
            val seg = TextView(this).apply {
                text = getString(label)
                textSize = 14f
                typeface = fontMedium()
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (LangPrefs.get(this@SettingsActivity) != lang) {
                        LangPrefs.set(this@SettingsActivity, lang)
                        LangPrefs.updateResources(this@SettingsActivity)
                        recreate()
                    }
                }
            }
            langSegments[lang] = seg
            langSegmented.addView(seg, LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        langCard.addView(langSegmented, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        page.addView(langCard)

        // ----- Izin -----
        page.addView(ui.sectionLabel(getString(R.string.section_access)))
        val permissionCard = ui.card()
        overlayStatus = permissionRow(permissionCard, getString(R.string.permission_overlay), true) { openOverlaySettings() }
        notificationStatus = permissionRow(permissionCard, getString(R.string.permission_notifications), false) { requestNotificationPermission() }
        page.addView(permissionCard)

        rootScroll.addView(page, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(rootScroll)
        applyInsets(rootScroll, page)
        applySystemBars(p)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun permissionRow(
        parent: LinearLayout, title: String, divider: Boolean, onClick: () -> Unit
    ): TextView {
        val state = ui.pill()
        ui.row(
            parent, title, null, state,
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            divider, onClick = onClick
        )
        return state
    }

    private fun hasNotificationPermission() =
        Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun refresh() {
        setPermissionState(overlayStatus, Settings.canDrawOverlays(this), getString(R.string.permission_setup))
        setPermissionState(notificationStatus, hasNotificationPermission(), getString(R.string.permission_allow))
        renderLangSelection()
        renderThemeSelection()
    }

    private fun renderLangSelection() {
        val selected = LangPrefs.get(this)
        langSegments.forEach { (lang, view) ->
            val on = lang == selected
            view.isSelected = on
            view.setTextColor(if (on) Color.WHITE else p.muted)
            view.background = if (on) {
                roundedDrawable(p.accent, dp(PILL_DP))
            } else {
                rippleOf(null, p.ripple, roundedDrawable(Color.BLACK, dp(PILL_DP)))
            }
        }
    }

    private fun renderThemeSelection() {
        val selected = ThemePrefs.get(this)
        themeSegments.forEach { (theme, view) ->
            val on = theme == selected
            view.isSelected = on
            view.setTextColor(if (on) Color.WHITE else p.muted)
            view.background = if (on) {
                roundedDrawable(p.accent, dp(PILL_DP))
            } else {
                rippleOf(null, p.ripple, roundedDrawable(Color.BLACK, dp(PILL_DP)))
            }
        }
    }

    private fun setPermissionState(view: TextView, granted: Boolean, action: String) {
        if (granted) {
            view.setText(R.string.permission_ready)
            ui.stylePill(view, p.ok, p.okBg)
        } else {
            view.text = getString(R.string.permission_action, action)
            ui.stylePill(view, p.link, p.linkBg)
        }
    }

    private fun openOverlaySettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun openAppNotificationSettings() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }

    private fun requestNotificationPermission() {
        if (hasNotificationPermission()) {
            openAppNotificationSettings()
            return
        }
        val blockedForever = UnlockPrefs.notificationAsked(this) &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        if (blockedForever) {
            openAppNotificationSettings()
        } else {
            UnlockPrefs.setNotificationAsked(this)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
    }
}
