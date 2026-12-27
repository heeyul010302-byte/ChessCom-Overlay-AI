package com.heeyul010302byte.chesscomoverlay

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.graphics.Color
import android.graphics.Typeface

/** On-device viewer for diagnostics written by AppLogger. */
class LogActivity : Activity() {
    private lateinit var logText: TextView
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(this)
        AppLogger.i("LOG_VIEWER", "로그 화면 열기")
        window.statusBarColor = PremiumUi.BG
        window.navigationBarColor = PremiumUi.BG
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(20))
            setBackgroundColor(PremiumUi.BG)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@LogActivity).apply {
                text = "‹"; textSize = 29f; gravity = Gravity.CENTER; setTextColor(PremiumUi.INK)
                background = PremiumUi.rounded(PremiumUi.SURFACE, dp(14), dp(1), PremiumUi.LINE)
                setOnClickListener { finish() }
            }, LinearLayout.LayoutParams(dp(42), dp(42)))
            val title = LinearLayout(this@LogActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
                addView(PremiumUi.text(this@LogActivity, "진단 로그", 21f, PremiumUi.INK, true))
                addView(PremiumUi.text(this@LogActivity, "DEVICE DIAGNOSTICS", 9f, PremiumUi.MUTED, true).apply { letterSpacing = 0.13f })
            }
            addView(title)
        }
        content.addView(header)
        content.addView(PremiumUi.text(this, "인식 · ONNX 모델 · 화면 캡처 · Stockfish 기록을 확인할 수 있습니다. 로그는 이 기기 안에 저장됩니다.", 12f, PremiumUi.MUTED).apply {
            setPadding(0, dp(15), 0, dp(15))
        })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(PremiumUi.action(this, "새로고침", null, "↻", compact = true) { refreshLogs() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        actions.addView(PremiumUi.action(this, "전체 복사", null, "▣", compact = true) { copyLogs() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(5) })
        content.addView(actions)

        val terminal = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = PremiumUi.gradient(0xFF214B19.toInt(), 0xFF102C13.toInt(), dp(22))
        }
        val terminalHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(PremiumUi.text(this@LogActivity, "●  ●  ●", 10f, 0xFFA6CB95.toInt(), true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(PremiumUi.pill(this@LogActivity, "LOCAL ONLY", true))
        }
        terminal.addView(terminalHead)
        scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        logText = TextView(this).apply {
            setTextColor(0xFFE9F8E2.toInt())
            textSize = 11f
            typeface = Typeface.create("monospace", Typeface.NORMAL)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(13), 0, dp(10))
            setTextIsSelectable(true)
        }
        scroll.addView(logText, ViewGroup.LayoutParams(-1, -2))
        terminal.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(4) })
        content.addView(terminal, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(13) })

        content.addView(PremiumUi.action(this, "로그 기록 삭제", "기록을 지우기 전에 확인합니다.", "⌫", compact = true) { confirmClear() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            content.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(dp(18) + bars.left, dp(18) + bars.top, dp(18) + bars.right, dp(20) + bars.bottom)
                insets
            }
        }
        setContentView(content)
        refreshLogs()
        PremiumUi.animateEntrance(terminal)
    }

    override fun onResume() {
        super.onResume()
        if (::logText.isInitialized) refreshLogs()
    }

    private fun refreshLogs() {
        val value = AppLogger.read(this)
        logText.text = value.ifBlank {
            "아직 기록된 로그가 없습니다.\n\n화면 분석을 실행한 뒤 문제가 생기면 이 화면에서 새로고침해 주세요."
        }
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun copyLogs() {
        val value = AppLogger.read(this)
        if (value.isBlank()) {
            Toast.makeText(this, "복사할 로그가 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Chess.com Overlay AI logs", value))
        Toast.makeText(this, "로그를 클립보드에 복사했습니다.", Toast.LENGTH_LONG).show()
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle("로그를 삭제할까요?")
            .setMessage("저장된 진단 기록이 이 기기에서 삭제됩니다.")
            .setNegativeButton("취소", null)
            .setPositiveButton("삭제") { _, _ ->
                AppLogger.clear(this)
                refreshLogs()
                Toast.makeText(this, "로그를 삭제했습니다.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
