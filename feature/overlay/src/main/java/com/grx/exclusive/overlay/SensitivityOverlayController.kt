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

    private val HEAVY_Y_FACTOR = 0.65f 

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
                // Lê tanto "Physical size" quanto "Override size" para garantir
                val physMatch = Regex("Physical size: (\\d+)x(\\d+)").find(output)
                val overMatch = Regex("Override size: (\\d+)x(\\d+)").find(output)
                
                if (physMatch != null) {
                    val nativeW = physMatch.groupValues[1].toFloat()
                    val nativeH = physMatch.groupValues[2].toFloat()
                    
                    // Se houver Override size (resolução mudada), usa ela. Senão, usa a lógica atual.
                    val activeW = overMatch?.groupValues?.get(1)?.toFloatOrNull() ?: currentW
                    val activeH = overMatch?.groupValues?.get(2)?.toFloatOrNull() ?: currentH

                    // Matemática Corrigida (Boost forte para resoluções menores)
                    compX = if (nativeW > 0 && activeW > 0) (nativeW / activeW).coerceIn(0.5f, 6.0f) else 1.0f
                    compY = if (nativeH > 0 && activeH > 0) (nativeH / activeH).coerceIn(0.5f, 6.0f) else 1.0f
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

        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // Recalcula ao tocar na tela para garantir
            updateResolutionMath(logicalW, logicalH)
        }

        try {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    virtualX = event.rawX
                    virtualY = event.rawY
                    virtualDownTime = SystemClock.uptimeMillis()
                    injector.injectTouch(MotionEvent.ACTION_DOWN, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = event.rawX - lastRawX
                    val deltaY = event.rawY - lastRawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY

                    // Aplica a sensibilidade base * compensação
                    val finalSensX = sensitivityX * compX
                    val finalSensY = sensitivityY * compY * HEAVY_Y_FACTOR

                    virtualX = (virtualX + deltaX * finalSensX).coerceIn(0f, logicalW)
                    virtualY = (virtualY + deltaY * finalSensY).coerceIn(0f, logicalH)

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
