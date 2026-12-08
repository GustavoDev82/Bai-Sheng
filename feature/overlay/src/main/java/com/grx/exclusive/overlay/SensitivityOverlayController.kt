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
import kotlin.math.pow

class SensitivityOverlayController(
    private val context: Context
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var captureView: View? = null
    private val inputInjector: IInputInjector? get() = ShizukuBridge.getInputInjector()

    // Configurações base do usuário
    var sensitivityX: Float = 1.4f
    var sensitivityY: Float = 1.7f

    // Calibração de Emulador
    private val HEAVY_Y_FACTOR = 0.55f 
    private val ANGLE_LOCK_THRESHOLD = 8f 

    // Variáveis de compensação Universal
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
        if (inputInjector == null) return false

        val logicalMetrics = context.resources.displayMetrics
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

    private fun calculateUniversalCompensation() {
        try {
            val output = ShizukuBridge.execute("shell", "wm size")
            val physicalRegex = Regex("Physical size: (\\d+)x(\\d+)")
            val match = physicalRegex.find(output)
            
            if (match != null) {
                val nativeW = match.groupValues[1].toFloat()
                val nativeH = match.groupValues[2].toFloat()
                
                val logicalW = context.resources.displayMetrics.widthPixels.toFloat()
                val logicalH = context.resources.displayMetrics.heightPixels.toFloat()

                if (logicalW > 0 && logicalH > 0) {
                    // 🚀 MATEMÁTICA UNIVERSAL
                    // Fator base (se a tela for 1080p e o jogo 720p, o fator é 1.5)
                    val baseRatioX = nativeW / logicalW
                    val baseRatioY = nativeH / logicalH

                    // Aplica curva de suavização para não bugar em resoluções extremas
                    // e faz o "Clamp" (limita) entre 0.5x e 2.5x para total segurança.
                    compensationX = baseRatioX.toDouble().pow(0.95).toFloat().coerceIn(0.5f, 2.5f)
                    compensationY = baseRatioY.toDouble().pow(0.90).toFloat().coerceIn(0.5f, 2.5f)
                }
            }
        } catch (e: Exception) {
            compensationX = 1.0f
            compensationY = 1.0f
        }
    }

    private fun handleTouchEvent(event: MotionEvent) {
        val injector = inputInjector ?: run { disable(); return }

        // Recalcula a compensação sempre que tocar na tela (caso mude a resolução)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            calculateUniversalCompensation()
        }

        val logicalMetrics = context.resources.displayMetrics
        val logicalWidth = logicalMetrics.widthPixels
        val logicalHeight = logicalMetrics.heightPixels

        val realMetrics = DisplayMetrics().also {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(it)
        }
        
        val scaleX = if (realMetrics.widthPixels > 0) logicalWidth.toFloat() / realMetrics.widthPixels else 1f
        val scaleY = if (realMetrics.heightPixels > 0) logicalHeight.toFloat() / realMetrics.heightPixels else 1f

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
                    var deltaX = logX - lastLogX
                    var deltaY = logY - lastLogY
                    lastLogX = logX
                    lastLogY = logY

                    // ANGLE LOCK: Evita que o dedo escorregue e a mira suba sem querer
                    if (abs(deltaX) > abs(deltaY) * 2.5f && abs(deltaY) < ANGLE_LOCK_THRESHOLD) {
                        deltaY = 0f
                    }

                    // Aplica a matemática final
                    val finalSensX = sensitivityX * compensationX
                    val finalSensY = sensitivityY * compensationY * HEAVY_Y_FACTOR

                    virtualX = (virtualX + deltaX * finalSensX).coerceIn(0f, logicalWidth.toFloat())
                    virtualY = (virtualY + deltaY * finalSensY).coerceIn(0f, logicalHeight.toFloat())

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
