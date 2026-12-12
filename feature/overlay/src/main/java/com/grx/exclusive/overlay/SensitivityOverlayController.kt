package com.grx.exclusive.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.grx.exclusive.bsse.BSSEConfig
import com.grx.exclusive.bsse.BSSEEngine
import com.grx.exclusive.bsse.BSSEInput
import com.grx.exclusive.shizuku.ShizukuBridge
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/**
 * Controlador da bolha de sensibilidade.
 *
 * Quando ativada, processa os deltas de toque através do motor BSSE
 * e injeta eventos corrigidos via Shizuku [IInputInjector].
 */
class SensitivityOverlayController(
    private val context: Context
) {
    private val appContext = context.applicationContext
    private val windowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var bubble: TextView? = null

    @Volatile
    var sensitivityX: Float = 1.4f
        private set

    @Volatile
    var sensitivityY: Float = 1.7f
        private set

    /** Configuração completa do motor BSSE. */
    private var bsseConfig: BSSEConfig = BSSEConfig.default()

    /** Motor BSSE recriado quando a configuração muda. */
    private var bsseEngine: BSSEEngine = BSSEEngine(bsseConfig)

    /** Se a bolha está ativa (overlay visível e injetor funcionando). */
    @Volatile
    var isActive: Boolean = false
        private set

    private fun dp(value: Int): Int {
        return (value * appContext.resources.displayMetrics.density).toInt()
    }

    /**
     * Ativa o overlay. Retorna true se conseguiu criar a bolha.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun enable(): Boolean {
        if (bubble != null) return true
        if (!Settings.canDrawOverlays(appContext)) return false

        // Garante que o Shizuku esteja conectado para injeção
        if (!ShizukuBridge.isConnected()) {
            return false
        }

        // Reconecta o injetor se necessário
        ShizukuBridge.bindInputInjector()

        if (Looper.myLooper() == Looper.getMainLooper()) {
            return createBubble()
        }

        val task = FutureTask<Boolean> { createBubble() }
        mainHandler.post(task)

        return try {
            task.get(3, TimeUnit.SECONDS)
        } catch (_: Exception) {
            task.cancel(false)
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubble(): Boolean {
        if (bubble != null) return true
        if (!Settings.canDrawOverlays(appContext)) return false

        val size = dp(54)

        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(16)
            y = dp(240)
        }

        val view = TextView(appContext).apply {
            text = "BS"
            textSize = 15f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
            isClickable = true
            elevation = dp(8).toFloat()

            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(android.graphics.Color.rgb(25, 91, 190))
                setStroke(dp(2), android.graphics.Color.WHITE)
            }

            // Estado do touch
            var downRawX = 0f
            var downRawY = 0f
            var startX = 0
            var startY = 0
            var isDragging = false

            setOnTouchListener { touchedView, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startX = params.x
                        startY = params.y
                        isDragging = false
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = event.rawX - downRawX
                        val deltaY = event.rawY - downRawY

                        // Se o movimento for grande (> 5px), é drag, não touch
                        if (kotlin.math.abs(deltaX) > 5 || kotlin.math.abs(deltaY) > 5) {
                            isDragging = true
                        }

                        // Drag: move a bolha
                        val metrics = appContext.resources.displayMetrics
                        val maxX = (metrics.widthPixels - size).coerceAtLeast(0)
                        val maxY = (metrics.heightPixels - size).coerceAtLeast(0)

                        params.x = (startX - deltaX.toInt()).coerceIn(0, maxX)
                        params.y = (startY + deltaY.toInt()).coerceIn(0, maxY)

                        try {
                            windowManager.updateViewLayout(touchedView, params)
                        } catch (_: Exception) {
                            return@setOnTouchListener false
                        }

                        // Se NÃO estiver arrastando, injeta o toque compensado pelo BSSE
                        if (!isDragging) {
                            injectCompensatedTouch(deltaX, deltaY, event.downTime, event.eventTime)
                        }

                        true
                    }

                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        // Reset estado após soltar
                        isDragging = false
                        bsseEngine.resetGesture()
                        true
                    }

                    else -> true
                }
            }
        }

        return try {
            windowManager.addView(view, params)
            bubble = view
            isActive = true
            true
        } catch (_: Exception) {
            bubble = null
            isActive = false
            false
        }
    }

    /**
     * Processa o delta de toque através do motor BSSE e injeta no sistema.
     */
    private fun injectCompensatedTouch(
        deltaX: Float,
        deltaY: Float,
        downTime: Long,
        eventTime: Long
    ) {
        val injector = ShizukuBridge.getInputInjector() ?: return

        // Cria input BSSE com os deltas brutos
        val bsseInput = BSSEInput(
            deltaInputUnitsX = deltaX.toDouble(),
            deltaInputUnitsY = deltaY.toDouble()
        )

        // Processa através do motor BSSE
        val output = bsseEngine.process(bsseInput)

        // Injeta cada eixo separadamente como evento de toque
        try {
            injector.injectTouch(
                MotionEvent.ACTION_DOWN.value,
                output.x.distanceMillimeters.toFloat(),
                output.y.distanceMillimeters.toFloat(),
                downTime,
                eventTime
            )
            injector.injectTouch(
                MotionEvent.ACTION_MOVE.value,
                output.x.distanceMillimeters.toFloat(),
                output.y.distanceMillimeters.toFloat(),
                downTime,
                eventTime
            )
            injector.injectTouch(
                MotionEvent.ACTION_UP.value,
                output.x.distanceMillimeters.toFloat(),
                output.y.distanceMillimeters.toFloat(),
                downTime,
                eventTime
            )
        } catch (e: Exception) {
            // Falha na injeção — ignora silenciosamente para não travar o touch
        }
    }

    /**
     * Desativa o overlay e remove a bolha.
     */
    fun disable() {
        val removeBubble = Runnable {
            val current = bubble
            bubble = null

            if (current != null) {
                try {
                    windowManager.removeView(current)
                } catch (_: Exception) {
                }
            }

            isActive = false
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            removeBubble.run()
        } else {
            mainHandler.post(removeBubble)
        }
    }

    /**
     * Atualiza a sensibilidade X/Y e reconstrói o engine.
     */
    fun updateSensitivity(x: Float, y: Float) {
        if (x.isFinite()) sensitivityX = x.coerceAtLeast(0.1f)
        if (y.isFinite()) sensitivityY = y.coerceAtLeast(0.1f)

        bsseConfig = BSSEConfig(
            virtualCpi = bsseConfig.virtualCpi,
            targetCm360 = bsseConfig.targetCm360,
            sensitivityX = sensitivityX,
            sensitivityY = sensitivityY
        )
        bsseEngine = BSSEEngine(bsseConfig)
    }

    /**
     * Obtém a configuração atual do BSSE.
     */
    fun getBsseConfig(): BSSEConfig = bsseConfig

    /**
     * Destroi completamente o controlador.
     */
    fun destroy() {
        disable()
    }
}
