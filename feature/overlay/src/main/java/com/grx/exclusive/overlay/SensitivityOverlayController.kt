package com.grx.exclusive.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.grx.exclusive.ipc.IInputInjector
import com.grx.exclusive.shizuku.ShizukuBridge

class SensitivityOverlayController(
    private val context: Context
) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var captureView: View? = null
    private val inputInjector: IInputInjector?
        get() = ShizukuBridge.getInputInjector()

    // Padrão baseado em emuladores (X=1.4, Y=1.7)
    var sensitivityX: Float = 1.4f
    var sensitivityY: Float = 1.7f

    // Estado do toque virtual (espaço lógico)
    private var lastLogX = 0f
    private var lastLogY = 0f
    private var virtualX = 0f
    private var virtualY = 0f
    private var virtualDownTime = 0L

    // Thread dedicada para evitar delay na UI principal
    private val injectionThread = HandlerThread("SensitivityInjector").apply { start() }
    private val injectionHandler = Handler(injectionThread.looper)

    @SuppressLint("ClickableViewAccessibility")
    fun enable(): Boolean {
        if (captureView != null) return true
        val injector = inputInjector ?: return false // Não ativa se o Shizuku não estiver pronto

        val logicalMetrics = context.resources.displayMetrics
        val logicalWidth = logicalMetrics.widthPixels
        val logicalHeight = logicalMetrics.heightPixels

        val params = WindowManager.LayoutParams(
            logicalWidth / 2,
            logicalHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
        }

        captureView = View(context).apply {
            setOnTouchListener { _, event ->
                // Processa fora da main thread
                injectionHandler.post { handleTouchEvent(event) }
                true
            }
        }

        return try {
            windowManager.addView(captureView, params)
            true
        } catch (e: Exception) {
            captureView = null
            false
        }
    }

    fun disable() {
        captureView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            captureView = null
        }
    }

    fun updateSensitivity(x: Float, y: Float) {
        sensitivityX = x.coerceAtLeast(0.1f)
        sensitivityY = y.coerceAtLeast(0.1f)
    }

    private fun handleTouchEvent(event: MotionEvent) {
        // Fail-Safe: Se o Shizuku cair no meio do uso, desativa o overlay e libera a tela
        val injector = inputInjector ?: run {
            disable() 
            return
        }

        val logicalMetrics = context.resources.displayMetrics
        val logicalWidth = logicalMetrics.widthPixels
        val logicalHeight = logicalMetrics.heightPixels

        // Obtém a resolução real (física) para calcular a escala
        val realMetrics = DisplayMetrics().also {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(it)
        }
        
        // Evita divisão por zero caso o sistema demore a retornar as métricas
        val scaleX = if (realMetrics.widthPixels > 0) logicalWidth.toFloat() / realMetrics.widthPixels else 1f
        val scaleY = if (realMetrics.heightPixels > 0) logicalHeight.toFloat() / realMetrics.heightPixels else 1f

        // Converte o toque físico (raw) para o espaço lógico
        val logX = event.rawX * scaleX
        val logY = event.rawY * scaleY

        try {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastLogX = logX
                    lastLogY = logY
                    virtualX = logX
                    virtualY = logY
                    virtualDownTime = SystemClock.uptimeMillis()

                    injector.injectTouch(
                        MotionEvent.ACTION_DOWN,
                        virtualX, virtualY,
                        virtualDownTime,
                        SystemClock.uptimeMillis()
                    )
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = logX - lastLogX
                    val deltaY = logY - lastLogY
                    lastLogX = logX
                    lastLogY = logY

                    // Aplica a sensibilidade em cima do delta lógico
                    virtualX = (virtualX + deltaX * sensitivityX)
                        .coerceIn(0f, logicalWidth.toFloat())
                    virtualY = (virtualY + deltaY * sensitivityY)
                        .coerceIn(0f, logicalHeight.toFloat())

                    // Reset de borda para permitir giros 360 graus infinitos
                    val atEdge = virtualX <= 1f || virtualX >= logicalWidth - 1f ||
                                virtualY <= 1f || virtualY >= logicalHeight - 1f

                    if (atEdge) {
                        injector.injectTouch(
                            MotionEvent.ACTION_UP,
                            virtualX, virtualY,
                            virtualDownTime,
                            SystemClock.uptimeMillis()
                        )
                        // Reposiciona o cursor virtual para o centro
                        virtualX = logicalWidth / 2f
                        virtualY = logicalHeight / 2f
                        virtualDownTime = SystemClock.uptimeMillis()
                        injector.injectTouch(
                            MotionEvent.ACTION_DOWN,
                            virtualX, virtualY,
                            virtualDownTime,
                            SystemClock.uptimeMillis()
                        )
                    } else {
                        injector.injectTouch(
                            MotionEvent.ACTION_MOVE,
                            virtualX, virtualY,
                            virtualDownTime,
                            SystemClock.uptimeMillis()
                        )
                    }
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    injector.injectTouch(
                        MotionEvent.ACTION_UP,
                        virtualX, virtualY,
                        virtualDownTime,
                        SystemClock.uptimeMillis()
                    )
                    virtualDownTime = 0L
                }
            }
        } catch (e: Exception) {
            // Qualquer erro de injeção (Binder morto, etc.) desativa o overlay por segurança
            disable()
        } finally {
            event.recycle()
        }
    }

    fun destroy() {
        disable()
        injectionThread.quitSafely()
    }
}
