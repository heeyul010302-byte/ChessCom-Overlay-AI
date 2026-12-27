package com.heeyul010302byte.chesscomoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Draws only a non-touchable recommendation layer over the original chessboard. */
class AnalysisOverlayView(context: Context) : View(context) {
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(88, 204, 2); style = Paint.Style.STROKE; strokeWidth = dp(5).toFloat(); strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x6658CC02; style = Paint.Style.STROKE; strokeWidth = dp(12).toFloat(); strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = dp(14).toFloat(); typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE81D4217.toInt() }
    private var bestMove: String? = null
    private var score: String = ""
    private var status: String = ""
    private var whiteAtBottom: Boolean = true

    fun update(move: String?, evaluation: String, message: String, bottom: Boolean) {
        bestMove = move?.takeIf { it.length >= 4 }
        score = evaluation
        status = message
        whiteAtBottom = bottom
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val move = bestMove ?: run {
            if (status.isNotBlank()) drawStatus(canvas, status)
            return
        }
        val mode = OverlayPrefs.mode(context)
        val top = OverlayPrefs.boardTop(context, mode) * height
        val side = min(width.toFloat() * OverlayPrefs.boardWidth(context), height.toFloat() - top).coerceAtLeast(1f)
        val left = (width - side) / 2f
        val start = squareCenter(move.substring(0, 2), whiteAtBottom, left, top, side) ?: return
        val end = squareCenter(move.substring(2, 4), whiteAtBottom, left, top, side) ?: return

        canvas.drawLine(start.first, start.second, end.first, end.second, glowPaint)
        canvas.drawLine(start.first, start.second, end.first, end.second, linePaint)
        canvas.drawCircle(start.first, start.second, dp(8).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDD58CC02.toInt() })
        drawArrowHead(canvas, start.first, start.second, end.first, end.second)
        val label = "$move  ${score}".trim()
        drawPill(canvas, label, left + dp(8), max(dp(30).toFloat(), top - dp(42).toFloat()))
    }

    private fun squareCenter(square: String, whiteAtBottom: Boolean, left: Float, top: Float, side: Float): Pair<Float, Float>? {
        if (square.length != 2 || square[0] !in 'a'..'h' || square[1] !in '1'..'8') return null
        val file = square[0] - 'a'
        val rank = square[1] - '1'
        val col = if (whiteAtBottom) file else 7 - file
        val row = if (whiteAtBottom) 7 - rank else rank
        val tile = side / 8f
        return Pair(left + (col + 0.5f) * tile, top + (row + 0.5f) * tile)
    }

    private fun drawArrowHead(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        val angle = atan2(y2 - y1, x2 - x1)
        val length = dp(24).toFloat()
        val spread = 0.58
        val path = Path().apply {
            moveTo(x2, y2)
            lineTo((x2 - length * cos(angle - spread)).toFloat(), (y2 - length * sin(angle - spread)).toFloat())
            lineTo((x2 - length * cos(angle + spread)).toFloat(), (y2 - length * sin(angle + spread)).toFloat())
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(88,204,2); style = Paint.Style.FILL })
    }

    private fun drawPill(canvas: Canvas, text: String, x: Float, baseline: Float) {
        textPaint.textSize = dp(14).toFloat()
        val width = textPaint.measureText(text) + dp(20)
        val height = dp(30).toFloat()
        val top = baseline - height
        canvas.drawRoundRect(x, top, x + width, baseline, dp(15).toFloat(), dp(15).toFloat(), pillPaint)
        canvas.drawText(text, x + dp(10), baseline - dp(9), textPaint)
    }

    private fun drawStatus(canvas: Canvas, message: String) {
        val short = if (message.length > 48) message.take(48) + "…" else message
        drawPill(canvas, short, dp(8).toFloat(), dp(44).toFloat())
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
