package com.grx.exclusive.app

import android.content.Context
import com.grx.exclusive.bsse.BSSEConfig
import com.grx.exclusive.overlay.SensitivityOverlayController

/**
 * Gerencia a lifecycle e configuração do controlador de sensibilidade.
 * Singleton que garante uma única instância do overlay por processo.
 */
object SensitivitySetup {

    @Volatile
    private var controller: SensitivityOverlayController? = null

    /** Configuração padrão usada ao criar o controlador. */
    private var defaultConfig: BSSEConfig = BSSEConfig.default()

    /** Contexto da aplicação, retido para recriação se necessário. */
    @Volatile
    private var appContext: Context? = null

    /**
     * Obtém ou cria o controlador de sensibilidade.
     * Se já existe, apenas atualiza a configuração.
     */
    fun getOrCreate(context: Context): SensitivityOverlayController {
        val ctx = context.applicationContext
        appContext = ctx

        synchronized(this) {
            val existing = controller
            if (existing != null) {
                // Atualiza a configuração existente
                existing.updateSensitivity(
                    defaultConfig.sensitivityX,
                    defaultConfig.sensitivityY
                )
                return existing
            }

            controller = SensitivityOverlayController(ctx).also { ctrl ->
                ctrl.updateSensitivity(
                    defaultConfig.sensitivityX,
                    defaultConfig.sensitivityY
                )
            }
            return controller!!
        }
    }

    /**
     * Obtém o controlador atual sem criá-lo.
     */
    fun getController(): SensitivityOverlayController? = controller

    /**
     * Obtém a configuração BSSE atual.
     */
    fun getCurrentConfig(): BSSEConfig = defaultConfig

    /**
     * Define a configuração padrão antes de criar o controlador.
     */
    fun setDefaultConfig(config: BSSEConfig) {
        defaultConfig = config
        appContext = null // Força recriação na próxima chamada
    }

    /**
     * Destroi completamente o controlador.
     */
    @Synchronized
    fun destroy() {
        controller?.destroy()
        controller = null
    }
}
