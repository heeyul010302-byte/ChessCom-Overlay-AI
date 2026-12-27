package com.heeyul010302byte.chesscomoverlay

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class SettingsActivity : Activity() {
    private lateinit var yoloState: TextView
    private lateinit var yoloAction: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = PremiumUi.BG
        window.navigationBarColor = PremiumUi.BG
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(17), dp(20), dp(25))
            setBackgroundColor(PremiumUi.BG)
        }
        content.addView(buildTopBar())
        content.addView(PremiumUi.text(this, "필요한 것만 간단하게 설정하세요.", 12f, PremiumUi.MUTED).apply {
            setPadding(0, dp(18), 0, dp(16))
        })

        val boardCard = PremiumUi.card(this, 17)
        boardCard.addView(PremiumUi.text(this, "보드 방향", 15f, PremiumUi.INK, true))
        boardCard.addView(PremiumUi.text(this, "체스판에서 아래쪽에 있는 기물 색을 선택하세요.", 11f, PremiumUi.MUTED).apply {
            setPadding(0, dp(4), 0, dp(12))
        })
        val orientationValues = listOf(
            OverlayPrefs.ORIENTATION_AUTO,
            OverlayPrefs.ORIENTATION_WHITE_BOTTOM,
            OverlayPrefs.ORIENTATION_BLACK_BOTTOM
        )
        val orientationLabels = listOf("자동", "백 아래", "흑 아래")
        boardCard.addView(segmented(
            orientationLabels,
            orientationValues.indexOf(OverlayPrefs.boardOrientation(this)).coerceAtLeast(0)
        ) { selected -> OverlayPrefs.setBoardOrientation(this, orientationValues[selected]) })
        boardCard.addView(PremiumUi.text(this, "추천할 차례", 15f, PremiumUi.INK, true).apply {
            setPadding(0, dp(19), 0, 0)
        })
        boardCard.addView(PremiumUi.text(this, "내가 둘 색을 고르거나, 아래쪽 플레이어로 자동 설정할 수 있어요.", 11f, PremiumUi.MUTED).apply {
            setPadding(0, dp(4), 0, dp(12))
        })
        val turnValues = listOf("auto", "w", "b")
        val turnLabels = listOf("아래쪽 자동", "백 차례", "흑 차례")
        boardCard.addView(segmented(
            turnLabels,
            turnValues.indexOf(OverlayPrefs.turnMode(this)).coerceAtLeast(0)
        ) { selected -> OverlayPrefs.setTurnMode(this, turnValues[selected]) })
        content.addView(boardCard)

        val layoutContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(15), dp(5), dp(15), dp(14))
        }
        addTopControl(layoutContent, "AI 대전 화면 위치", OverlayPrefs.MODE_AI)
        addTopControl(layoutContent, "사람 대전 화면 위치", OverlayPrefs.MODE_HUMAN)
        addBoardWidthControl(layoutContent)
        layoutContent.addView(PremiumUi.textButton(this, "화면 위치 기본값으로 초기화") {
            OverlayPrefs.setBoardTop(this, OverlayPrefs.MODE_AI, 0.236f)
            OverlayPrefs.setBoardTop(this, OverlayPrefs.MODE_HUMAN, 0.236f)
            OverlayPrefs.setBoardWidth(this, 1.0f)
            recreate()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        val layoutCard = PremiumUi.card(this, 0)
        layoutCard.addView(PremiumUi.action(this, "화면 위치와 크기", "보드가 어긋날 때만 조정하세요.", "⌖") {
            layoutContent.visibility = if (layoutContent.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        layoutCard.addView(layoutContent)
        content.addView(layoutCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val advancedContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(15), dp(5), dp(15), dp(14))
        }
        yoloState = PremiumUi.pill(this, "꺼짐")
        yoloAction = PremiumUi.action(this, "자동 모서리 인식", "체스판 테두리를 자동으로 찾아요.", "◎", compact = true) {
            val enabled = !OverlayPrefs.autoCorners(this)
            OverlayPrefs.setAutoCorners(this, enabled)
            updateYoloLabel()
        }
        val yoloRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(yoloAction, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(9) })
            addView(yoloState)
        }
        advancedContent.addView(yoloRow)
        advancedContent.addView(PremiumUi.text(this, "일반적인 화면에서는 꺼짐으로 사용해도 괜찮아요. 인식 위치가 흔들릴 때 켜보세요.", 11f, PremiumUi.MUTED).apply {
            setPadding(0, dp(8), 0, 0)
        })
        val advancedCard = PremiumUi.card(this, 0)
        advancedCard.addView(PremiumUi.action(this, "고급 인식 옵션", "자동 모서리 인식 설정", "⚙") {
            advancedContent.visibility = if (advancedContent.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        advancedCard.addView(advancedContent)
        content.addView(advancedCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        content.addView(PremiumUi.action(this, "진단 로그", "문제가 생겼을 때 기록을 확인하거나 복사하세요.", "≋") {
            startActivity(Intent(this, LogActivity::class.java))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        content.addView(PremiumUi.text(this, "설정은 자동으로 저장됩니다.", 10f, 0xFF91A28B.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = true
            setBackgroundColor(PremiumUi.BG)
            addView(content)
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
        updateYoloLabel()
        for (i in 0 until content.childCount) PremiumUi.animateEntrance(content.getChildAt(i), i * 25L)
    }

    private fun buildTopBar(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(PremiumUi.iconButton(this@SettingsActivity, "‹", "뒤로 가기") { finish() },
            LinearLayout.LayoutParams(dp(44), dp(44)))
        addView(PremiumUi.text(this@SettingsActivity, "설정", 21f, PremiumUi.INK, true),
            LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(13) })
        addView(PremiumUi.pill(this@SettingsActivity, "CUSTOMIZE"))
    }

    private fun segmented(labels: List<String>, initial: Int, onSelect: (Int) -> Unit): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = PremiumUi.rounded(0xFFF0F5EC.toInt(), dp(15))
        }
        val options = ArrayList<TextView>()
        var selectedIndex = initial.coerceIn(labels.indices)
        fun paint() {
            options.forEachIndexed { index, item ->
                val chosen = index == selectedIndex
                item.background = if (chosen) PremiumUi.rounded(PremiumUi.ACCENT, dp(12))
                    else PremiumUi.rounded(0x00FFFFFF, dp(12))
                item.setTextColor(if (chosen) 0xFFFFFFFF.toInt() else PremiumUi.MUTED)
                item.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                item.elevation = if (chosen) dp(1).toFloat() else 0f
            }
        }
        labels.forEachIndexed { index, label ->
            val item = PremiumUi.text(this, label, 11f, PremiumUi.MUTED, true).apply {
                gravity = Gravity.CENTER
                minHeight = dp(39)
                setPadding(dp(5), dp(6), dp(5), dp(6))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedIndex = index
                    paint()
                    performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    onSelect(index)
                }
            }
            options.add(item)
            container.addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (index > 0) marginStart = dp(3)
            })
        }
        paint()
        return container
    }

    private fun addTopControl(parent: LinearLayout, title: String, mode: Int) {
        val label = PremiumUi.text(this, "", 12f, PremiumUi.INK, true)
        val seek = SeekBar(this).apply {
            max = 250
            progress = (((OverlayPrefs.boardTop(this@SettingsActivity, mode) - 0.20f) / 0.25f) * 250).toInt().coerceIn(0, 250)
            progressTintList = ColorStateList.valueOf(PremiumUi.ACCENT_DARK)
            thumbTintList = ColorStateList.valueOf(PremiumUi.ACCENT_DARK)
        }
        fun refresh() {
            val value = 0.10f + seek.progress / 500f
            label.text = "$title  ·  ${(value * 100).toInt()}%"
            OverlayPrefs.setBoardTop(this@SettingsActivity, mode, value)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { if (fromUser) refresh() }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        refresh()
        parent.addView(label, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        parent.addView(seek, LinearLayout.LayoutParams(-1, dp(40)))
    }

    private fun addBoardWidthControl(parent: LinearLayout) {
        val label = PremiumUi.text(this, "", 12f, PremiumUi.INK, true)
        val seek = SeekBar(this).apply {
            max = 250
            progress = (((OverlayPrefs.boardWidth(this@SettingsActivity) - 0.75f) / 0.25f) * 250).toInt().coerceIn(0, 250)
            progressTintList = ColorStateList.valueOf(PremiumUi.ACCENT_DARK)
            thumbTintList = ColorStateList.valueOf(PremiumUi.ACCENT_DARK)
        }
        fun refresh() {
            val value = 0.75f + seek.progress / 1000f
            label.text = "체스판 너비  ·  ${(value * 100).toInt()}%"
            OverlayPrefs.setBoardWidth(this@SettingsActivity, value)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { if (fromUser) refresh() }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        refresh()
        parent.addView(label, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        parent.addView(seek, LinearLayout.LayoutParams(-1, dp(40)))
    }

    private fun updateYoloLabel() {
        val enabled = OverlayPrefs.autoCorners(this)
        yoloState.text = if (enabled) "켜짐" else "꺼짐"
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
