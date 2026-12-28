package com.heeyul010302byte.chesscomoverlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.security.MessageDigest
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * On-device port of the two inference paths in the user's original Python app.
 * Corner model: YOLO11n-Pose [1,17,18900], input [1,3,960,960].
 * Piece model: 64 RGB tiles, 48x48, NCHW float32 in [0,1].
 */
class ChessInferenceEngine(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val env = OrtEnvironment.getEnvironment()
    private val cornerSession: OrtSession
    private val pieceSession: OrtSession
    private val cornerInputName: String
    private val cornerOutputName: String
    private val pieceInputName: String
    private val pieceOutputName: String

    data class Point(val x: Float, val y: Float)
    data class CornerResult(val points: List<Point>, val detectorConfidence: Float, val keypointConfidence: Float)
    data class PieceResult(val pieces: List<String>, val confidence: List<Float>, val inferenceMs: Long)

    init {
        val cornerFile = copyAsset("models/chess_corner_detector.onnx", "chess_corner_detector.onnx")
        val pieceFile = copyAsset("models/piece_classifier_single.onnx", "piece_classifier_single.onnx")
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        cornerSession = env.createSession(cornerFile.absolutePath, options)
        pieceSession = env.createSession(pieceFile.absolutePath, options)
        cornerInputName = cornerSession.inputNames.firstOrNull() ?: error("모서리 모델 입력이 없습니다")
        cornerOutputName = cornerSession.outputNames.firstOrNull { name ->
            val info = cornerSession.outputInfo[name]?.info as? ai.onnxruntime.TensorInfo
            info?.shape?.contentEquals(longArrayOf(1, 17, 18900)) == true
        } ?: error("YOLO 출력 [1,17,18900]을 찾지 못했습니다")
        pieceInputName = pieceSession.inputNames.firstOrNull() ?: error("기물 모델 입력이 없습니다")
        pieceOutputName = pieceSession.outputNames.firstOrNull() ?: error("기물 모델 출력이 없습니다")

        val cornerIn = cornerSession.inputInfo[cornerInputName]?.info as? ai.onnxruntime.TensorInfo
            ?: error("모서리 모델 입력 형식 확인 실패")
        AppLogger.i("ONNX-CORNER", "입력 모델 shape=${cornerIn.shape.contentToString()}")
        require(cornerIn.shape.contentEquals(longArrayOf(1, 3, 960, 960))) {
            val message = "모서리 모델 입력 shape 불일치: ${cornerIn.shape.contentToString()} (필요: [1, 3, 960, 960])"
            AppLogger.e("ONNX-CORNER", message)
            message
        }
        val pieceIn = pieceSession.inputInfo[pieceInputName]?.info as? ai.onnxruntime.TensorInfo
            ?: error("기물 모델 입력 형식 확인 실패")
        val pieceShape = pieceIn.shape
        AppLogger.i("ONNX-PIECE", "입력 모델 shape=${pieceShape.contentToString()} · 실행 tensor=[64, 3, 48, 48]")
        // ONNX uses -1 for a dynamic batch dimension. The runtime tensor still contains 64 tiles.
        val pieceShapeIsSupported = pieceShape.size == 4 &&
            (pieceShape[0] == -1L || pieceShape[0] == 64L) &&
            pieceShape[1] == 3L && pieceShape[2] == 48L && pieceShape[3] == 48L
        require(pieceShapeIsSupported) {
            val message = "기물 모델 입력 shape 불일치: ${pieceShape.contentToString()} (허용: [-1 또는 64, 3, 48, 48])"
            AppLogger.e("ONNX-PIECE", message)
            message
        }
        val pieceOut = pieceSession.outputInfo[pieceOutputName]?.info as? ai.onnxruntime.TensorInfo
            ?: error("기물 모델 출력 형식 확인 실패")
        val pieceOutShape = pieceOut.shape
        AppLogger.i("ONNX-PIECE", "출력 모델 shape=${pieceOutShape.contentToString()}")
        val pieceOutputIsSupported = pieceOutShape.size == 2 &&
            (pieceOutShape[0] == -1L || pieceOutShape[0] == 64L) &&
            pieceOutShape[1] == 13L
        require(pieceOutputIsSupported) {
            val message = "기물 모델 출력 shape 불일치: ${pieceOutShape.contentToString()} (허용: [-1 또는 64, 13])"
            AppLogger.e("ONNX-PIECE", message)
            message
        }
    }

    /**
     * Keep the private model cache synchronized with the APK asset.
     *
     * Android app updates do not clear filesDir, so checking only whether the cached
     * file exists can leave an older ONNX model active forever. Compare SHA-256 hashes
     * and atomically replace the cache only when the packaged asset has changed.
     */
    private fun copyAsset(assetPath: String, targetName: String): File {
        val target = File(appContext.filesDir, "models/$targetName")
        check(target.parentFile?.mkdirs() == true || target.parentFile?.isDirectory == true) {
            "모델 캐시 폴더를 만들 수 없습니다: ${target.parent}"
        }

        fun sha256(file: File): ByteArray {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest()
        }

        val assetDigest = MessageDigest.getInstance("SHA-256")
        appContext.assets.open(assetPath).buffered().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                assetDigest.update(buffer, 0, count)
            }
        }
        val expectedHash = assetDigest.digest()
        val cacheIsCurrent = target.isFile && target.length() > 0L &&
            sha256(target).contentEquals(expectedHash)

        if (!cacheIsCurrent) {
            val temporary = File(target.parentFile, "${target.name}.tmp")
            if (temporary.exists()) temporary.delete()
            appContext.assets.open(assetPath).buffered().use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }

            if (target.exists() && !target.delete()) {
                temporary.delete()
                error("이전 모델 캐시를 교체할 수 없습니다: ${target.absolutePath}")
            }
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
            check(sha256(target).contentEquals(expectedHash)) {
                "모델 캐시 SHA-256 검증 실패: $assetPath"
            }
            val hashText = expectedHash.joinToString("") { "%02x".format(it.toInt() and 0xff) }
            AppLogger.i("ONNX-MODEL", "모델 캐시 갱신 및 SHA-256 검증 완료 · $assetPath · $hashText")
        } else {
            AppLogger.d("ONNX-MODEL", "최신 모델 캐시 재사용 · $assetPath")
        }
        return target
    }

    /** Run the original YOLO pose post-processing and preserve trained TL,TR,BR,BL keypoint order. */
    fun detectBoardCorners(screen: Bitmap): CornerResult? {
        val inputSize = 960
        val srcW = screen.width
        val srcH = screen.height
        if (srcW < 160 || srcH < 160) return null
        val gain = min(inputSize.toFloat() / srcW, inputSize.toFloat() / srcH)
        val resizedW = max(1, (srcW * gain).roundToInt())
        val resizedH = max(1, (srcH * gain).roundToInt())
        val padLeft = (inputSize - resizedW) / 2
        val padTop = (inputSize - resizedH) / 2
        val resized = Bitmap.createScaledBitmap(screen, resizedW, resizedH, true)
        val boxed = Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(boxed)
        canvas.drawColor(Color.rgb(114, 114, 114))
        canvas.drawBitmap(resized, padLeft.toFloat(), padTop.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        if (resized !== screen) resized.recycle()

        val pixels = IntArray(inputSize * inputSize)
        boxed.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
        boxed.recycle()
        val data = FloatArray(3 * inputSize * inputSize)
        val plane = inputSize * inputSize
        for (i in pixels.indices) {
            val px = pixels[i]
            data[i] = Color.red(px) / 255f
            data[plane + i] = Color.green(px) / 255f
            data[2 * plane + i] = Color.blue(px) / 255f
        }

        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, 960, 960))
        val prediction = try {
            cornerSession.run(mapOf(cornerInputName to tensor)).use { result ->
                val outputValue = result.get(cornerOutputName).orElse(null)
                    ?: error("모서리 모델 출력이 비어 있습니다: $cornerOutputName")
                val output = outputValue as? OnnxTensor
                    ?: error("모서리 모델 출력이 OnnxTensor가 아닙니다: ${outputValue.javaClass.name}")
                val fb = output.floatBuffer
                val flat = FloatArray(17 * 18900)
                fb.rewind(); fb.get(flat)
                flat
            }
        } catch (t: Throwable) {
            AppLogger.e("ONNX-CORNER", "모서리 모델 추론 실패 · tensor=[1, 3, 960, 960]", t)
            throw t
        } finally { tensor.close() }

        val candidates = ArrayList<Candidate>()
        val count = 18900
        for (i in 0 until count) {
            val score = prediction[4 * count + i]
            if (!score.isFinite() || score < 0.25f) continue
            val cx = prediction[i]
            val cy = prediction[count + i]
            val bw = prediction[2 * count + i]
            val bh = prediction[3 * count + i]
            if (!cx.isFinite() || !cy.isFinite() || bw <= 1f || bh <= 1f) continue
            val pts = ArrayList<Point>(4)
            val conf = FloatArray(4)
            var valid = true
            for (k in 0 until 4) {
                val base = (5 + k * 3) * count + i
                val x = prediction[base]
                val y = prediction[base + count]
                val c = prediction[base + 2 * count]
                if (!x.isFinite() || !y.isFinite() || !c.isFinite()) valid = false
                pts.add(Point(x, y)); conf[k] = c
            }
            if (valid) candidates.add(Candidate(cx, cy, bw, bh, score, pts, conf))
        }
        if (candidates.isEmpty()) return null

        val sorted = candidates.sortedByDescending { it.score }.take(500)
        val kept = ArrayList<Candidate>()
        for (candidate in sorted) {
            if (kept.none { iou(it, candidate) > 0.45f }) kept.add(candidate)
            if (kept.size >= 20) break
        }
        for (candidate in kept) {
            if (candidate.conf.any { it < 0.20f } || candidate.conf.average() < 0.35) continue
            val original = candidate.points.map { p ->
                if (p.x < padLeft - 3 || p.x > padLeft + resizedW - 1 + 3 ||
                    p.y < padTop - 3 || p.y > padTop + resizedH - 1 + 3) return@map Point(Float.NaN, Float.NaN)
                Point((p.x - padLeft) / gain, (p.y - padTop) / gain)
            }
            if (original.any { !it.x.isFinite() || !it.y.isFinite() }) continue
            if (original.any { it.x <= 1f || it.x >= srcW - 2f || it.y <= 1f || it.y >= srcH - 2f }) continue
            if (!validQuad(original, srcW, srcH)) continue
            return CornerResult(original, candidate.score, candidate.conf.average().toFloat())
        }
        return null
    }

    private data class Candidate(val cx: Float, val cy: Float, val w: Float, val h: Float,
                                 val score: Float, val points: List<Point>, val conf: FloatArray)
    private fun iou(a: Candidate, b: Candidate): Float {
        val ax1 = a.cx - a.w / 2f; val ay1 = a.cy - a.h / 2f
        val ax2 = a.cx + a.w / 2f; val ay2 = a.cy + a.h / 2f
        val bx1 = b.cx - b.w / 2f; val by1 = b.cy - b.h / 2f
        val bx2 = b.cx + b.w / 2f; val by2 = b.cy + b.h / 2f
        val iw = max(0f, min(ax2, bx2) - max(ax1, bx1))
        val ih = max(0f, min(ay2, by2) - max(ay1, by1))
        val inter = iw * ih
        return inter / max(1e-6f, a.w * a.h + b.w * b.h - inter)
    }

    private fun validQuad(p: List<Point>, width: Int, height: Int): Boolean {
        if (p.size != 4) return false
        var area2 = 0f
        for (i in 0..3) {
            val a = p[i]; val b = p[(i + 1) % 4]
            if (a.x < 0 || a.x >= width || a.y < 0 || a.y >= height) return false
            area2 += a.x * b.y - b.x * a.y
        }
        val area = abs(area2) / 2f
        if (area < width * height * 0.018f || area > width * height * 0.88f) return false
        var sign = 0f
        for (i in 0..3) {
            val a = p[i]; val b = p[(i + 1) % 4]; val c = p[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (abs(cross) < 1f) return false
            if (sign == 0f) sign = cross else if (sign * cross < 0) return false
        }
        val lengths = (0..3).map { i ->
            val a = p[i]; val b = p[(i + 1) % 4]
            kotlin.math.hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
        }
        if (lengths.min() < min(width, height) * 0.12f) return false
        val ratio = ((lengths[0] + lengths[2]) / 2f) / max(1f, (lengths[1] + lengths[3]) / 2f)
        if (ratio !in 0.62f..1.62f) return false
        return min(lengths[0], lengths[2]) / max(lengths[0], lengths[2]) >= 0.48f &&
            min(lengths[1], lengths[3]) / max(lengths[1], lengths[3]) >= 0.48f
    }

    /** Corners must be TL,TR,BR,BL in screen order. */
    fun classifyBoard(screen: Bitmap, corners: List<Point>): PieceResult {
        require(corners.size == 4) { "체스판 모서리 4개가 필요합니다." }
        val started = System.currentTimeMillis()
        val warped = perspectiveWarp(screen, corners, 384)
        val input = FloatArray(64 * 3 * 48 * 48)
        val tilePlane = 48 * 48
        val pixels = IntArray(384 * 384)
        warped.getPixels(pixels, 0, 384, 0, 0, 384, 384)
        warped.recycle()
        normalizeYellowHighlights(pixels)
        for (row in 0 until 8) for (col in 0 until 8) {
            val tile = row * 8 + col
            for (y in 0 until 48) for (x in 0 until 48) {
                val rgb = pixels[(row * 48 + y) * 384 + col * 48 + x]
                val at = tile * 3 * tilePlane + y * 48 + x
                input[at] = Color.red(rgb) / 255f
                input[at + tilePlane] = Color.green(rgb) / 255f
                input[at + 2 * tilePlane] = Color.blue(rgb) / 255f
            }
        }
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(64, 3, 48, 48))
        val logits = try {
            pieceSession.run(mapOf(pieceInputName to tensor)).use { result ->
                val outputValue = result.get(pieceOutputName).orElse(null)
                    ?: error("기물 모델 출력이 비어 있습니다: $pieceOutputName")
                val out = outputValue as? OnnxTensor
                    ?: error("기물 모델 출력이 OnnxTensor가 아닙니다: ${outputValue.javaClass.name}")
                val info = out.info as ai.onnxruntime.TensorInfo
                require(info.shape.contentEquals(longArrayOf(64, 13))) {
                    "기물 모델 출력 shape가 예상과 다릅니다: ${info.shape.contentToString()}"
                }
                val fb = out.floatBuffer
                val values = FloatArray(64 * 13)
                fb.rewind(); fb.get(values)
                values
            }
        } catch (t: Throwable) {
            val expected = (pieceSession.inputInfo[pieceInputName]?.info as? ai.onnxruntime.TensorInfo)?.shape
                ?.contentToString() ?: "확인 불가"
            AppLogger.e("ONNX-PIECE", "기물 모델 추론 실패 · 실제 tensor=[64, 3, 48, 48] · 모델 입력 shape=$expected", t)
            throw t
        } finally { tensor.close() }

        val classes = arrayOf("empty", "wP", "wN", "wB", "wR", "wQ", "wK", "bP", "bN", "bB", "bR", "bQ", "bK")
        val pieces = ArrayList<String>(64)
        val confidences = ArrayList<Float>(64)
        for (i in 0 until 64) {
            var maxLogit = Float.NEGATIVE_INFINITY
            var bestIndex = 0
            for (j in 0 until 13) {
                val value = logits[i * 13 + j]
                if (value > maxLogit) { maxLogit = value; bestIndex = j }
            }
            var sum = 0.0
            for (j in 0 until 13) sum += kotlin.math.exp((logits[i * 13 + j] - maxLogit).toDouble())
            val confidence = (1.0 / sum).toFloat()
            pieces.add(classes[bestIndex]); confidences.add(confidence)
        }

        // Keep the recognizer's raw decisions visible while collecting a Chess.com-specific
        // validation set. Do not silently convert low-confidence pieces to empty squares yet:
        // the rejection threshold must be calibrated against labelled Chess.com crops.
        val distribution = classes.mapNotNull { label ->
            val count = pieces.count { it == label }
            if (count == 0) null else "$label=$count"
        }.joinToString(" ")
        val lowConfidence = confidences.count { it < 0.55f }
        val weakest = confidences.indices.sortedBy { confidences[it] }.take(8).joinToString(",") { index ->
            "r${index / 8 + 1}c${index % 8 + 1}:${pieces[index]}=${"%.2f".format(java.util.Locale.US, confidences[index])}"
        }
        AppLogger.i(
            "ONNX-PIECE",
            "기물 분류 분포 · $distribution · 낮은 신뢰도(<0.55)=$lowConfidence/64 · 평균=${"%.2f".format(java.util.Locale.US, confidences.average())} · 최저=$weakest"
        )
        return PieceResult(pieces, confidences, System.currentTimeMillis() - started)
    }

    /**
     * Remove the yellow last-move overlay without recoloring the chess piece itself.
     *
     * The old implementation shifted every pixel in a highlighted tile. That also
     * changed the piece pixels, which could turn one piece into another class.
     * This version detects yellow background pixels individually and replaces only
     * those pixels with the normal checkerboard color estimated from nearby tiles
     * of the same parity.
     */
    private fun normalizeYellowHighlights(pixels: IntArray) {
        val tileMedians = Array(64) { FloatArray(3) }
        val yellowRatios = FloatArray(64)

        for (tile in 0 until 64) {
            val row = tile / 8
            val col = tile % 8
            val x0 = col * 48
            val y0 = row * 48
            val reds = ArrayList<Float>(48 * 20)
            val greens = ArrayList<Float>(48 * 20)
            val blues = ArrayList<Float>(48 * 20)
            var yellowCount = 0
            var sampleCount = 0

            // The outer ring is mostly square background and avoids most piece pixels.
            for (y in 3 until 45) for (x in 3 until 45) {
                if (x >= 7 && x < 41 && y >= 7 && y < 41) continue
                val color = pixels[(y0 + y) * 384 + x0 + x]
                val r = Color.red(color)
                val g = Color.green(color)
                val b = Color.blue(color)
                reds.add(r.toFloat())
                greens.add(g.toFloat())
                blues.add(b.toFloat())
                sampleCount++
                if (isYellowHighlightPixel(r, g, b)) yellowCount++
            }

            fun median(values: ArrayList<Float>): Float {
                values.sort()
                val mid = values.size / 2
                return if (values.size % 2 == 1) values[mid]
                else (values[mid - 1] + values[mid]) / 2f
            }
            tileMedians[tile][0] = median(reds)
            tileMedians[tile][1] = median(greens)
            tileMedians[tile][2] = median(blues)
            yellowRatios[tile] = yellowCount.toFloat() / sampleCount.coerceAtLeast(1)
        }

        var correctedTiles = 0
        var correctedPixels = 0
        for (tile in 0 until 64) {
            // Yellow is a background overlay, so it should cover a clear portion of
            // the outer ring. This avoids reacting to a few colored piece details.
            if (yellowRatios[tile] < 0.12f) continue

            val row = tile / 8
            val col = tile % 8
            val parity = (row + col) % 2
            val peers = (0 until 64).filter { idx ->
                ((idx / 8 + idx % 8) % 2) == parity && yellowRatios[idx] < 0.06f
            }.sortedBy { idx ->
                val dr = idx / 8 - row
                val dc = idx % 8 - col
                dr * dr + dc * dc
            }.take(8)
            if (peers.isEmpty()) continue

            val expected = FloatArray(3) { channel ->
                val values = peers.map { tileMedians[it][channel] }.sorted()
                val mid = values.size / 2
                if (values.size % 2 == 1) values[mid]
                else (values[mid - 1] + values[mid]) / 2f
            }

            val x0 = col * 48
            val y0 = row * 48
            var changedInTile = 0
            for (y in 0 until 48) for (x in 0 until 48) {
                val at = (y0 + y) * 384 + x0 + x
                val color = pixels[at]
                val r = Color.red(color)
                val g = Color.green(color)
                val b = Color.blue(color)

                // Only yellow/tinted background pixels are changed. Neutral gray,
                // white and dark piece pixels are intentionally left untouched.
                if (!isYellowHighlightPixel(r, g, b)) continue
                pixels[at] = Color.rgb(
                    expected[0].roundToInt().coerceIn(0, 255),
                    expected[1].roundToInt().coerceIn(0, 255),
                    expected[2].roundToInt().coerceIn(0, 255)
                )
                changedInTile++
            }
            if (changedInTile > 0) {
                correctedTiles++
                correctedPixels += changedInTile
            }
        }

        if (correctedTiles > 0) {
            AppLogger.d("YELLOW-FIX", "노란색 배경 보정: ${correctedTiles}칸, ${correctedPixels}픽셀 · 기물의 무채색 픽셀은 보존")
        }
    }

    /** Detects the pale yellow overlay used for the last-move square. */
    private fun isYellowHighlightPixel(r: Int, g: Int, b: Int): Boolean {
        return r >= 185 && g >= 150 && b >= 95 &&
            r - b >= 34 && g - b >= 22 && r >= g - 12
    }

    private fun medianSorted(values: FloatArray): Float {
        if (values.isEmpty()) return 0f
        val mid = values.size / 2
        return if (values.size % 2 == 1) values[mid] else (values[mid - 1] + values[mid]) / 2f
    }

    private fun perspectiveWarp(source: Bitmap, corners: List<Point>, size: Int): Bitmap {
        val src = source.copy(Bitmap.Config.ARGB_8888, false)
        val srcPixels = IntArray(src.width * src.height)
        src.getPixels(srcPixels, 0, src.width, 0, 0, src.width, src.height)
        src.recycle()
        val h = solveHomography(corners)
        val outPixels = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val u = x.toFloat() / (size - 1)
            val v = y.toFloat() / (size - 1)
            val den = 1f + h[6] * u + h[7] * v
            if (abs(den) < 1e-6f) continue
            val sx = (h[0] * u + h[1] * v + h[2]) / den
            val sy = (h[3] * u + h[4] * v + h[5]) / den
            outPixels[y * size + x] = bilinear(srcPixels, source.width, source.height, sx, sy)
        }
        return Bitmap.createBitmap(outPixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Homography maps unit-square coordinates (TL,TR,BR,BL) to source screen coordinates. */
    private fun solveHomography(p: List<Point>): FloatArray {
        val from = arrayOf(floatArrayOf(0f,0f), floatArrayOf(1f,0f), floatArrayOf(1f,1f), floatArrayOf(0f,1f))
        val a = Array(8) { FloatArray(9) }
        for (i in 0..3) {
            val x = from[i][0]; val y = from[i][1]; val u = p[i].x; val v = p[i].y
            a[i * 2] = floatArrayOf(x,y,1f,0f,0f,0f,-u*x,-u*y,u)
            a[i * 2 + 1] = floatArrayOf(0f,0f,0f,x,y,1f,-v*x,-v*y,v)
        }
        for (col in 0 until 8) {
            var pivot = col
            for (r in col + 1 until 8) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            if (abs(a[pivot][col]) < 1e-8f) error("체스판 원근 변환 계산 실패")
            val temp = a[col]; a[col] = a[pivot]; a[pivot] = temp
            val div = a[col][col]
            for (j in col..8) a[col][j] /= div
            for (r in 0 until 8) if (r != col) {
                val factor = a[r][col]
                for (j in col..8) a[r][j] -= factor * a[col][j]
            }
        }
        return FloatArray(8) { a[it][8] }
    }

    private fun bilinear(p: IntArray, w: Int, h: Int, x0: Float, y0: Float): Int {
        val x = x0.coerceIn(0f, (w - 1).toFloat()); val y = y0.coerceIn(0f, (h - 1).toFloat())
        val x1 = x.toInt(); val y1 = y.toInt(); val x2 = min(w - 1, x1 + 1); val y2 = min(h - 1, y1 + 1)
        val fx = x - x1; val fy = y - y1
        val c00 = p[y1*w+x1]; val c10 = p[y1*w+x2]; val c01 = p[y2*w+x1]; val c11 = p[y2*w+x2]
        fun channel(shift: Int): Int {
            val a = ((c00 shr shift) and 255) * (1-fx) + ((c10 shr shift) and 255) * fx
            val b = ((c01 shr shift) and 255) * (1-fx) + ((c11 shr shift) and 255) * fx
            return (a * (1-fy) + b * fy).roundToInt().coerceIn(0,255)
        }
        return Color.argb(255, channel(16), channel(8), channel(0))
    }

    override fun close() {
        try { cornerSession.close() } catch (_: Exception) {}
        try { pieceSession.close() } catch (_: Exception) {}
    }
}
