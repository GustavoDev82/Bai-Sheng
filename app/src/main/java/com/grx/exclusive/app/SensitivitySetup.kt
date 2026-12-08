package com.grx.exclusive.app

import android.content.Context
import com.grx.exclusive.overlay.SensitivityOverlayController
import com.grx.exclusive.shizuku.ShizukuBridge

object SensitivitySetup {
    @Volatile private var controller: SensitivityOverlayController? = null

    fun getOrCreate(context: Context): SensitivityOverlayController {
        return controller ?: SensitivityOverlayController(context.applicationContext).also {
            controller = it
            try { ShizukuBridge.bindInputInjector() } catch (_: Throwable) {}
        }
    }

    fun getController(): SensitivityOverlayController? = controller

    fun destroy() {
        controller?.destroy()
        controller = null
    }
}
