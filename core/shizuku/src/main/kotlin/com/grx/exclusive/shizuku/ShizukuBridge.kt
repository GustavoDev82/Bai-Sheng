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
