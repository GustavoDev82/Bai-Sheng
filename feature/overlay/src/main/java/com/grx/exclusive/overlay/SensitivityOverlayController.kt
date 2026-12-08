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
import kotlin.math.abs

class SensitivityOverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var captureView: View? = null
    private val inputInjector: IInputInjector? get() = ShizukuBridge.getInputInjector()

    var sensitivityX: Float = 1.4f
    var sensitivityY: Float = 1.7f

    private val HEAVY_Y_FACTOR = 0.65f // Deixa o Y mais pesado
    private var compensationX = 1.0f
    private var compensationY = 1.0f

    private var lastLogX = 0f
    private var lastLogY = 0f
    private var virtualX = 0f
    private var virtualY = 0f
    private var virtualDownTime = 0L

    private val injectionThread = HandlerThread("SensitivityInjector").apply { start() }
    private val injectionHandler = Handler(injectionThread.looper)

    @SuppressLint("ClickableViewAccessibility")
    fun enable(): Boolean {
        if (captureView != null) return true
        
        // Fail-Safe: Não ativa se o Shizuku não estiver injetando
        if (inputInjector == null) return false 

        val logicalMetrics = context.resources.displayMetrics
        val logicalWidth = logicalMetrics.widthPixels.toFloat()
        val logicalHeight = logicalMetrics.heightPixels.toFloat()

        // Pega a resolução em background para não dar delay no toque
        injectionHandler.post { calculateResolution(logicalWidth, logicalHeight) }

        val params = WindowManager.LayoutParams(
            logicalMetrics.widthPixels / 2,
            logicalMetrics.heightPixels,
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

    private fun calculateResolution(logicalWidth: Float, logicalHeight: Float) {
        try {
            val output = ShizukuBridge.execute("shell", "wm size")
            val match = Regex("Physical size: (\\d+)x(\\d+)").find(output)
            if (match != null) {
                val nativeW = match.groupValues[1].toFloat()
                val nativeH = match.groupValues[2].toFloat()
                
                // Se a tela atual for menor (720p), compensa pra ficar rápido.
                // Se for maior, não muda nada.
                compensationX = if (logicalWidth < nativeW && logicalWidth > 0) (nativeW / logicalWidth) else 1.0f
                compensationY = if (logicalHeight < nativeH && logicalHeight > 0) (nativeH / logicalHeight) else 1.0f
            }
        } catch (_: Exception) {}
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

        val logicalWidth = context.resources.displayMetrics.widthPixels.toFloat()
        val logicalHeight = context.resources.displayMetrics.heightPixels.toFloat()

        val realMetrics = DisplayMetrics().also {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(it)
        }
        
        val scaleX = if (realMetrics.widthPixels > 0) logicalWidth / realMetrics.widthPixels else 1f
        val scaleY = if (realMetrics.heightPixels > 0) logicalHeight / realMetrics.heightPixels else 1f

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
                    injector.injectTouch(MotionEvent.ACTION_DOWN, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = logX - lastLogX
                    val deltaY = logY - lastLogY
                    lastLogX = logX
                    lastLogY = logY

                    // Compensação Matemática pura
                    val finalSensX = sensitivityX * compensationX
                    val finalSensY = sensitivityY * compensationY * HEAVY_Y_FACTOR

                    virtualX = (virtualX + deltaX * finalSensX).coerceIn(0f, logicalWidth)
                    virtualY = (virtualY + deltaY * finalSensY).coerceIn(0f, logicalHeight)

                    val atEdge = virtualX <= 1f || virtualX >= logicalWidth - 1f ||
                                virtualY <= 1f || virtualY >= logicalHeight - 1f

                    if (atEdge) {
                        injector.injectTouch(MotionEvent.ACTION_UP, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                        virtualX = logicalWidth / 2f
                        virtualY = logicalHeight / 2f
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
            // Se qualquer coisa der errado na injeção, DESATIVA IMEDIATAMENTE para não travar a tela.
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
