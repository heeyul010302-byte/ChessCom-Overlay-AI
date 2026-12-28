package com.heeyul010302byte.chesscomoverlay

import android.graphics.Bitmap
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Detects the Chess.com mobile full-width board from its alternating green/beige tiles.
 * Samples near the four corners of every square, away from the piece artwork, and checks
 * both horizontal and vertical checkerboard alternation across all eight rows/columns.
 */
object ChessComBoardDetector {
    data class Detection(
        val points: List<ChessInferenceEngine.Point>,
        val score: Float,
        val top: Int,
        val size: Int
    )

    private val offsets = floatArrayOf(0.08f, 0.92f)
    private var pixelBuffer = IntArray(0)

    @Synchronized
    fun detect(bitmap: Bitmap): Detection? {
        val width = bitmap.width
        val height = bitmap.height
        if (width < 320 || height < width + 120) return null

        // This Chess.com mobile layout uses a square board spanning the full screen width.
        // Search vertically to tolerate device-resolution and browser-toolbar differences.
        val side = width
        val minTop = (height * 0.10f).toInt().coerceAtLeast(0)
        val maxTop = min((height * 0.72f).toInt(), height - side - 2)
        if (maxTop <= minTop) return null

        val required = width * height
        if (pixelBuffer.size < required) pixelBuffer = IntArray(required)
        val pixels = pixelBuffer
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val colors = IntArray(64)
        val samples = IntArray(4)
        val even = IntArray(4)
        val odd = IntArray(4)
        val channelScratch = IntArray(4)
        var bestTop = -1
        var bestScore = 0f

        for (top in minTop..maxTop) {
            for (row in 0 until 8) {
                for (col in 0 until 8) {
                    var sampleIndex = 0
                    for (oy in offsets) {
                        for (ox in offsets) {
                            val x = ((col + ox) * side / 8f).toInt().coerceIn(0, width - 1)
                            val y = (top + (row + oy) * side / 8f).toInt().coerceIn(0, height - 1)
                            samples[sampleIndex++] = pixels[y * width + x]
                        }
                    }
                    val r = medianChannel(samples, 16, channelScratch)
                    val g = medianChannel(samples, 8, channelScratch)
                    val b = medianChannel(samples, 0, channelScratch)
                    colors[row * 8 + col] = (r shl 16) or (g shl 8) or b
                }
            }

            var minRowContrast = Float.POSITIVE_INFINITY
            var minColumnContrast = Float.POSITIVE_INFINITY
            for (row in 0 until 8) {
                for (i in 0 until 4) {
                    even[i] = colors[row * 8 + i * 2]
                    odd[i] = colors[row * 8 + i * 2 + 1]
                }
                minRowContrast = min(minRowContrast, colorDistance(medianColor(even, channelScratch), medianColor(odd, channelScratch)))
            }
            for (col in 0 until 8) {
                for (i in 0 until 4) {
                    even[i] = colors[(i * 2) * 8 + col]
                    odd[i] = colors[(i * 2 + 1) * 8 + col]
                }
                minColumnContrast = min(minColumnContrast, colorDistance(medianColor(even, channelScratch), medianColor(odd, channelScratch)))
            }

            // A true board has strong alternation in every row AND every column.
            // The minimum rejects a partial-board match containing only seven complete rows.
            val score = min(minRowContrast, minColumnContrast)
            if (score > bestScore) {
                bestScore = score
                bestTop = top
            }
        }

        // Chess.com green/beige tile contrast is normally far above this threshold.
        if (bestTop < 0 || bestScore < 45f) return null

        // The checkerboard samples are taken 8% inside each square to avoid pieces.
        // That makes the coarse score plateau slightly above the true outer edge.
        // Refine the top edge against the alternating tile colours before cropping.
        val refinedTop = refineTop(pixels, width, height, bestTop, side)
        if (refinedTop != bestTop) {
            AppLogger.d(
                "CHESSCOM",
                "보드 상단 정밀 보정 · 후보=$bestTop · 실제=$refinedTop · 보정=${refinedTop - bestTop}px"
            )
        }

        val right = (width - 1).toFloat()
        val bottom = (refinedTop + side - 1).coerceAtMost(height - 1).toFloat()
        val points = listOf(
            ChessInferenceEngine.Point(0f, refinedTop.toFloat()),
            ChessInferenceEngine.Point(right, refinedTop.toFloat()),
            ChessInferenceEngine.Point(right, bottom),
            ChessInferenceEngine.Point(0f, bottom)
        )
        return Detection(points, (bestScore / 200f).coerceIn(0f, 1f), refinedTop, side)
    }

