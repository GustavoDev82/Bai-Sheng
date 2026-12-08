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
import kotlin.math.sqrt

class SensitivityOverlayController(
    private val context: Context
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var captureView: View? = null
    private val inputInjector: IInputInjector? get() = ShizukuBridge.getInputInjector()

    var sensitivityX: Float = 1.4f
    var sensitivityY: Float = 1.7f

    // Configurações Avançadas de Emulador
    private val HEAVY_Y_FACTOR = 0.55f 
    private val ANGLE_LOCK_THRESHOLD = 8f 
    private val FLICK_SPEED_THRESHOLD = 45f // Velocidade para ativar aceleração
    private val ACCELERATION_MULTIPLIER = 1.35f // Ganho de velocidade no "flick"
    private val SMOOTHING_FACTOR = 0.35f // Fator de suavização (0 = máximo delay, 1 = sem suavização)

    // Cache de resolução (Resolve o delay do ACTION_DOWN)
    private var compensationX = 1.0f
    private var compensationY = 1.0f
    private var logicalWidth = 0f
    private var logicalHeight = 0f
    private var scaleX = 1f
    private var scaleY = 1f

    // Controle Multi-Touch
    private var activePointerId = -1

    // Variáveis de Movimento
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
        logicalWidth = logicalMetrics.widthPixels.toFloat()
        logicalHeight = logicalMetrics.heightPixels.toFloat()

        // Atualiza a resolução em segundo plano ANTES de iniciar (Zero Delay no Toque)
        updateResolutionCache()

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
                // Envia para a thread dedicada IMEDIATAMENTE, sem travar a UI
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

    private fun updateResolutionCache() {
        injectionHandler.post {
            try {
                val output = ShizukuBridge.execute("shell", "wm size")
                val physicalRegex = Regex("Physical size: (\\d+)x(\\d+)")
                val match = physicalRegex.find(output)
                
                if (match != null) {
                    val nativeW = match.groupValues[1].toFloat()
                    val nativeH = match.groupValues[2].toFloat()
                    
                    val realMetrics = DisplayMetrics().also {
                        @Suppress("DEPRECATION")
                        windowManager.defaultDisplay.getRealMetrics(it)
                    }

                    scaleX = if (realMetrics.widthPixels > 0) logicalWidth / realMetrics.widthPixels else 1f
                    scaleY = if (realMetrics.heightPixels > 0) logicalHeight / realMetrics.heightPixels else 1f

                    val baseRatioX = nativeW / logicalWidth
                    val baseRatioY = nativeH / logicalHeight

                    compensationX = baseRatioX.toDouble().pow(0.95).toFloat().coerceIn(0.5f, 2.5f)
                    compensationY = baseRatioY.toDouble().pow(0.90).toFloat().coerceIn(0.5f, 2.5f)
                }
            } catch (_: Exception) {}
        }
    }

    fun disable() {
        captureView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            captureView = null
        }
        activePointerId = -1
    }

    fun updateSensitivity(x: Float, y: Float) {
        sensitivityX = x.coerceAtLeast(0.1f)
        sensitivityY = y.coerceAtLeast(0.1f)
    }

    private fun handleTouchEvent(event: MotionEvent) {
        val injector = inputInjector ?: run { disable(); return }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Pega o dedo principal e ignora se já tiver um ativo
                if (activePointerId == -1) {
                    activePointerId = event.getPointerId(0)
                    val logX = event.rawX * scaleX
                    val logY = event.rawY * scaleY
                    
                    lastLogX = logX
                    lastLogY = logY
                    virtualX = logX
                    virtualY = logY
                    virtualDownTime = SystemClock.uptimeMillis()
                    
                    injector.injectTouch(MotionEvent.ACTION_DOWN, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                // Ignora dedos extras (Multi-touch Protection)
            }

            MotionEvent.ACTION_MOVE -> {
                if (activePointerId == -1) return
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) return

                val rawX = event.getRawX(pointerIndex)
                val rawY = event.getRawY(pointerIndex)
                val logX = rawX * scaleX
                val logY = rawY * scaleY

                var deltaX = logX - lastLogX
                var deltaY = logY - lastLogY
                lastLogX = logX
                lastLogY = logY

                // 1. SUAVIZAÇÃO (EMA - Exponential Moving Average)
                // Deixa o movimento fluido, igual emulador
                deltaX = (deltaX * SMOOTHING_FACTOR) + ((virtualX - (virtualX - deltaX)) * (1f - SMOOTHING_FACTOR))
                deltaY = (deltaY * SMOOTHING_FACTOR) + ((virtualY - (virtualY - deltaY)) * (1f - SMOOTHING_FACTOR))

                // 2. ANGLE LOCK (Trava a mira na horizontal)
                if (abs(deltaX) > abs(deltaY) * 2.5f && abs(deltaY) < ANGLE_LOCK_THRESHOLD) {
                    deltaY = 0f
                }

                // 3. CURVA DE ACELERAÇÃO (Flick Mode)
                val speed = sqrt(deltaX * deltaX + deltaY * deltaY)
                val accelFactor = if (speed > FLICK_SPEED_THRESHOLD) ACCELERATION_MULTIPLIER else 1.0f

                val finalSensX = sensitivityX * compensationX * accelFactor
                val finalSensY = sensitivityY * compensationY * HEAVY_Y_FACTOR * accelFactor

                virtualX = (virtualX + deltaX * finalSensX).coerceIn(0f, logicalWidth)
                virtualY = (virtualY + deltaY * finalSensY).coerceIn(0f, logicalHeight)

                // Reset de Borda Inteligente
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

            MotionEvent.ACTION_POINTER_UP -> {
                val pointerIndex = event.getActionIndex()
                val pointerId = event.getPointerId(pointerIndex)
                if (pointerId == activePointerId) {
                    // Se o dedo principal saiu, libera o multi-touch
                    activePointerId = -1
                    injector.injectTouch(MotionEvent.ACTION_UP, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                    virtualDownTime = 0L
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (activePointerId != -1) {
                    activePointerId = -1
                    injector.injectTouch(MotionEvent.ACTION_UP, virtualX, virtualY, virtualDownTime, SystemClock.uptimeMillis())
                    virtualDownTime = 0L
                }
            }
        }
    }

    fun destroy() {
        disable()
        injectionThread.quitSafely()
    }
}
