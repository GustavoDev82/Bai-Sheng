package com.grx.exclusive.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.SystemClock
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

    var sensitivityX: Float = 1.0f
    var sensitivityY: Float = 1.0f

    private var lastRawX = 0f
    private var lastRawY = 0f
    private var virtualX = 0f
    private var virtualY = 0f
    private var virtualDownTime = 0L

    @SuppressLint("ClickableViewAccessibility")
    fun enable() {
        if (captureView != null) return
        val injector = inputInjector ?: return

        val metrics = context.resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val screenHeight = metrics.heightPixels

        val params = WindowManager.LayoutParams(
            screenWidth / 2,
            screenHeight,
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
                handleTouchEvent(event, screenWidth.toFloat(), screenHeight.toFloat(), injector)
                true
            }
        }
        windowManager.addView(captureView, params)
    }

    fun disable() {
        captureView?.let {
            windowManager.removeView(it)
            captureView = null
        }
    }

    fun updateSensitivity(x: Float, y: Float) {
        sensitivityX = x.coerceAtLeast(0.1f)
        sensitivityY = y.coerceAtLeast(0.1f)
    }

    private fun handleTouchEvent(
        event: MotionEvent,
        maxW: Float,
        maxH: Float,
        injector: IInputInjector
    ) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastRawX = event.rawX
                lastRawY = event.rawY
                virtualX = event.rawX
                virtualY = event.rawY
                virtualDownTime = SystemClock.uptimeMillis()
                injector.injectTouch(
                    MotionEvent.ACTION_DOWN,
                    virtualX, virtualY,
                    virtualDownTime,
                    SystemClock.uptimeMillis()
                )
            }

            MotionEvent.ACTION_MOVE -> {
                val deltaX = event.rawX - lastRawX
                val deltaY = event.rawY - lastRawY
                lastRawX = event.rawX
                lastRawY = event.rawY

                virtualX = (virtualX + deltaX * sensitivityX).coerceIn(0f, maxW)
                virtualY = (virtualY + deltaY * sensitivityY).coerceIn(0f, maxH)

                val chegouNaBorda =
                    virtualX <= 1f || virtualX >= maxW - 1f ||
                            virtualY <= 1f || virtualY >= maxH - 1f

                if (chegouNaBorda) {
                    injector.injectTouch(
                        MotionEvent.ACTION_UP,
                        virtualX, virtualY,
                        virtualDownTime,
                        SystemClock.uptimeMillis()
                    )
                    virtualX = maxW / 2f
                    virtualY = maxH / 2f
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
    }

    fun destroy() {
        disable()
        // inputInjector?.destroy() // Comentado para corrigir erro de compilação AIDL
    }
}
