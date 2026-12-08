#!/data/data/com.termux/files/usr/bin/bash
set -e

REPO_DIR="$HOME/Bai-Sheng"
REPO_URL="https://github.com/GustavoDev82/Bai-Sheng.git"

# 1. Clona o repositório se ainda não existir
if [ ! -d "$REPO_DIR" ]; then
  echo "📥 Clonando repositório..."
  git clone "$REPO_URL" "$REPO_DIR"
else
  echo "✅ Repositório já existe em $REPO_DIR"
fi

cd "$REPO_DIR"

# 2. Cria o AIDL IInputInjector
AIDL_DIR="core/ipc/src/main/aidl/com/grx/exclusive/ipc"
mkdir -p "$AIDL_DIR"
cat > "$AIDL_DIR/IInputInjector.aidl" << 'EOF'
package com.grx.exclusive.ipc;

interface IInputInjector {
    void injectTouch(int action, float x, float y, long downTime, long eventTime);
    void destroy();
}
EOF
echo "✅ IInputInjector.aidl criado"

# 3. Cria o InputInjectorService.kt
SHIZUKU_KOTLIN_DIR="core/shizuku/src/main/kotlin/com/grx/exclusive/shizuku"
mkdir -p "$SHIZUKU_KOTLIN_DIR"
cat > "$SHIZUKU_KOTLIN_DIR/InputInjectorService.kt" << 'EOF'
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
EOF
echo "✅ InputInjectorService.kt criado"

# 4. Substitui o ShizukuBridge.kt pela versão modificada
cat > "$SHIZUKU_KOTLIN_DIR/ShizukuBridge.kt" << 'EOF'
package com.grx.exclusive.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.grx.exclusive.ipc.IResolutionService
import com.grx.exclusive.ipc.IInputInjector
import rikka.shizuku.Shizuku
import java.util.concurrent.CopyOnWriteArrayList

object ShizukuBridge {

    private val listeners = CopyOnWriteArrayList<(String) -> Unit>()

