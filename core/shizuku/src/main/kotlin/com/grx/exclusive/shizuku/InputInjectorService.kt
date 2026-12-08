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
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        try {
            // 0 = INJECT_INPUT_EVENT_MODE_ASYNC (não bloqueia a thread)
            injectInputEventMethod.invoke(inputManager, event, 0)
        } finally {
            event.recycle()
        }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
