package com.heeyul010302byte.chesscomoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import java.nio.ByteBuffer
import kotlin.math.min

/** Same-device capture -> board crop -> piece ONNX -> FEN -> embedded Stockfish -> arrow broadcast. */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    private var inference: ChessInferenceEngine? = null
    private var stockfish: StockfishEngine? = null
    private var lastFrameAt = 0L
    private var lastFen: String? = null
    private var lastMove: String? = null
    private var lastScore: String = ""
    private var busy = false
    @Volatile private var waitingForCleanFrame = false
    @Volatile private var captureCleanFrame = false
    @Volatile private var cleanCaptureRequested = false
    @Volatile private var cleanCaptureRetryAfter = 0L
    private var lastDiagnosticLogAt = 0L
    @Volatile private var released = false

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        AppLogger.i("CAPTURE", "화면 분석 서비스 생성")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (projection != null) return START_STICKY
        if (intent == null) {
            AppLogger.e("CAPTURE", "시작 Intent가 없어 화면 분석 서비스를 중지함")
            stopSelf(); return START_NOT_STICKY
        }
        AppLogger.i("CAPTURE", "화면 분석 서비스 시작 명령 수신")
        startCaptureForeground()
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || data == null) {
            AppLogger.e("CAPTURE", "화면 캡처 권한 데이터가 올바르지 않음 · resultCode=$resultCode · data=${data != null}")
            stopSelf(); return START_NOT_STICKY
        }

        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, data)
            val metrics = displayMetrics()
            worker = HandlerThread("ChessScreenCapture").also { it.start() }
            handler = Handler(worker!!.looper)
            reader = ImageReader.newInstance(metrics.widthPixels, metrics.heightPixels, android.graphics.PixelFormat.RGBA_8888, 2)
            reader!!.setOnImageAvailableListener({ source -> onFrameAvailable(source) }, handler)
            projection!!.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    releaseCapture(stopProjection = false)
                    stopSelf()
                }
            }, handler)
            virtualDisplay = projection!!.createVirtualDisplay(
                "ChessOverlayDisplay", metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler
            )
            sendStatus("화면 캡처 연결됨 · ${metrics.widthPixels}×${metrics.heightPixels}")
            AppLogger.i("CAPTURE", "MediaProjection 시작 완료 · ${metrics.widthPixels}×${metrics.heightPixels} · densityDpi=${metrics.densityDpi}")
        } catch (t: Throwable) {
            AppLogger.e("CAPTURE", "화면 캡처 시작 실패", t)
            sendStatus("화면 캡처 시작 실패: ${t.message}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun onFrameAvailable(source: ImageReader) {
        val image = try { source.acquireLatestImage() } catch (t: Exception) {
            AppLogger.w("CAPTURE", "최신 화면 프레임 가져오기 실패", t)
            null
        } ?: return

        if (released || busy) {
            image.close()
            return
        }

        // A clean frame is captured only as a fallback after board validation fails
        // on an ordinary frame. Most refreshes therefore keep every overlay visible.
        if (captureCleanFrame) {
            captureCleanFrame = false
            waitingForCleanFrame = false
            cleanCaptureRequested = false
            busy = true
            lastFrameAt = SystemClock.elapsedRealtime()
            try {
                val bitmap = imageToBitmap(image)
                image.close()
                OverlayCaptureGate.setVisible(true) {}
                processFrame(bitmap, isCleanCapture = true)
            } catch (t: Throwable) {
                try { image.close() } catch (_: Exception) { }
                OverlayCaptureGate.setVisible(true) {}
                cleanCaptureRetryAfter = SystemClock.elapsedRealtime() + 5_000L
                AppLogger.e("CAPTURE", "깨끗한 화면 프레임 처리 준비 실패", t)
                sendStatus("프레임 처리 오류: ${t.message}")
                busy = false
            }
            return
        }

        if (waitingForCleanFrame) {
            image.close()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (cleanCaptureRequested && now >= cleanCaptureRetryAfter) {
            image.close()
            waitingForCleanFrame = true
            OverlayCaptureGate.setVisible(false) {
                handler?.postDelayed({
                    if (!released) {
                        captureCleanFrame = true
                    } else {
                        waitingForCleanFrame = false
                        OverlayCaptureGate.setVisible(true) {}
                    }
                }, 40L)
            }
            return
        }

        if (now - lastFrameAt < 700L) {
            image.close()
            return
        }

        // Normal path: capture and analyse with the floating icon, guide and mini board
        // left on screen. The overlays are hidden only if FEN validation asks for a retry.
        lastFrameAt = now
        busy = true
        try {
            val bitmap = imageToBitmap(image)
            image.close()
            processFrame(bitmap, isCleanCapture = false)
        } catch (t: Throwable) {
            try { image.close() } catch (_: Exception) { }
            AppLogger.e("CAPTURE", "화면 프레임 변환/처리 실패", t)
            sendStatus("프레임 처리 오류: ${t.message}")
            busy = false
        }
    }

    private fun processFrame(frame: Bitmap, isCleanCapture: Boolean) {
        var stage = "분석 준비"
        try {
            stage = "화면 설정 읽기"
            val prefsMode = OverlayPrefs.mode(this)

            stage = "ONNX 모델 초기화"
            val engine = inference ?: ChessInferenceEngine(this).also {
                inference = it
                AppLogger.i("PIPELINE", "ONNX 추론 엔진 초기화 완료")
            }

            stage = "체스판 모서리 계산"
            val chessComDetected = try {
                ChessComBoardDetector.detect(frame)
            } catch (t: Throwable) {
                AppLogger.w("CHESSCOM", "Chess.com 체크무늬 보드 검출 예외 · 기존 위치 검출로 전환", t)
                null
            }
            val corners = if (chessComDetected != null) {
                AppLogger.d("CHESSCOM", "보드 검출 후보 확정 · top=${chessComDetected.top} · size=${chessComDetected.size} · score=${chessComDetected.score}")
                chessComDetected.points
            } else {
                AppLogger.w("CHESSCOM", "체커보드 검출 실패 · 수동 위치/YOLO fallback 사용 · frame=${frame.width}×${frame.height}")
                val preset = presetCorners(frame, prefsMode)
                if (OverlayPrefs.autoCorners(this)) {
                    try {
                        val detected = engine.detectBoardCorners(frame)
                        if (detected == null) android.util.Log.w("YOLO", "Automatic corner detection returned no result; using saved position")
                        else android.util.Log.d("YOLO", "Automatic corner detection succeeded")
                        detected?.points ?: preset
                    } catch (t: Throwable) {
                        android.util.Log.w("YOLO", "Automatic corner detection failed; using saved position", t)
                        preset
                    }
                } else preset
            }

            stage = "64칸 기물 인식"
            val classified = engine.classifyBoard(frame, corners)
            // Resolve board orientation from piece colors, independently of the AI/Human
            // screen-position preset. The same resolved direction is used for FEN and overlays.
            val whiteAtBottom = OverlayPrefs.resolveWhiteAtBottom(this, classified.pieces, prefsMode)
            val occupied = classified.pieces.count { it != "empty" }
            val now = SystemClock.elapsedRealtime()
            if (now - lastDiagnosticLogAt >= 15_000L) {
                lastDiagnosticLogAt = now
                AppLogger.i(
                    "PIPELINE",
                    "프레임 처리 정상 · 화면=${frame.width}×${frame.height} · 모드=${if (prefsMode == OverlayPrefs.MODE_AI) "AI" else "사람"}" +
                        " · 보드=${chessComDetected?.let { "Chess.com top=${it.top}, score=${"%.2f".format(java.util.Locale.US, it.score)}" } ?: "fallback"}" +
                        " · 자동모서리=${OverlayPrefs.autoCorners(this)} · 기물칸=$occupied/64 · 인식=${classified.inferenceMs}ms"
                )
            }

            stage = "FEN 및 현재 차례 계산"
            val position = ChessFen.fromScreenPieces(classified.pieces, whiteAtBottom, OverlayPrefs.turnMode(this))
            cleanCaptureRequested = false
            cleanCaptureRetryAfter = 0L
            AppLogger.i("FEN", "보드 방향=${if (position.whiteAtBottom) "백 아래쪽" else "흑 아래쪽"} · 차례=${position.turn} · FEN=${position.fen}")
            if (position.fen == lastFen) {
                sendAnalysis(lastMove, lastScore, if (lastMove != null) "추천 수 $lastMove · $lastScore" else "분석 대기", whiteAtBottom, prefsMode, classified.pieces)
                return
            }

            // Publish the pieces only after the board has passed FEN validation.
            sendAnalysis(null, "", "기물 인식 완료 · 분석 중", whiteAtBottom, prefsMode, classified.pieces)
            stage = "Stockfish 엔진 분석"
            val fish = stockfish ?: StockfishEngine(this).also {
                stockfish = it
                AppLogger.i("STOCKFISH", "Stockfish 엔진 객체 생성")
            }
            val result = fish.analyze(position.fen)
            lastFen = position.fen
            lastMove = result.bestMove
            lastScore = result.score
            sendAnalysis(result.bestMove, result.score, "추천 수 ${result.bestMove} · ${result.score}", whiteAtBottom, prefsMode, classified.pieces)
            AppLogger.i("STOCKFISH", "분석 완료 · bestMove=${result.bestMove} · score=${result.score} · 인식 기물=$occupied/64")
        } catch (t: Throwable) {
            AppLogger.e("PIPELINE", "체스 분석 실패 · 단계=$stage · 화면=${frame.width}×${frame.height} · 모드=${OverlayPrefs.mode(this)} · 자동모서리=${OverlayPrefs.autoCorners(this)}", t)
            val mode = OverlayPrefs.mode(this)
            if (stage == "FEN 및 현재 차례 계산" && !isCleanCapture &&
                SystemClock.elapsedRealtime() >= cleanCaptureRetryAfter
            ) {
                cleanCaptureRequested = true
                AppLogger.w("CAPTURE", "오버레이가 포함된 화면의 보드 검증 실패 · 다음 프레임에서 오버레이 없이 재인식")
                sendAnalysis(
                    null, "",
                    "기물 인식 보정 중 · 잠시 후 다시 분석합니다",
                    OverlayPrefs.lastWhiteAtBottom(this, mode), mode
                )
                return
            }
            if (isCleanCapture) {
                cleanCaptureRequested = false
                cleanCaptureRetryAfter = SystemClock.elapsedRealtime() + 5_000L
                AppLogger.w("CAPTURE", "깨끗한 화면에서도 보드 검증 실패 · 5초 후 재시도")
            }
            val message = when {
                t.message?.contains("Stockfish") == true ->
                    "Stockfish 엔진이 준비되지 않았습니다. README의 ARM64 엔진 빌드 단계를 확인하세요."
                else -> t.message ?: "알 수 없는 분석 오류"
            }
            sendAnalysis(null, "", message, OverlayPrefs.lastWhiteAtBottom(this, mode), mode)
        } finally {
            frame.recycle()
            busy = false
        }
    }

    private fun presetCorners(frame: Bitmap, mode: Int): List<ChessInferenceEngine.Point> {
        val w = frame.width.toFloat()
        val h = frame.height.toFloat()
        val top = OverlayPrefs.boardTop(this, mode) * h
        val side = min(w * OverlayPrefs.boardWidth(this), h - top)
        val left = (w - side) / 2f
        require(side >= 200f && top >= 0f && top + side <= h) {
            "저장된 체스판 위치가 현재 화면을 벗어났습니다. 설정에서 위치를 조정하세요."
        }
        return listOf(
            ChessInferenceEngine.Point(left, top),
            ChessInferenceEngine.Point(left + side, top),
            ChessInferenceEngine.Point(left + side, top + side),
            ChessInferenceEngine.Point(left, top + side)
        )
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes.first()
        val buffer: ByteBuffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val crop = image.cropRect
        val width = crop.width()
        val height = crop.height()
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val rowStart = (crop.top + y) * rowStride + crop.left * pixelStride
            for (x in 0 until width) {
                val i = rowStart + x * pixelStride
                val r = buffer.get(i).toInt() and 0xFF
                val g = buffer.get(i + 1).toInt() and 0xFF
                val b = buffer.get(i + 2).toInt() and 0xFF
                val a = if (pixelStride >= 4) buffer.get(i + 3).toInt() and 0xFF else 255
                pixels[y * width + x] = Color.argb(a, r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun displayMetrics(): DisplayMetrics {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val out = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(out)
        return out
    }

    private fun sendStatus(message: String) {
        val mode = OverlayPrefs.mode(this)
        sendAnalysis(null, "", message, OverlayPrefs.lastWhiteAtBottom(this, mode), mode)
    }

    private fun sendAnalysis(move: String?, score: String, status: String, whiteAtBottom: Boolean, mode: Int, pieces: List<String>? = null) {
        val intent = Intent(ChessSignals.ACTION_ANALYSIS).setPackage(packageName)
            .putExtra(ChessSignals.EXTRA_BESTMOVE, move)
            .putExtra(ChessSignals.EXTRA_SCORE, score)
            .putExtra(ChessSignals.EXTRA_STATUS, status)
            .putExtra(ChessSignals.EXTRA_WHITE_BOTTOM, whiteAtBottom)
            .putExtra(ChessSignals.EXTRA_MODE, mode)
        if (pieces != null && pieces.size == 64) intent.putStringArrayListExtra(ChessSignals.EXTRA_PIECES, ArrayList(pieces))
        sendBroadcast(intent)
    }

    private fun startCaptureForeground() {
        val channelId = "chess_screen_capture"
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(channelId, "Chess screen capture", NotificationManager.IMPORTANCE_LOW))
        }
        val notification: Notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, channelId)
                .setContentTitle("Chess.com Overlay AI is active")
                .setContentText("체스판 인식과 추천 수 분석이 실행 중입니다.")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .build()
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
                .setContentTitle("Chess.com Overlay AI is active")
                .setContentText("Screen capture is running")
                .setSmallIcon(android.R.drawable.ic_menu_camera).build()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIFICATION_ID, notification)
    }

    private fun releaseCapture(stopProjection: Boolean = true) {
        if (released) return
        released = true
        waitingForCleanFrame = false
        captureCleanFrame = false
        cleanCaptureRequested = false
        OverlayCaptureGate.setVisible(true) {}
        try { virtualDisplay?.release() } catch (_: Exception) { }
        virtualDisplay = null
        try { reader?.setOnImageAvailableListener(null, null) } catch (_: Exception) { }
        try { reader?.close() } catch (_: Exception) { }
        reader = null
        if (stopProjection) try { projection?.stop() } catch (_: Exception) { }
        projection = null
        try { inference?.close() } catch (_: Exception) { }
        inference = null
        try { stockfish?.close() } catch (_: Exception) { }
        stockfish = null
        worker?.quitSafely(); worker = null; handler = null
    }

    override fun onDestroy() {
        AppLogger.i("CAPTURE", "화면 분석 서비스 종료")
        releaseCapture()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        private const val NOTIFICATION_ID = 701
    }
}
