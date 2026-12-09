package com.grx.exclusive.app

import android.content.Context
import com.grx.exclusive.overlay.SensitivityOverlayController

object SensitivitySetup {
    @Volatile
    private var controller: SensitivityOverlayController? = null

    @Synchronized
    fun getOrCreate(context: Context): SensitivityOverlayController {
        return controller ?: SensitivityOverlayController(
            context.applicationContext
        ).also {
            controller = it
        }
    }

    fun getController(): SensitivityOverlayController? = controller

    @Synchronized
    fun destroy() {
        controller?.destroy()
        controller = null
    }
}