    /**
     * Finds the first real board row near the coarse candidate.
     * Expected tile colours are estimated from the 64 squares; the first scanline
     * with the alternating pattern across most of the screen is the real top edge.
     */
    private fun refineTop(
        pixels: IntArray,
        width: Int,
        height: Int,
        candidateTop: Int,
        side: Int
    ): Int {
        val reds = Array(2) { IntArray(32) }
        val greens = Array(2) { IntArray(32) }
        val blues = Array(2) { IntArray(32) }
        val counts = IntArray(2)
        val samples = IntArray(4)
        val scratch = IntArray(4)

        for (row in 0 until 8) {
            for (col in 0 until 8) {
                var sampleIndex = 0
                for (oy in offsets) {
                    for (ox in offsets) {
                        val x = ((col + ox) * side / 8f).toInt().coerceIn(0, width - 1)
                        val y = (candidateTop + (row + oy) * side / 8f).toInt().coerceIn(0, height - 1)
                        samples[sampleIndex++] = pixels[y * width + x]
                    }
                }
                val parity = (row + col) and 1
                val index = counts[parity]++
                reds[parity][index] = medianChannel(samples, 16, scratch)
                greens[parity][index] = medianChannel(samples, 8, scratch)
                blues[parity][index] = medianChannel(samples, 0, scratch)
            }
        }

        val palette = IntArray(2)
        for (parity in 0..1) {
            reds[parity].sort()
            greens[parity].sort()
            blues[parity].sort()
            val r = (reds[parity][15] + reds[parity][16]) / 2
            val g = (greens[parity][15] + greens[parity][16]) / 2
            val b = (blues[parity][15] + blues[parity][16]) / 2
            palette[parity] = (r shl 16) or (g shl 8) or b
        }
        if (colorDistance(palette[0], palette[1]) < 45f) return candidateTop

        val radius = (side * 0.025f).toInt().coerceAtLeast(6)
        val start = (candidateTop - radius).coerceAtLeast(0)
        val end = (candidateTop + radius).coerceAtMost(height - 1)
        val stride = (width / 360).coerceAtLeast(1)
        for (y in start..end) {
            var matches = 0
            var total = 0
            var x = 0
            while (x < width) {
                val col = (x * 8 / side).coerceIn(0, 7)
                val pixel = pixels[y * width + x] and 0x00FFFFFF
                if (colorDistance(pixel, palette[col and 1]) <= 48f) matches++
                total++
                x += stride
            }
            if (total > 0 && matches.toFloat() / total >= 0.55f) return y
        }
        return candidateTop
    }

    private fun medianChannel(colors: IntArray, shift: Int, scratch: IntArray): Int {
        for (i in 0 until 4) scratch[i] = (colors[i] shr shift) and 0xFF
        scratch.sort()
        return (scratch[1] + scratch[2]) / 2
    }

    private fun medianColor(colors: IntArray, scratch: IntArray): Int {
        val r = medianChannel(colors, 16, scratch)
        val g = medianChannel(colors, 8, scratch)
        val b = medianChannel(colors, 0, scratch)
        return (r shl 16) or (g shl 8) or b
    }

    private fun colorDistance(a: Int, b: Int): Float {
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return sqrt((dr * dr + dg * dg + db * db).toFloat())
    }
}
