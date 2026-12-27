package com.heeyul010302byte.chesscomoverlay

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val requestCapture = 4102
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private lateinit var statusDot: TextView
    private lateinit var statusPill: TextView
    private var pendingCaptureResultCode: Int? = null
    private var pendingCaptureData: Intent? = null
    private var waitingForOverlayPermission = false
    private var waitingToStartAfterOverlayPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(this)
        AppLogger.i("MAIN", "메인 화면 열기")
        window.statusBarColor = PremiumUi.BG
        window.navigationBarColor = PremiumUi.BG
        if (Build.VERSION.SDK_INT >= 28) window.navigationBarDividerColor = PremiumUi.LINE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(17), dp(20), dp(24))
            setBackgroundColor(PremiumUi.BG)
        }
        content.addView(buildTopBar())
        content.addView(buildHero(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        content.addView(buildStatusCard(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        content.addView(PremiumUi.action(
            this,
            "체스 도우미 시작하기",
            "화면 공유를 허용하면 플로팅 도구가 자동으로 열려요.",
            "▶",
            primary = true
        ) { requestScreenCapture() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        content.addView(PremiumUi.textButton(this, "도우미 끄기 · 분석과 플로팅 도구 모두 종료") { stopAll() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        content.addView(buildGuideCard(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(19) })
        content.addView(PremiumUi.text(this, "KNIGHT CHESS ASSISTANT  ·  v0.8", 9f, 0xFF9AA895.toInt(), true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.07f
            setPadding(0, dp(21), 0, 0)
        })
        content.addView(PremiumUi.text(this, "made by 권희율", 10.5f, PremiumUi.MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, dp(4))
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = true
            setBackgroundColor(PremiumUi.BG)
            addView(content)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(PremiumUi.BG)
            addView(scroll, FrameLayout.LayoutParams(-1, -1))
        }
        val splash = buildSplash()
        root.addView(splash, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        for (i in 0 until content.childCount) PremiumUi.animateEntrance(content.getChildAt(i), i * 28L)
        playSplash(splash)
    }

    private fun buildSplash(): FrameLayout {
        val splash = FrameLayout(this).apply {
            background = PremiumUi.gradient(0xFFF8FCF5.toInt(), 0xFFEAF8E3.toInt(), 0)
            isClickable = true
            isFocusable = true
        }
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val mark = TextView(this).apply {
            text = "♞"
            textSize = 54f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = PremiumUi.gradient(0xFF75D92F.toInt(), 0xFF35A800.toInt(), dp(25))
            elevation = dp(8).toFloat()
            alpha = 0f
            scaleX = 0.92f
            scaleY = 0.92f
        }
        center.addView(mark, LinearLayout.LayoutParams(dp(88), dp(88)))
        val title = PremiumUi.text(this, "Chess.com 체스", 23f, PremiumUi.INK, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, 0)
            alpha = 0f
        }
        center.addView(title)
        val subtitle = PremiumUi.text(this, "CHESS ASSISTANT", 10f, PremiumUi.ACCENT_DARK, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.22f
            setPadding(0, dp(5), 0, 0)
            alpha = 0f
        }
        center.addView(subtitle)
        val byline = PremiumUi.text(this, "made by 권희율", 11f, PremiumUi.MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
            alpha = 0f
        }
        center.addView(byline)
        splash.addView(center, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        return splash
    }

    private fun playSplash(splash: FrameLayout) {
        val center = splash.getChildAt(0) as? LinearLayout ?: return
        val mark = center.getChildAt(0)
        val title = center.getChildAt(1)
        val subtitle = center.getChildAt(2)
        val byline = center.getChildAt(3)
        splash.post {
            mark.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(360).start()
            title.animate().alpha(1f).setStartDelay(90).setDuration(340).start()
            subtitle.animate().alpha(1f).setStartDelay(160).setDuration(320).start()
            byline.animate().alpha(1f).setStartDelay(230).setDuration(320).start()
            splash.postDelayed({
                splash.animate().alpha(0f).setDuration(360).withEndAction {
                    (splash.parent as? android.view.ViewGroup)?.removeView(splash)
                }.start()
            }, 1120L)
        }
    }

    private fun buildTopBar(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val mark = TextView(this@MainActivity).apply {
            text = "♞"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = PremiumUi.gradient(0xFF70D92A.toInt(), 0xFF39A900.toInt(), dp(15))
            elevation = dp(2).toFloat()
        }
        addView(mark, LinearLayout.LayoutParams(dp(46), dp(46)))
        val names = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
            addView(PremiumUi.text(this@MainActivity, "KNIGHT", 17f, PremiumUi.INK, true).apply { letterSpacing = 0.08f })
            addView(PremiumUi.text(this@MainActivity, "CHESS ASSISTANT", 9f, PremiumUi.MUTED, true).apply { letterSpacing = 0.13f })
        }
        addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        addView(PremiumUi.iconButton(this@MainActivity, "⚙", "설정 열기") {
            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
        }, LinearLayout.LayoutParams(dp(46), dp(46)))
    }

    private fun buildHero(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(21), dp(22), dp(21), dp(21))
        background = PremiumUi.gradient(0xFFE5FBD9.toInt(), 0xFFF3FBEA.toInt(), dp(25))
        addView(PremiumUi.label(this@MainActivity, "YOUR NEXT MOVE STARTS HERE", 0xFF438E25.toInt()))
        addView(PremiumUi.text(this@MainActivity, "체스에만\n집중하세요.", 29f, 0xFF1F421A.toInt(), true).apply {
            setPadding(0, dp(10), 0, dp(8))
            setLineSpacing(dp(1).toFloat(), 1f)
        })
        addView(PremiumUi.text(this@MainActivity, "체스판을 읽고, 분석 결과를 게임 화면 위에\n알기 쉽게 보여드려요.", 13f, 0xFF56734D.toInt()).apply {
            setLineSpacing(dp(3).toFloat(), 1f)
        })
        addView(PremiumUi.pill(this@MainActivity, "ON-DEVICE  ·  STOCKFISH"), LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(15)
        })
    }

    private fun buildStatusCard(): View = PremiumUi.card(this, 16).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        statusDot = PremiumUi.text(this@MainActivity, "●", 14f, PremiumUi.ACCENT_DARK, true)
        addView(statusDot, LinearLayout.LayoutParams(dp(23), -2))
        val copy = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            statusTitle = PremiumUi.text(this@MainActivity, "시작할 준비가 됐어요", 14f, PremiumUi.INK, true)
            statusDetail = PremiumUi.text(this@MainActivity, "버튼을 누르면 안내에 따라 바로 시작할 수 있어요.", 11f, PremiumUi.MUTED)
            addView(statusTitle)
            addView(statusDetail, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        }
        addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        statusPill = PremiumUi.pill(this@MainActivity, "READY")
        addView(statusPill)
    }

    private fun buildGuideCard(): View = PremiumUi.card(this, 17).apply {
        addView(PremiumUi.text(this@MainActivity, "처음 사용한다면", 15f, PremiumUi.INK, true))
        addView(PremiumUi.text(this@MainActivity, "아래 세 단계만 따라 하면 돼요.", 11f, PremiumUi.MUTED).apply {
            setPadding(0, dp(3), 0, dp(13))
        })
        addGuideStep(this, "1", "분석 시작", "화면 공유 요청이 나타나요.")
        addGuideStep(this, "2", "전체 화면 공유 허용", "Android 안내창에서 허용을 눌러주세요.")
        addGuideStep(this, "3", "체스 화면으로 이동", "플로팅 나이트 아이콘을 눌러 도구를 열어요.")
    }

    private fun addGuideStep(parent: LinearLayout, number: String, title: String, detail: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        val numberView = TextView(this).apply {
            text = number
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(0xFF2C841A.toInt())
            background = PremiumUi.rounded(PremiumUi.PALE_GREEN, dp(12))
        }
        row.addView(numberView, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(11) })
        val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        copy.addView(PremiumUi.text(this@MainActivity, title, 12f, PremiumUi.INK, true))
        copy.addView(PremiumUi.text(this@MainActivity, detail, 10.5f, PremiumUi.MUTED).apply {
            setPadding(0, dp(2), 0, 0)
        })
        row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        parent.addView(row)
    }

    private fun updateStatus(title: String, detail: String, active: Boolean = false) {
        statusTitle.text = title
        statusDetail.text = detail
        statusPill.text = if (active) "ACTIVE" else "IDLE"
        statusDot.setTextColor(if (active) PremiumUi.ACCENT_DARK else 0xFF9AA895.toInt())
        statusDot.animate().scaleX(1.13f).scaleY(1.13f).setDuration(100).withEndAction {
            statusDot.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
        }.start()
    }

    private fun stopAll() {
        stopService(Intent(this, ScreenCaptureService::class.java))
        stopService(Intent(this, OverlayService::class.java))
        updateStatus("도우미가 종료됐어요", "분석과 플로팅 도구를 모두 종료했습니다.")
        AppLogger.i("MAIN", "분석 및 오버레이 전체 종료")
    }

    private fun requestOverlayPermission() {
        AppLogger.i("PERMISSION", "오버레이 권한 확인")
        if (Settings.canDrawOverlays(this)) {
            updateStatus("권한 확인 완료", "다른 앱 위 표시 권한이 허용되어 있어요.", true)
            return
        }
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun requestScreenCapture() {
        if (!Settings.canDrawOverlays(this)) {
            waitingToStartAfterOverlayPermission = true
            updateStatus("한 번만 권한을 허용해주세요", "권한 설정 화면에서 다른 앱 위 표시를 켜주세요.")
            requestOverlayPermission()
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        updateStatus("화면 공유를 기다리는 중", "Android 안내창에서 전체 화면 공유를 선택해주세요.")
        startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
    }

    @Deprecated("MediaProjection consent is returned through Activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != requestCapture) return
        if (resultCode != RESULT_OK || data == null) {
            AppLogger.w("PERMISSION", "화면 캡처 권한 거부 또는 결과 데이터 없음")
            updateStatus("화면 공유가 취소됐어요", "분석을 시작하려면 화면 공유 권한이 필요합니다.")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            pendingCaptureResultCode = resultCode
            pendingCaptureData = data
            waitingForOverlayPermission = true
            updateStatus("오버레이 권한 확인 중", "권한을 허용하면 분석이 자동으로 시작됩니다.")
            requestOverlayPermission()
            return
        }
        startCaptureAndOverlay(resultCode, data)
    }

    override fun onResume() {
        super.onResume()
        if (waitingToStartAfterOverlayPermission && Settings.canDrawOverlays(this)) {
            waitingToStartAfterOverlayPermission = false
            requestScreenCapture()
            return
        }
        if (waitingForOverlayPermission && Settings.canDrawOverlays(this)) {
            val code = pendingCaptureResultCode
            val data = pendingCaptureData
            waitingForOverlayPermission = false
            pendingCaptureResultCode = null
            pendingCaptureData = null
            if (code != null && data != null) startCaptureAndOverlay(code, data)
        }
    }

    private fun startCaptureAndOverlay(resultCode: Int, data: Intent) {
        AppLogger.i("CAPTURE", "화면 캡처 및 분석 서비스 시작 요청")
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
        else startService(serviceIntent)
        runCatching { startService(Intent(this, OverlayService::class.java)) }
            .onSuccess {
                AppLogger.i("OVERLAY", "플로팅 오버레이 시작 요청")
                updateStatus("도우미가 실행 중이에요", "체스 화면으로 이동해 플로팅 나이트를 눌러보세요.", true)
            }
            .onFailure {
                AppLogger.e("OVERLAY", "플로팅 오버레이 시작 실패", it)
                updateStatus("플로팅 도구 실행 실패", it.message ?: "진단 로그에서 원인을 확인해주세요.")
            }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
