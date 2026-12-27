package com.heeyul010302byte.chesscomoverlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Small, non-touchable preview of the recognized board and the engine's best move. */
class MiniChessboardView(context: Context) : View(context) {
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF21B4218.toInt() }
    private val panelStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6658CC02; style = Paint.Style.STROKE; strokeWidth = dp(1f) }
    private val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8EEF0.toInt() }
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF819A92.toInt() }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2FFE9.toInt(); textSize = dp(10).toFloat(); typeface = android.graphics.Typeface.DEFAULT_BOLD }
    private val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE4F5DF.toInt(); textSize = dp(9).toFloat(); typeface = android.graphics.Typeface.DEFAULT_BOLD }
    private val piecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD) }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF58CC02.toInt(); style = Paint.Style.STROKE; strokeWidth = dp(2.3f); strokeCap = Paint.Cap.ROUND }
    private val arrowGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6658CC02; style = Paint.Style.STROKE; strokeWidth = dp(6f); strokeCap = Paint.Cap.ROUND }
    private var pieces: List<String>? = null
    private var bestMove: String? = null
    private var score: String = ""
    private var message: String = "인식 대기 중"
    private var whiteAtBottom = true

    fun update(newPieces: List<String>?, move: String?, evaluation: String, status: String, bottom: Boolean) {
        if (newPieces != null && newPieces.size == 64) pieces = newPieces.toList()
        bestMove = move?.takeIf { it.length >= 4 && it[0] in 'a'..'h' && it[1] in '1'..'8' && it[2] in 'a'..'h' && it[3] in '1'..'8' }
        score = evaluation
        message = status
        whiteAtBottom = bottom
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        canvas.drawRoundRect(RectF(0f, 0f, w, h), dp(15).toFloat(), dp(15).toFloat(), panel)
        canvas.drawRoundRect(RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), dp(15).toFloat(), dp(15).toFloat(), panelStroke)
        canvas.drawText("LIVE BOARD", dp(9).toFloat(), dp(15).toFloat(), titlePaint)
        val side = minOf(w - dp(16), h - dp(42)).coerceAtLeast(dp(80).toFloat())
        val left = (w - side) / 2f
        val top = dp(22).toFloat()
        val tile = side / 8f
        val board = pieces
        for (row in 0..7) for (col in 0..7) {
            val x = left + col * tile; val y = top + row * tile
            canvas.drawRect(x, y, x + tile, y + tile, if ((row + col) % 2 == 0) light else dark)
            val label = board?.get(row * 8 + col) ?: "empty"
            val glyph = when (label) {
                "wK" -> "♔"; "wQ" -> "♕"; "wR" -> "♖"; "wB" -> "♗"; "wN" -> "♘"; "wP" -> "♙"
                "bK" -> "♚"; "bQ" -> "♛"; "bR" -> "♜"; "bB" -> "♝"; "bN" -> "♞"; "bP" -> "♟"
                else -> ""
            }
            if (glyph.isNotEmpty()) {
                piecePaint.textSize = tile * 0.78f
                val fillColor = if (label.startsWith("w")) 0xFFFFFEF5.toInt() else 0xFF171B22.toInt()
                val outlineColor = if (label.startsWith("w")) 0xFF252525.toInt() else 0xFFECECEC.toInt()
                piecePaint.style = Paint.Style.STROKE
                piecePaint.strokeWidth = dp(0.8f)
                piecePaint.color = outlineColor
                val fm = piecePaint.fontMetrics
                val baseline = y + tile / 2f - (fm.ascent + fm.descent) / 2f
                canvas.drawText(glyph, x + tile / 2f, baseline, piecePaint)
                piecePaint.style = Paint.Style.FILL
                piecePaint.color = fillColor
                canvas.drawText(glyph, x + tile / 2f, baseline, piecePaint)
            }
        }
        drawMove(canvas, left, top, side)
        val moveText = bestMove?.let { "추천 ${it.uppercase()}" + if (score.isNotBlank()) "  $score" else "" }
            ?: if (board == null) "기물 인식 대기" else "수 분석 대기"
        canvas.drawText(moveText.take(26), dp(8).toFloat(), h - dp(7).toFloat(), infoPaint)
    }

    private fun drawMove(canvas: Canvas, left: Float, top: Float, side: Float) {
        val move = bestMove ?: return
        val start = center(move.substring(0, 2), left, top, side) ?: return
        val end = center(move.substring(2, 4), left, top, side) ?: return
        canvas.drawLine(start.first, start.second, end.first, end.second, arrowGlow)
        canvas.drawLine(start.first, start.second, end.first, end.second, arrowPaint)
        val angle = atan2(end.second - start.second, end.first - start.first)
        val len = dp(9).toFloat()
        val path = Path().apply {
            moveTo(end.first, end.second)
            lineTo(end.first - len * cos(angle - 0.55f), end.second - len * sin(angle - 0.55f))
            lineTo(end.first - len * cos(angle + 0.55f), end.second - len * sin(angle + 0.55f))
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF58CC02.toInt(); style = Paint.Style.FILL }
        canvas.drawPath(path, fill)
    }

    private fun center(square: String, left: Float, top: Float, side: Float): Pair<Float, Float>? {
        if (square.length != 2) return null
        val file = square[0] - 'a'; val rank = square[1] - '1'
        val col = if (whiteAtBottom) file else 7 - file
        val row = if (whiteAtBottom) 7 - rank else rank
        val tile = side / 8f
        return Pair(left + (col + 0.5f) * tile, top + (row + 0.5f) * tile)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float) = value * resources.displayMetrics.density
}
