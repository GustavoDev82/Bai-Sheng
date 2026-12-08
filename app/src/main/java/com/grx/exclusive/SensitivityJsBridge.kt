package com.grx.exclusive.app

import android.webkit.JavascriptInterface
import com.grx.exclusive.overlay.SensitivityOverlayController

class SensitivityJsBridge(
    private val controller: SensitivityOverlayController
) {
    @JavascriptInterface
    fun setSensitivity(x: Float, y: Float) {
        controller.updateSensitivity(x, y)
    }

    @JavascriptInterface
    fun enableOverlay() { controller.enable() }

    @JavascriptInterface
    fun disableOverlay() { controller.disable() }
}
