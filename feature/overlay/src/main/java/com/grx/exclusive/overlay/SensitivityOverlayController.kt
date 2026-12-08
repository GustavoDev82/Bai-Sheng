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

class SensitivityOverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var captureView: View? = null
    private val inputInjector: IInputInjector? get() = ShizukuBridge.getInputInjector()

    var sensitivityX: Float = 1.4f
    var sensitivityY: Float = 1.7f

    // Peso vertical (Heavy Y)
    private val HEAVY_Y_FACTOR = 0.65f 

    // Compensação de resolução
    private var compX = 1.0f
    private var compY = 1.0f
    private var logicalW = 0f
    private var logicalH = 0f

    private var lastRawX = 0f
    private var lastRawY = 0f
    private var virtualX = 0f
    private var virtualY = 0f
    private var virtualDownTime = 0L

    private val injectionThread = HandlerThread("SensitivityInjector").apply { start() }
    private val injectionHandler = Handler(injectionThread.looper)

    @SuppressLint("ClickableViewAccessibility")
    fun enable(): Boolean {
        if (captureView != null) return true
        if (inputInjector == null) return false 

        val metrics = context.resources.displayMetrics
        logicalW = metrics.widthPixels.toFloat()
        logicalH = metrics.heightPixels.toFloat()

        // Calcula a resolução em background para não dar delay
        updateResolutionMath(logicalW, logicalH)

        val params = WindowManager.LayoutParams(
            metrics.widthPixels / 2,
            metrics.heightPixels,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END }

        captureView = View(context).apply {
            setOnTouchListener { _, event ->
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

    private fun updateResolutionMath(currentW: Float, currentH: Float) {
        injectionHandler.post {
            try {
                val output = ShizukuBridge.execute("shell", "wm size")
                val match = Regex("Physical size: (\\d+)x(\\d+)").find(output)
                
                if (match != null) {
                    val nativeW = match.groupValues[1].toFloat()
                    val nativeH = match.groupValues[2].toFloat()
                    
                    // A MATEMÁTICA CORRIGIDA:
                    // Se nativa é 1080 e atual é 720, compX = 1.5 (fica mais rápido).
                    // Se nativa é 2400 e atual é 600, compY = 4.0 (fica extremamente rápido).
                    compX = if (nativeW > 0 && currentW > 0) (nativeW / currentW).coerceIn(0.5f, 5.0f) else 1.0f
                    compY = if (nativeH > 0 && currentH > 0) (nativeH / currentH).coerceIn(0.5f, 5.0f) else 1.0f
                }
            } catch (_: Exception) {}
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
        val injector = inputInjector ?: run { disable(); return }

        // Atualiza a matemática a cada novo toque para garantir que está na resolução certa
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            updateResolutionMath(logicalW, logicalH)
        }

        try {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // Lê o rawX direto (ele já está no espaço lógico do sistema)
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    virtualX = event.rawX
                    virtualY = event.rawY
                    virtualDownTime = SystemClock.uptimeMillis()
                    injector.injectTouch(MotionEvent.ACTION_DOWN, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                }

                MotionEvent.ACTION_MOVE -> {
                    // Pega o delta puro do movimento do dedo
                    val deltaX = event.rawX - lastRawX
                    val deltaY = event.rawY - lastRawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY

                    // AQUI ESTÁ A CORREÇÃO: Sem conversão dupla, aplicando o boost direto.
                    val finalSensX = sensitivityX * compX
                    val finalSensY = sensitivityY * compY * HEAVY_Y_FACTOR

                    virtualX = (virtualX + deltaX * finalSensX).coerceIn(0f, logicalW)
                    virtualY = (virtualY + deltaY * finalSensY).coerceIn(0f, logicalH)

                    // Se bater na borda, reseta pro centro (Giro 360º)
                    val atEdge = virtualX <= 1f || virtualX >= logicalW - 1f ||
                                virtualY <= 1f || virtualY >= logicalH - 1f

                    if (atEdge) {
                        injector.injectTouch(MotionEvent.ACTION_UP, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                        virtualX = logicalW / 2f
                        virtualY = logicalH / 2f
                        virtualDownTime = SystemClock.uptimeMillis()
                        injector.injectTouch(MotionEvent.ACTION_DOWN, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                    } else {
                        injector.injectTouch(MotionEvent.ACTION_MOVE, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    injector.injectTouch(MotionEvent.ACTION_UP, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                    virtualDownTime = 0L
                }
            }
        } catch (e: Exception) {
            disable() // Fail-Safe
        } finally {
            event.recycle()
        }
    }

    fun destroy() {
        disable()
        injectionThread.quitSafely()
    }
}
