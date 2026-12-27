package com.heeyul010302byte.chesscomoverlay

import android.content.Context

object OverlayPrefs {
    const val MODE_AI = 0
    const val MODE_HUMAN = 1
    private const val FILE = "chesscom_overlay"
    private const val KEY_MODE = "mode"
    private const val KEY_GUIDE = "guide"
    private const val KEY_MINI_BOARD = "mini_board"
    private const val KEY_AI_TOP = "ai_top"
    private const val KEY_HUMAN_TOP = "human_top"
    private const val KEY_AUTO_CORNERS = "auto_corners"
    private const val KEY_BOARD_WIDTH = "board_width"
    private const val KEY_TURN_MODE = "turn_mode"
    private const val KEY_WHITE_BOTTOM = "white_bottom"
    private const val KEY_BOARD_ORIENTATION = "board_orientation"
    private const val KEY_LAST_WHITE_BOTTOM = "last_white_bottom"

    const val ORIENTATION_AUTO = "auto"
    const val ORIENTATION_WHITE_BOTTOM = "white_bottom"
    const val ORIENTATION_BLACK_BOTTOM = "black_bottom"
    const val BOARD_HEIGHT = 0.464f // legacy preview ratio; live geometry uses board width so the board stays square

    fun mode(context: Context) = prefs(context).getInt(KEY_MODE, MODE_AI)
    fun setMode(context: Context, mode: Int) = prefs(context).edit().putInt(KEY_MODE, mode).apply()
    fun guide(context: Context) = prefs(context).getBoolean(KEY_GUIDE, false)
    fun setGuide(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_GUIDE, enabled).apply()
    fun miniBoard(context: Context) = prefs(context).getBoolean(KEY_MINI_BOARD, false)
    fun setMiniBoard(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_MINI_BOARD, enabled).apply()

    fun autoCorners(context: Context) = prefs(context).getBoolean(KEY_AUTO_CORNERS, false)
    fun setAutoCorners(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_AUTO_CORNERS, enabled).apply()
    fun boardWidth(context: Context) = prefs(context).getFloat(KEY_BOARD_WIDTH, 1.0f).coerceIn(0.75f, 1.0f)
    fun setBoardWidth(context: Context, value: Float) = prefs(context).edit().putFloat(KEY_BOARD_WIDTH, value.coerceIn(0.75f, 1.0f)).apply()

    // Measured from the two supplied 709x1536 screenshots; normalized to screen height.
    fun boardTop(context: Context, mode: Int): Float = if (mode == MODE_AI) {
        prefs(context).getFloat(KEY_AI_TOP, 0.236f)
    } else {
        prefs(context).getFloat(KEY_HUMAN_TOP, 0.236f)
    }

    fun setBoardTop(context: Context, mode: Int, value: Float) {
        val key = if (mode == MODE_AI) KEY_AI_TOP else KEY_HUMAN_TOP
        prefs(context).edit().putFloat(key, value.coerceIn(0.10f, 0.70f)).apply()
    }

    /**
     * Board position preset (AI/Human) and board orientation are independent settings.
     * The old mode-based value is retained only as a fallback for older saved settings.
     */
    fun whiteAtBottom(context: Context) = prefs(context).getBoolean(KEY_WHITE_BOTTOM, true)
    fun setWhiteAtBottom(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_WHITE_BOTTOM, value).apply()

    fun boardOrientation(context: Context) = prefs(context).getString(KEY_BOARD_ORIENTATION, ORIENTATION_AUTO)
        ?.takeIf { it in setOf(ORIENTATION_AUTO, ORIENTATION_WHITE_BOTTOM, ORIENTATION_BLACK_BOTTOM) }
        ?: ORIENTATION_AUTO

    fun setBoardOrientation(context: Context, value: String) {
        val safe = value.takeIf { it in setOf(ORIENTATION_AUTO, ORIENTATION_WHITE_BOTTOM, ORIENTATION_BLACK_BOTTOM) }
            ?: ORIENTATION_AUTO
        val editor = prefs(context).edit().putString(KEY_BOARD_ORIENTATION, safe)
        if (safe == ORIENTATION_WHITE_BOTTOM) editor.putBoolean(KEY_LAST_WHITE_BOTTOM, true)
        if (safe == ORIENTATION_BLACK_BOTTOM) editor.putBoolean(KEY_LAST_WHITE_BOTTOM, false)
        editor.apply()
    }

    fun lastWhiteAtBottom(context: Context, mode: Int): Boolean = when (boardOrientation(context)) {
        ORIENTATION_WHITE_BOTTOM -> true
        ORIENTATION_BLACK_BOTTOM -> false
        else -> prefs(context).getBoolean(KEY_LAST_WHITE_BOTTOM, whiteAtBottom(context))
    }

    /** Resolve auto orientation from the colors occupying the lower four screen ranks. */
    fun resolveWhiteAtBottom(context: Context, pieces: List<String>, mode: Int): Boolean {
        val resolved = when (boardOrientation(context)) {
            ORIENTATION_WHITE_BOTTOM -> true
            ORIENTATION_BLACK_BOTTOM -> false
            else -> ChessFen.inferWhiteAtBottom(pieces, lastWhiteAtBottom(context, mode))
        }
        prefs(context).edit().putBoolean(KEY_LAST_WHITE_BOTTOM, resolved).apply()
        return resolved
    }

    fun orientationLabel(context: Context, mode: Int): String = when (boardOrientation(context)) {
        ORIENTATION_WHITE_BOTTOM -> "백 아래쪽"
        ORIENTATION_BLACK_BOTTOM -> "흑 아래쪽"
        else -> "자동 판단 · ${if (lastWhiteAtBottom(context, mode)) "백 아래쪽" else "흑 아래쪽"}"
    }

    fun turnMode(context: Context) = prefs(context).getString(KEY_TURN_MODE, "auto") ?: "auto"
    fun setTurnMode(context: Context, value: String) = prefs(context).edit()
        .putString(KEY_TURN_MODE, value.takeIf { it in setOf("auto", "w", "b") } ?: "auto").apply()
    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
