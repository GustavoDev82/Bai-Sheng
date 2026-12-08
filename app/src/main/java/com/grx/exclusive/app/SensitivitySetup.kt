package com.grx.exclusive.app

import android.webkit.WebView
import com.grx.exclusive.overlay.SensitivityOverlayController
import com.grx.exclusive.shizuku.ShizukuBridge

object SensitivitySetup {
    @Volatile private var controller: SensitivityOverlayController? = null

    fun attachToWebView(webView: WebView): SensitivityOverlayController {
        val ctrl = controller ?: SensitivityOverlayController(
            webView.context.applicationContext
        ).also { controller = it }
        webView.addJavascriptInterface(SensitivityJsBridge(ctrl), "Sensitivity")
        // Garante que o injetor de entrada esteja vinculado
        try { ShizukuBridge.bindInputInjector() } catch (_: Throwable) {}
        return ctrl
    }

    fun getController(): SensitivityOverlayController? = controller

    fun destroy() {
        controller?.destroy()
        controller = null
    }
}
