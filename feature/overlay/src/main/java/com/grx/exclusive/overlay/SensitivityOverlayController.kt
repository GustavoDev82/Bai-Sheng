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
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class SensitivityOverlayController(context: Context) {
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

    private fun dp(value: Int): Int {
        return (value * appContext.resources.displayMetrics.density).toInt()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun enable(): Boolean {
        if (bubble != null) return true
        if (!Settings.canDrawOverlays(appContext)) return false

        if (Looper.myLooper() == Looper.getMainLooper()) {
            return createBubble()
        }

        val task = FutureTask<Boolean> { createBubble() }
        mainHandler.post(task)

        return try {
            task.get(3, TimeUnit.SECONDS)
        } catch (_: Exception) {
            // Impede execução tardia se a tarefa ainda estiver na fila.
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

            var downRawX = 0f
            var downRawY = 0f
            var startX = 0
            var startY = 0

            setOnTouchListener { touchedView, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startX = params.x
                        startY = params.y
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = event.rawX - downRawX
                        val deltaY = event.rawY - downRawY

                        val metrics = appContext.resources.displayMetrics
                        val maxX = (metrics.widthPixels - size).coerceAtLeast(0)
                        val maxY = (metrics.heightPixels - size).coerceAtLeast(0)

                        // Gravity.END: x positivo desloca a bolha para a esquerda.
                        params.x = (startX - deltaX.toInt()).coerceIn(0, maxX)
                        params.y = (startY + deltaY.toInt()).coerceIn(0, maxY)

                        try {
                            windowManager.updateViewLayout(touchedView, params)
                        } catch (_: Exception) {
                            return@setOnTouchListener false
                        }
                        true
                    }

                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> true

                    else -> true
                }
            }
        }

        return try {
            windowManager.addView(view, params)
            bubble = view
            true
        } catch (_: Exception) {
            bubble = null
            false
        }
    }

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
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            removeBubble.run()
        } else {
            mainHandler.post(removeBubble)
        }
    }

    fun updateSensitivity(x: Float, y: Float) {
        if (x.isFinite()) sensitivityX = x.coerceAtLeast(0.1f)
        if (y.isFinite()) sensitivityY = y.coerceAtLeast(0.1f)
    }

    fun destroy() {
        disable()
    }
}
