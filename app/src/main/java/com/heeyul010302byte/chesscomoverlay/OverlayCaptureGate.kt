package com.heeyul010302byte.chesscomoverlay

/**
 * Coordinates brief overlay visibility changes with the MediaProjection capture service.
 * App overlays are hidden only while a clean frame is being acquired, then restored
 * immediately after the bitmap has been copied out of ImageReader.
 */
object OverlayCaptureGate {
    @Volatile private var visibilityController: ((Boolean, () -> Unit) -> Unit)? = null

    fun attach(controller: (Boolean, () -> Unit) -> Unit) {
        visibilityController = controller
    }

    fun detach() {
        visibilityController = null
    }

    fun setVisible(visible: Boolean, completed: () -> Unit = {}) {
        val controller = visibilityController
        if (controller == null) {
            completed()
        } else {
            controller(visible, completed)
        }
    }
}
