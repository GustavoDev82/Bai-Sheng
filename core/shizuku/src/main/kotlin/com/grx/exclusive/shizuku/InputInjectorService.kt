package com.grx.exclusive.shizuku

import android.annotation.SuppressLint
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import com.grx.exclusive.ipc.IInputInjector
import java.lang.reflect.Method
import kotlin.system.exitProcess

@SuppressLint("PrivateApi", "DiscouragedPrivateApi")
class InputInjectorService : IInputInjector.Stub() {

    private val inputManager: InputManager
    private val injectInputEventMethod: Method

    init {
        val getInstanceMethod = InputManager::class.java.getDeclaredMethod("getInstance")
        getInstanceMethod.isAccessible = true
        inputManager = getInstanceMethod.invoke(null) as InputManager

        injectInputEventMethod = InputManager::class.java.getMethod(
            "injectInputEvent",
            InputEvent::class.java,
            Int::class.javaPrimitiveType
        )
    }

    override fun injectTouch(action: Int, x: Float, y: Float, downTime: Long, eventTime: Long) {
        injectTouchInternal(action, x, y, downTime, eventTime, waitForResult = false)
    }

    override fun injectTouchSync(action: Int, x: Float, y: Float, downTime: Long, eventTime: Long) {
        injectTouchInternal(action, x, y, downTime, eventTime, waitForResult = true)
    }

    private fun injectTouchInternal(
        action: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long,
        waitForResult: Boolean
    ) {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        try {
            // INJECT_INPUT_EVENT_MODE_ASYNC = 0 (não bloqueia a thread)
            // INJECT_INPUT_EVENT_MODE_WAIT_FOR_RESULT = 1 (aguarda o dispatch,
            // garantindo a ordenação dos eventos durante a mira)
            val mode = if (waitForResult) 1 else 0
            injectInputEventMethod.invoke(inputManager, event, mode)
        } finally {
            event.recycle()
        }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
