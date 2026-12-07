package com.example.touchlock

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

internal const val PILL_DP = 100

private fun Context.fontOrNull(name: String): Typeface? {
    val id = resources.getIdentifier(name, "font", packageName)
    return if (id != 0) try { resources.getFont(id) } catch (_: Exception) { null } else null
}
internal fun Context.fontMedium(): Typeface =
    fontOrNull("poppins_medium") ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
internal fun Context.fontBold(): Typeface =
    fontOrNull("poppins_semibold") ?: Typeface.create("sans-serif-medium", Typeface.BOLD)

internal fun Int.withAlpha(alpha: Int): Int = Color.argb(alpha, Color.red(this), Color.green(this), Color.blue(this))

internal fun roundedDrawable(color: Int, radiusPx: Int, strokeColor: Int? = null, strokePx: Int = 1) =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx.toFloat()
        if (strokeColor != null) setStroke(strokePx, strokeColor)
    }

internal fun circleDrawable(color: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
}

internal fun rippleOf(content: Drawable?, color: Int, mask: Drawable = ColorDrawable(Color.BLACK)) =
    RippleDrawable(ColorStateList.valueOf(color), content, mask)

@Suppress("DEPRECATION")
internal fun Activity.applySystemBars(p: Palette) {
    val light = !p.isDark
    if (Build.VERSION.SDK_INT >= 30) {
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
        if (Build.VERSION.SDK_INT < 35) {
            window.statusBarColor = p.pageBg
            window.navigationBarColor = p.pageBg
        }
    } else {
        window.statusBarColor = p.pageBg
        window.navigationBarColor = p.pageBg
        window.decorView.systemUiVisibility =
            if (light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
    }
}

internal fun Activity.applyInsets(root: View, page: View) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            page.setPadding(dp(20), bars.top + dp(12), dp(20), bars.bottom + dp(24))
            insets
        }
    }
}

internal class ToggleView(context: Context, private val onColor: Int, private val offColor: Int) : View(context) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val evaluator = ArgbEvaluator()
    private var progress = 0f
    private var checked = false
    private var animator: ValueAnimator? = null

    fun setChecked(value: Boolean, animate: Boolean) {
        if (value == checked) return
        checked = value
        animator?.cancel()
        val target = if (value) 1f else 0f
        if (!animate || !isLaidOut) {
            progress = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 180
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        track.color = evaluator.evaluate(progress, offColor, onColor) as Int
        canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, track)
        val r = h / 2 - h * 0.15f
        val cx = h / 2 + (w - h) * progress
        canvas.drawCircle(cx, h / 2, r, thumb)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}

internal class UiKit(private val ctx: Context, val p: Palette) {
    private fun dp(v: Int) = ctx.dp(v)

    fun card(padDp: Int = 0, radiusDp: Int = 24): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedDrawable(p.cardBg, dp(radiusDp), p.border)
        clipToOutline = true
        if (!p.isDark) elevation = dp(2).toFloat()
        setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
    }

    fun sectionLabel(label: String) = TextView(ctx).apply {
        text = label
        textSize = 13.5f
        typeface = ctx.fontMedium()
        setTextColor(p.muted)
        setPadding(dp(8), dp(24), 0, dp(10))
    }

    fun iconButton(iconRes: Int, description: String, onClick: () -> Unit) = ImageView(ctx).apply {
        setImageResource(iconRes)
        setColorFilter(p.ink)
        background = rippleOf(
            circleDrawable(p.chipBg), p.ripple, circleDrawable(Color.BLACK)
        )
        setPadding(dp(11), dp(11), dp(11), dp(11))
        isClickable = true
        isFocusable = true
        contentDescription = description
        setOnClickListener { onClick() }
    }

    fun pillButton(): TextView = TextView(ctx).apply {
        textSize = 16f
        typeface = ctx.fontBold()
        gravity = Gravity.CENTER
        setPadding(dp(24), 0, dp(24), 0)
        isClickable = true
        isFocusable = true
    }

    fun stylePillButton(view: TextView, bg: Int, fg: Int = Color.WHITE) {
        view.setTextColor(fg)
        view.background = rippleOf(
            roundedDrawable(bg, dp(PILL_DP)), Color.argb(70, 255, 255, 255), roundedDrawable(Color.BLACK, dp(PILL_DP))
        )
    }

    fun radio(): View = View(ctx)

    fun renderRadio(view: View, on: Boolean) {
        val ring = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), if (on) p.accent else p.muted)
        }
        view.background = if (on) {
            LayerDrawable(arrayOf(ring, circleDrawable(p.accent))).apply {
                setLayerInset(1, dp(5), dp(5), dp(5), dp(5))
            }
        } else ring
        view.contentDescription = ctx.getString(if (on) R.string.state_selected else R.string.state_not_selected)
    }

    fun pill(): TextView = TextView(ctx).apply {
        textSize = 12.5f
        typeface = ctx.fontMedium()
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(6), dp(14), dp(6))
    }

    fun stylePill(view: TextView, fg: Int, bg: Int) {
        view.setTextColor(fg)
        view.background = roundedDrawable(bg, dp(PILL_DP))
    }

    fun setRowSelected(row: View, on: Boolean) {
        val tint = if (on) roundedDrawable(p.accent.withAlpha(if (p.isDark) 48 else 30), dp(20)) else null
        row.background = rippleOf(tint, p.ripple, roundedDrawable(Color.BLACK, dp(20)))
    }

    fun row(
        parent: LinearLayout,
        title: String,
        subtitle: String?,
        trailing: View,
        trailingW: Int,
        trailingH: Int,
        divider: Boolean,
        radiusDp: Int = 0,
        onClick: (() -> Unit)?
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(if (subtitle == null) 56 else 68)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                val mask = if (radiusDp > 0) roundedDrawable(Color.BLACK, dp(radiusDp)) else ColorDrawable(Color.BLACK)
                background = rippleOf(null, p.ripple, mask)
                setOnClickListener { onClick() }
            }
        }
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(ctx).apply {
            text = title
            textSize = 15.5f
            setTextColor(p.ink)
            typeface = ctx.fontMedium()
        })
        if (subtitle != null) {
            texts.addView(TextView(ctx).apply {
                text = subtitle
                textSize = 13f
                setTextColor(p.muted)
                setLineSpacing(0f, 1.1f)
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(trailing, LinearLayout.LayoutParams(trailingW, trailingH).apply { leftMargin = dp(12) })

        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        if (divider) {
            parent.addView(View(ctx).apply { setBackgroundColor(p.border) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply { leftMargin = dp(16) })
        }
        return row
    }
}
