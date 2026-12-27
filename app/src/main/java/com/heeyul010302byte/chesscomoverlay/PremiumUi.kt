package com.heeyul010302byte.chesscomoverlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Lightweight native design system: friendly green, quiet surfaces and clear hierarchy. */
object PremiumUi {
    const val BG = 0xFFF6FAF2.toInt()
    const val SURFACE = 0xFFFFFFFF.toInt()
    const val INK = 0xFF203521.toInt()
    const val MUTED = 0xFF71836D.toInt()
    const val ACCENT = 0xFF58CC02.toInt()
    const val ACCENT_DARK = 0xFF36A900.toInt()
    const val LINE = 0xFFE3EEDC.toInt()
    const val NAVY = 0xFF173D1F.toInt()
    const val PALE_GREEN = 0xFFE9F9DF.toInt()
    const val YELLOW = 0xFFFFC800.toInt()

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    fun rounded(color: Int, radius: Int, stroke: Int = 0, strokeColor: Int = LINE): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            if (stroke > 0) setStroke(stroke, strokeColor)
        }

    fun gradient(top: Int, bottom: Int, radius: Int): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)
    ).apply { cornerRadius = radius.toFloat() }

    fun card(context: Context, padding: Int = 18, dark: Boolean = false): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, padding), dp(context, padding), dp(context, padding), dp(context, padding))
        background = if (dark) gradient(0xFF2D7A18.toInt(), 0xFF1F5C15.toInt(), dp(context, 23))
        else rounded(SURFACE, dp(context, 22), dp(context, 1), LINE)
        elevation = dp(context, if (dark) 4 else 1).toFloat()
    }

    fun text(context: Context, value: CharSequence, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = true
        }

    fun label(context: Context, value: String, color: Int = MUTED): TextView = text(context, value.uppercase(), 10f, color, true).apply {
        letterSpacing = 0.10f
    }

    fun pill(context: Context, value: String, dark: Boolean = false): TextView = text(
        context, value, 10.5f, if (dark) 0xFFF1FFE9.toInt() else 0xFF2C8B17.toInt(), true
    ).apply {
        setPadding(dp(context, 11), dp(context, 7), dp(context, 11), dp(context, 7))
        background = rounded(if (dark) 0x3358CC02 else PALE_GREEN, dp(context, 30))
        letterSpacing = 0.02f
    }

    fun action(
        context: Context,
        title: String,
        subtitle: String? = null,
        symbol: String? = null,
        primary: Boolean = false,
        compact: Boolean = false,
        onClick: () -> Unit
    ): LinearLayout {
        val radius = dp(context, if (compact) 16 else 20)
        val base = if (primary) ACCENT else SURFACE
        val shape = rounded(base, radius, if (primary) 0 else dp(context, 1), if (primary) base else LINE)
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, if (compact) 13 else 17), dp(context, if (compact) 11 else 15), dp(context, 16), dp(context, if (compact) 11 else 15))
            background = RippleDrawable(
                ColorStateList.valueOf(if (primary) 0x33FFFFFF else 0x1658CC02), shape, null
            )
            isClickable = true
            isFocusable = true
            minimumHeight = dp(context, if (compact) 48 else 62)
            if (symbol != null) {
                val icon = TextView(context).apply {
                    text = symbol
                    textSize = if (compact) 17f else 20f
                    gravity = Gravity.CENTER
                    setTextColor(if (primary) Color.WHITE else ACCENT_DARK)
                    background = rounded(if (primary) 0x26FFFFFF else PALE_GREEN, dp(context, 13))
                }
                addView(icon, LinearLayout.LayoutParams(dp(context, 39), dp(context, 39)).apply { marginEnd = dp(context, 12) })
            }
            val copy = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
            copy.addView(text(context, title, if (compact) 13f else 15f, if (primary) Color.WHITE else INK, true))
            if (!subtitle.isNullOrBlank()) {
                copy.addView(text(context, subtitle, 11f, if (primary) 0xFFF0FFE8.toInt() else MUTED).apply {
                    setPadding(0, dp(context, 3), 0, 0)
                })
            }
            addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
            if (!compact) addView(text(context, "›", 24f, if (primary) 0xFFF0FFE8.toInt() else 0xFF9CAE95.toInt()))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                animate().cancel()
                scaleX = 0.985f
                scaleY = 0.985f
                animate().scaleX(1f).scaleY(1f).setDuration(130).start()
                onClick()
            }
        }
    }

    fun iconButton(context: Context, symbol: String, description: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = symbol
            contentDescription = description
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(ACCENT_DARK)
            background = RippleDrawable(
                ColorStateList.valueOf(0x2258CC02), rounded(SURFACE, dp(context, 15), dp(context, 1), LINE), null
            )
            isClickable = true
            isFocusable = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            }
        }

    fun section(context: Context, title: String, subtitle: String? = null): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(text(context, title, 16f, INK, true))
        if (!subtitle.isNullOrBlank()) addView(text(context, subtitle, 12f, MUTED).apply {
            setPadding(0, dp(context, 4), 0, 0)
        })
    }

    fun textButton(context: Context, label: String, onClick: () -> Unit): TextView = text(
        context, label, 12f, MUTED, true
    ).apply {
        gravity = Gravity.CENTER
        setPadding(dp(context, 16), dp(context, 13), dp(context, 16), dp(context, 13))
        background = RippleDrawable(ColorStateList.valueOf(0x1858CC02), rounded(SURFACE, dp(context, 14), dp(context, 1), LINE), null)
        isClickable = true
        isFocusable = true
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

    fun animateEntrance(view: View, delay: Long = 0) {
        view.alpha = 0f
        view.translationY = dp(view.context, 9).toFloat()
        view.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(280).start()
    }
}
