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

        val right = (width - 1).toFloat()
        val bottom = (bestTop + side - 1).coerceAtMost(height - 1).toFloat()
        val points = listOf(
            ChessInferenceEngine.Point(0f, bestTop.toFloat()),
            ChessInferenceEngine.Point(right, bestTop.toFloat()),
            ChessInferenceEngine.Point(right, bottom),
            ChessInferenceEngine.Point(0f, bottom)
        )
        return Detection(points, (bestScore / 200f).coerceIn(0f, 1f), bestTop, side)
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
