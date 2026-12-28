package com.heeyul010302byte.chesscomoverlay

import android.app.Service
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Build
import android.content.SharedPreferences
import android.graphics.Canvas
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.IBinder
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class OverlayService : Service(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var wm: WindowManager
    private lateinit var prefs: SharedPreferences
    private var bubbleRoot: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var menu: LinearLayout? = null
    private var guideView: BoardGuideView? = null
    private var guideAdded = false
    private var analysisView: AnalysisOverlayView? = null
    private var analysisAdded = false
    private var miniBoardView: MiniChessboardView? = null
    private var miniBoardAdded = false
    private var expanded = false
    private val analysisReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action != ChessSignals.ACTION_ANALYSIS) return
            val move = intent.getStringExtra(ChessSignals.EXTRA_BESTMOVE)
            val score = intent.getStringExtra(ChessSignals.EXTRA_SCORE) ?: ""
            val status = intent.getStringExtra(ChessSignals.EXTRA_STATUS) ?: ""
            val bottom = intent.getBooleanExtra(ChessSignals.EXTRA_WHITE_BOTTOM, OverlayPrefs.lastWhiteAtBottom(this@OverlayService, OverlayPrefs.mode(this@OverlayService)))
            analysisView?.update(move, score, status, bottom)
            val pieces = intent.getStringArrayListExtra(ChessSignals.EXTRA_PIECES)
            miniBoardView?.update(pieces, move, score, status, bottom)
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        AppLogger.i("OVERLAY", "플로팅 오버레이 서비스 생성")
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("chesscom_overlay", MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(this)
        createAnalysisView()
        createBubble()
        updateGuide()
        updateMiniBoard()
        connectCaptureVisibility()
        val filter = IntentFilter(ChessSignals.ACTION_ANALYSIS)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(analysisReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(analysisReceiver, filter)
        }
    }

    private fun connectCaptureVisibility() {
        OverlayCaptureGate.attach { visible, completed ->
            val applyVisibility = {
                val visibility = if (visible) View.VISIBLE else View.INVISIBLE
                analysisView?.visibility = visibility
                guideView?.visibility = visibility
                bubbleRoot?.visibility = visibility
                miniBoardView?.visibility = visibility
                completed()
            }
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                applyVisibility()
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).post { applyVisibility() }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun createAnalysisView() {
        analysisView = AnalysisOverlayView(this)
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        wm.addView(analysisView, p)
        analysisAdded = true
    }

    private fun createBubble() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val bubble = TextView(this).apply {
            text = "♞"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setTypeface(Typeface.DEFAULT_BOLD)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF72D92C.toInt(), 0xFF36A900.toInt())
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(dp(1), 0xFFDFF9D3.toInt())
            }
            elevation = dp(9).toFloat()
            contentDescription = "Knight Chess Assistant 메뉴 열기"
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
        }
        menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xF12E6E1D.toInt(), 0xF11A4217.toInt())
            ).apply {
                cornerRadius = dp(21).toFloat()
                setStroke(dp(1), 0xAA9BE77A.toInt())
            }
            elevation = dp(8).toFloat()
            visibility = View.GONE
        }
        val menuActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        menuActions.addView(menuButton("⇄ 대전 모드") { toggleMode() })
        menuActions.addView(menuButton("⌖ 위치 안내") { toggleGuide() })
        menuActions.addView(menuButton("▦ 미니 보드") { toggleMiniBoard() })
        menuActions.addView(menuButton("⚙ 설정") { openSettings() })
        menu?.addView(menuActions, LinearLayout.LayoutParams(-2, -2))
        menu?.addView(buildExitButton(), LinearLayout.LayoutParams(-1, dp(39)).apply {
            topMargin = dp(4)
        })
        root.addView(bubble)
        root.addView(menu)
        bubbleRoot = root

        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = (resources.displayMetrics.heightPixels * 0.42f).toInt()
        }
        bubbleParams = params
        bubble.setOnTouchListener(makeDragListener())
        wm.addView(root, params)
        updateBubbleDescription()
    }

    private fun makeDragListener(): View.OnTouchListener {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val slop = dp(7)
        return View.OnTouchListener { _, event ->
            val p = bubbleParams ?: return@OnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX; downRawY = event.rawY
                    startX = p.x; startY = p.y; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        val root = bubbleRoot
                        p.x = startX + dx
                        p.y = startY + dy
                        if (root != null) {
                            val screenW = resources.displayMetrics.widthPixels
                            val screenH = resources.displayMetrics.heightPixels
                            val maxX = (screenW - root.width).coerceAtLeast(0)
                            val maxY = (screenH - root.height).coerceAtLeast(0)
                            p.x = p.x.coerceIn(0, maxX)
                            p.y = p.y.coerceIn(0, maxY)
                            wm.updateViewLayout(root, p)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleMenu()
                    true
                }
                else -> true
            }
        }
    }

    private fun buildExitButton(): TextView = TextView(this).apply {
        text = "⏻  전체 종료"
        textSize = 11f
        setTextColor(0xFFFFE8E5.toInt())
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = RippleDrawable(
            ColorStateList.valueOf(0x44FF8A80),
            android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(0x553D1111)
                setStroke(dp(1), 0x66FFB4AA)
            }, null
        )
        contentDescription = "분석과 플로팅 도구 전체 종료"
        isClickable = true
        isFocusable = true
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            AppLogger.i("OVERLAY", "플로팅 메뉴에서 전체 종료 요청")
            Toast.makeText(applicationContext, "체스 도우미를 종료했어요.", Toast.LENGTH_SHORT).show()
            stopService(Intent(this@OverlayService, ScreenCaptureService::class.java))
            stopSelf()
        }
    }

    private fun menuButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 11f
        setTextColor(0xFFF6FFF1.toInt())
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(12), dp(10), dp(12))
        background = RippleDrawable(
            ColorStateList.valueOf(0x4458CC02),
            android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0x002E6E1D)
            }, null
        )
        contentDescription = label
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(100).start()
            }.start()
            action()
        }
    }

    private fun toggleMenu() {
        expanded = !expanded
        val panel = menu
        val icon = bubbleRoot?.getChildAt(0)
        if (expanded) {
            panel?.apply {
                visibility = View.VISIBLE
                alpha = 0f
                scaleX = 0.96f
                animate().alpha(1f).scaleX(1f).setDuration(190).start()
            }
            icon?.animate()?.rotationBy(12f)?.setDuration(180)?.start()
        } else {
            panel?.animate()?.alpha(0f)?.scaleX(0.96f)?.setDuration(130)?.withEndAction {
                panel.visibility = View.GONE
                panel.alpha = 1f
                panel.scaleX = 1f
            }?.start()
            icon?.animate()?.rotationBy(-12f)?.setDuration(180)?.start()
        }
        updateBubbleDescription()
        bubbleRoot?.let { root ->
            bubbleParams?.let { p -> wm.updateViewLayout(root, p) }
            root.post { clampBubbleToScreen() }
        }
    }

    private fun clampBubbleToScreen() {
        val root = bubbleRoot ?: return
        val params = bubbleParams ?: return
        val maxX = (resources.displayMetrics.widthPixels - root.width).coerceAtLeast(0)
        val maxY = (resources.displayMetrics.heightPixels - root.height).coerceAtLeast(0)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(0, maxY)
        try { wm.updateViewLayout(root, params) } catch (_: Exception) { }
    }

    private fun collapseMenu() {
        expanded = false
        menu?.animate()?.alpha(0f)?.scaleX(0.96f)?.setDuration(120)?.withEndAction {
            menu?.visibility = View.GONE
            menu?.alpha = 1f
            menu?.scaleX = 1f
        }?.start()
        updateBubbleDescription()
        bubbleRoot?.let { bubbleParams?.let { p -> wm.updateViewLayout(it, p) } }
    }

    private fun toggleMode() {
        val next = if (OverlayPrefs.mode(this) == OverlayPrefs.MODE_AI) OverlayPrefs.MODE_HUMAN else OverlayPrefs.MODE_AI
        AppLogger.i("OVERLAY", "대전 모드 변경 · ${if (next == OverlayPrefs.MODE_AI) "AI" else "사람"}")
        OverlayPrefs.setMode(this, next)
        updateGuide()
        analysisView?.update(null, "", "모드 변경 · 다음 인식 결과 대기", OverlayPrefs.lastWhiteAtBottom(this, OverlayPrefs.mode(this)))
        updateBubbleDescription()
    }

    private fun toggleGuide() {
        val enabled = !OverlayPrefs.guide(this)
        AppLogger.i("OVERLAY", "위치 표시 ${if (enabled) "켜짐" else "꺼짐"}")
        OverlayPrefs.setGuide(this, enabled)
        updateGuide()
    }

    private fun toggleMiniBoard() {
        val enabled = !OverlayPrefs.miniBoard(this)
        OverlayPrefs.setMiniBoard(this, enabled)
        AppLogger.i("OVERLAY", "미니 체스판 ${if (enabled) "켜짐" else "꺼짐"}")
        updateMiniBoard()
        collapseMenu()
    }

    private fun updateMiniBoard() {
        val shouldShow = OverlayPrefs.miniBoard(this)
        if (shouldShow && !miniBoardAdded) {
            val view = MiniChessboardView(this)
            miniBoardView = view
            val p = WindowManager.LayoutParams(
                dp(156), dp(184),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = dp(8)
                y = dp(54)
            }
            try {
                wm.addView(view, p)
                miniBoardAdded = true
                AppLogger.i("OVERLAY", "오른쪽 상단 미니 체스판 표시")
            } catch (t: Throwable) {
                miniBoardView = null
                AppLogger.e("OVERLAY", "미니 체스판 표시 실패", t)
            }
        } else if (!shouldShow && miniBoardAdded) {
            try { miniBoardView?.let { wm.removeView(it) } } catch (t: Throwable) {
                AppLogger.w("OVERLAY", "미니 체스판 제거 실패", t)
            }
            miniBoardView = null
            miniBoardAdded = false
        }
    }

    private fun openLogs() {
        AppLogger.i("OVERLAY", "플로팅 메뉴에서 로그 화면 열기")
        startActivity(Intent(this, LogActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        collapseMenu()
    }

    private fun openSettings() {
        val i = Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        collapseMenu()
    }

    private fun updateBubbleDescription() {
        val modeName = if (OverlayPrefs.mode(this) == OverlayPrefs.MODE_AI) "AI" else "사람"
        (bubbleRoot?.getChildAt(0) as? TextView)?.contentDescription = "Chess.com Overlay AI $modeName 모드. 누르면 메뉴 열기"
    }

    private fun updateGuide() {
        val shouldShow = OverlayPrefs.guide(this)
        if (shouldShow && !guideAdded) {
            guideView = BoardGuideView(this)
            val p = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START }
            try {
                wm.addView(guideView, p)
                guideAdded = true
                AppLogger.d("OVERLAY", "위치 가이드 뷰 표시 완료")
            } catch (t: Throwable) {
                AppLogger.e("OVERLAY", "위치 가이드 뷰 표시 실패", t)
            }
        } else if (!shouldShow && guideAdded) {
            try { wm.removeView(guideView) } catch (t: Exception) { AppLogger.w("OVERLAY", "위치 가이드 뷰 제거 실패", t) }
            guideView = null
            guideAdded = false
        }
        guideView?.invalidate()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        updateGuide()
        updateMiniBoard()
        analysisView?.invalidate()
        updateBubbleDescription()
    }

    override fun onDestroy() {
        OverlayCaptureGate.setVisible(true) {}
        OverlayCaptureGate.detach()
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        try { unregisterReceiver(analysisReceiver) } catch (_: Exception) { }
        try { bubbleRoot?.let { wm.removeView(it) } } catch (_: Exception) { }
        try { if (guideAdded) guideView?.let { wm.removeView(it) } } catch (_: Exception) { }
        try { if (analysisAdded) analysisView?.let { wm.removeView(it) } } catch (_: Exception) { }
        try { if (miniBoardAdded) miniBoardView?.let { wm.removeView(it) } } catch (_: Exception) { }
        bubbleRoot = null; guideView = null; analysisView = null; miniBoardView = null; guideAdded = false; analysisAdded = false; miniBoardAdded = false
        AppLogger.i("OVERLAY", "플로팅 오버레이 서비스 종료")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    inner class BoardGuideView(context: android.content.Context) : View(context) {
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(88, 204, 2); style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat()
        }
        private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xBB58CC02.toInt(); style = Paint.Style.STROKE; strokeWidth = dp(1).toFloat()
        }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW; style = Paint.Style.FILL }
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF1FFE8.toInt(); textSize = dp(14).toFloat(); typeface = Typeface.DEFAULT_BOLD
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            val location = IntArray(2)
            getLocationOnScreen(location)
            val mode = OverlayPrefs.mode(context)
            AppLogger.i(
                "GUIDE",
                "위치 가이드 좌표계 · view=${w}×${h} · realDisplay=${metrics.widthPixels}×${metrics.heightPixels}" +
                    " · origin=${location[0]},${location[1]} · savedTop=${OverlayPrefs.boardTop(context, mode)}"
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val mode = OverlayPrefs.mode(context)
            val board = BoardScreenGeometry.rectInView(this, context, mode)
            val left = board.left
            val top = board.top
            val right = board.right
            val bottom = board.bottom
            canvas.drawRect(left, top, right, bottom, line)
            for (i in 1..7) {
                val x = left + (right - left) * i / 8f
                val y = top + (bottom - top) * i / 8f
                canvas.drawLine(x, top, x, bottom, grid)
                canvas.drawLine(left, y, right, y, grid)
            }
            canvas.drawCircle(left + 10f, top + 10f, dp(5).toFloat(), dot)
            canvas.drawCircle(right - 10f, top + 10f, dp(5).toFloat(), dot)
            canvas.drawCircle(right - 10f, bottom - 10f, dp(5).toFloat(), dot)
            canvas.drawCircle(left + 10f, bottom - 10f, dp(5).toFloat(), dot)
            val orientation = OverlayPrefs.orientationLabel(context, mode)
            canvas.drawText("${if (mode == OverlayPrefs.MODE_AI) "AI" else "사람 대전"} 위치 미리보기 · $orientation", dp(8).toFloat(), (top - dp(8)).coerceAtLeast(dp(18).toFloat()), label)
        }
    }
}
