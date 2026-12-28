package com.heeyul010302byte.chesscomoverlay

import android.content.Context
import android.graphics.RectF
import android.util.DisplayMetrics
import android.view.View
import android.view.WindowManager
import kotlin.math.min

/**
 * Convert board coordinates measured on the full captured display into coordinates
 * local to a TYPE_APPLICATION_OVERLAY view. Overlay windows can begin below a system
 * inset while MediaProjection frames always use the real-display origin (0, 0).
 */
object BoardScreenGeometry {
    fun rectInView(view: View, context: Context, mode: Int): RectF {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)

        val screenWidth = metrics.widthPixels.toFloat()
        val screenHeight = metrics.heightPixels.toFloat()
        val screenTop = OverlayPrefs.boardTop(context, mode) * screenHeight
        val side = min(
            screenWidth * OverlayPrefs.boardWidth(context),
            screenHeight - screenTop
        ).coerceAtLeast(1f)
        val screenLeft = (screenWidth - side) / 2f

        val origin = IntArray(2)
        view.getLocationOnScreen(origin)
        return RectF(
            screenLeft - origin[0],
            screenTop - origin[1],
            screenLeft + side - origin[0],
            screenTop + side - origin[1]
        )
    }
}
