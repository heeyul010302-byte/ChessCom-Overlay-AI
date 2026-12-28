package com.heeyul010302byte.chesscomoverlay

/**
 * Allows the capture service to briefly hide app overlays only when normal-frame
 * board validation fails and a clean fallback frame is required.
 *
 * Normal refreshes never call setVisible(false), so the bubble, guide, mini board
 * and recommendation overlay remain stable during routine analysis.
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