    @Volatile private var remote: IResolutionService? = null
    @Volatile private var inputInjector: IInputInjector? = null
    @Volatile private var binding = false
    @Volatile private var inputBinding = false
    @Volatile private var lastStatus = "Shizuku não conectado"
    @Volatile private var shizukuListenersRegistered = false
    private var appContext: Context? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            remote = IResolutionService.Stub.asInterface(service)
            binding = false
            publish("Shizuku conectado")
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
            binding = false
            publish("Conexão Shizuku perdida")
        }
    }

    private val inputConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            inputInjector = IInputInjector.Stub.asInterface(service)
            inputBinding = false
            publish("Injetor de entrada conectado")
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            inputInjector = null
            inputBinding = false
            publish("Conexão do injetor perdida")
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener { publish("Servidor Shizuku detectado") }
    private val binderDead = Shizuku.OnBinderDeadListener {
        remote = null
        inputInjector = null
        binding = false
        inputBinding = false
        publish("Servidor Shizuku desconectado")
    }

    @Synchronized
    fun initialize(context: Context, listener: ((String) -> Unit)? = null) {
        appContext = context.applicationContext
        if (listener != null) {
            if (!listeners.contains(listener)) listeners.add(listener)
            listener(lastStatus)
        }
        try {
            if (!shizukuListenersRegistered) {
                Shizuku.addBinderReceivedListenerSticky(binderReceived)
                Shizuku.addBinderDeadListener(binderDead)
                shizukuListenersRegistered = true
            }
            updatePermissionStatus()
        } catch (error: Exception) {
            publish("Falha ao inicializar Shizuku: ${error.message}")
        }
    }

    fun addListener(listener: (String) -> Unit) {
        listeners.add(listener)
        listener(lastStatus)
    }

    fun removeListener(listener: (String) -> Unit) {
        listeners.remove(listener)
    }

    fun hasPermission(): Boolean {
        return try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    fun requestPermission(requestCode: Int = 7401) {
        try {
            if (!Shizuku.pingBinder()) {
                publish("Inicie o Shizuku antes de solicitar autorização")
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bind()
            } else {
                Shizuku.requestPermission(requestCode)
                publish("Aguardando autorização Shizuku")
            }
        } catch (error: Exception) {
            publish("Não foi possível solicitar permissão: ${error.message}")
        }
    }

    @Synchronized
    fun bind() {
        val context = appContext ?: return publish("Contexto do aplicativo indisponível")
        if (!Shizuku.pingBinder()) return publish("Inicie o Shizuku")
        if (!hasPermission()) return publish("Permissão Shizuku não concedida")
        if (remote != null || binding) return
        val args = Shizuku.UserServiceArgs(
            ComponentName(context, ResolutionUserService::class.java)
        ).daemon(true)
            .processNameSuffix("bai_sheng")
            .tag("com.grx.exclusive.resolution_service")
            .version(1)
        binding = true
        try {
            Shizuku.bindUserService(args, connection)
            publish("Conectando ao serviço privilegiado…")
        } catch (error: Exception) {
            binding = false
            publish("Falha ao conectar: ${error.message}")
        }
    }

    @Synchronized
    fun bindInputInjector() {
        val context = appContext ?: return
        if (!Shizuku.pingBinder() || !hasPermission()) return
        if (inputInjector != null || inputBinding) return
        val args = Shizuku.UserServiceArgs(
            ComponentName(context, InputInjectorService::class.java)
        ).daemon(true)
            .processNameSuffix("input_injector")
            .tag("com.grx.exclusive.input_injector")
            .version(1)
        inputBinding = true
        try {
            Shizuku.bindUserService(args, inputConnection)
            publish("Conectando ao injetor de entrada…")
        } catch (error: Exception) {
            inputBinding = false
            publish("Falha ao conectar ao injetor: ${error.message}")
        }
    }

    fun getInputInjector(): IInputInjector? = inputInjector

    fun execute(operation: String, value: String = ""): String {
        val service = remote ?: return "ERROR: Shizuku UserService não conectado"
        return try {
            service.execute(operation, value)
        } catch (error: Exception) {
            remote = null
            "ERROR: ${error.message}"
        }
    }

    fun isConnected(): Boolean = remote != null

    private fun updatePermissionStatus() {
        when {
            !Shizuku.pingBinder() -> publish("Shizuku não está iniciado")
            !hasPermission() -> publish("Aguardando permissão Shizuku")
            else -> {
                bind()
                bindInputInjector()
            }
        }
    }

    private fun publish(status: String) {
        lastStatus = status
        listeners.forEach { listener ->
            try {
                listener(status)
            } catch (_: Exception) {}
        }
    }
}
EOF
echo "✅ ShizukuBridge.kt substituído pela versão modificada"

# 5. Cria o SensitivityOverlayController.kt
OVERLAY_JAVA_DIR="feature/overlay/src/main/java/com/grx/exclusive/overlay"
mkdir -p "$OVERLAY_JAVA_DIR"
cat > "$OVERLAY_JAVA_DIR/SensitivityOverlayController.kt" << 'EOF'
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
        inputInjector?.destroy()
    }
}
EOF
echo "✅ SensitivityOverlayController.kt criado"

# 6. Cria a Ponte JS (opcional, mas útil para controlar pela WebView)
APP_JAVA_DIR="app/src/main/java/com/grx/exclusive"
mkdir -p "$APP_JAVA_DIR"
cat > "$APP_JAVA_DIR/SensitivityJsBridge.kt" << 'EOF'
package com.grx.exclusive.app

import android.webkit.JavascriptInterface
import com.grx.exclusive.overlay.SensitivityOverlayController

class SensitivityJsBridge(
    private val controller: SensitivityOverlayController
) {
    @JavascriptInterface
    fun setSensitivity(x: Float, y: Float) {
        controller.updateSensitivity(x, y)
    }

    @JavascriptInterface
    fun enableOverlay() { controller.enable() }

    @JavascriptInterface
    fun disableOverlay() { controller.disable() }
}
EOF
echo "✅ SensitivityJsBridge.kt criado"

echo ""
echo "🎉 Todas as alterações foram aplicadas com sucesso!"
echo "📁 Repositório: $REPO_DIR"
echo ""
echo "⚠️  Próximos passos:"
echo "   1. Compile o projeto:  cd $REPO_DIR && ./gradlew :app:copyDebugApk"
echo "   2. No código do seu serviço de overlay, instancie SensitivityOverlayController(context) e chame enable()/updateSensitivity(x, y)."
echo "   3. Na WebView, registre: addJavascriptInterface(SensitivityJsBridge(controller), \"Sensitivity\")"
