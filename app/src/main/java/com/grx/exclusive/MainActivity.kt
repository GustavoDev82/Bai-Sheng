package com.grx.exclusive

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import com.grx.exclusive.app.SensitivitySetup
import com.grx.exclusive.bsse.BSSEConfig
import com.grx.exclusive.data.ProfileRepository
import com.grx.exclusive.domain.DisplayProfile
import com.grx.exclusive.domain.DevicePresetCatalog
import com.grx.exclusive.domain.LowResolutionCatalog
import com.grx.exclusive.overlay.ResolutionOverlayService
import com.grx.exclusive.shizuku.DisplayController
import com.grx.exclusive.shizuku.ShizukuBridge

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var repository: ProfileRepository
    private lateinit var controller: DisplayController

    // Listener para atualizar status na UI via JS
    private val permissionListener =
        rikka.shizuku.Shizuku.OnRequestPermissionResultListener { _, result ->
            runOnUiThread {
                if (result == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    ShizukuBridge.bind()
                }
                publishStatus(
                    if (result == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        "Permissão concedida. Conectando ao Shizuku…"
                    } else {
                        "Permissão Shizuku negada."
                    }
                )
            }
        }

    private val shizukuListener: (String) -> Unit = { message ->
        runOnUiThread { publishStatus(message) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        repository = ProfileRepository(this)
        controller = DisplayController(repository)

        ShizukuBridge.initialize(this, shizukuListener)
        rikka.shizuku.Shizuku.addRequestPermissionResultListener(permissionListener)

        webView = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(7, 12, 22))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript(
                        "window.refreshNativeState && window.refreshNativeState()",
                        null
                    )
                }
            }
            addJavascriptInterface(NativeBridge(), "BaiSheng")
            loadUrl("file:///android_asset/index.html")
        }

        window.statusBarColor = android.graphics.Color.rgb(7, 12, 22)
        window.navigationBarColor = android.graphics.Color.rgb(7, 12, 22)
        setContentView(webView)
    }

    /**
     * Envia uma mensagem do backend Kotlin para o JavaScript da WebView.
     */
    private fun publishStatus(message: String) {
        if (::webView.isInitialized) {
            val escaped = org.json.JSONObject.quote(message)
            webView.post {
                webView.evaluateJavascript(
                    "window.onNativeStatus && window.onNativeStatus($escaped)",
                    null
                )
            }
        }
    }

    /**
     * Ponte entre JavaScript (WebView) e Kotlin (Android).
     * Cada método anotado com @JavascriptInterface é exposto ao JS como BaiSheng.<método>.
     */
    inner class NativeBridge {

        @JavascriptInterface
        fun getStatus(): String =
            if (ShizukuBridge.isConnected()) "Shizuku conectado"
            else "Shizuku não conectado"

        @JavascriptInterface
        fun requestShizuku() {
            runOnUiThread { ShizukuBridge.requestPermission() }
        }

        @JavascriptInterface
        fun captureOriginal(): String = controller.captureOriginal().message

        @JavascriptInterface
        fun applyResolution(width: Int, height: Int, dpi: Int, fit: Boolean): String {
            val profile = DisplayProfile(width, height, dpi.takeIf { it > 0 })
            val validation = profile.validate()
            return when (validation) {
                is com.grx.exclusive.domain.ValidationResult.Invalid -> validation.reason
                com.grx.exclusive.domain.ValidationResult.Valid ->
                    controller.apply(profile, fit).message
            }
        }

        @JavascriptInterface
        fun restoreOriginal(): String = controller.restoreOriginal().message

        @JavascriptInterface
        fun saveBubbleProfile(isLow: Boolean, width: Int, height: Int, dpi: Int): String {
            val profile = DisplayProfile(width, height, dpi.takeIf { it > 0 })
            val validation = profile.validate()
            if (validation is com.grx.exclusive.domain.ValidationResult.Invalid) {
                return validation.reason
            }
            if (isLow) {
                repository.saveLowProfile(profile)
            } else {
                repository.saveHighProfile(profile)
            }
            return "Perfil ${if (isLow) "LOW" else "HIGH"} salvo: ${width}×${height}."
        }

        @JavascriptInterface
        fun startBubble(): String {
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                runOnUiThread {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
                return "Conceda a permissão de sobreposição e toque em ativar novamente."
            }
            if (!ShizukuBridge.isConnected()) {
                return "Conecte e autorize o Shizuku antes de ativar a bolha."
            }
            return try {
                startForegroundService(
                    Intent(
                        this@MainActivity,
                        ResolutionOverlayService::class.java
                    )
                )
                repository.setBubbleEnabled(true)
                "Bolha flutuante ativada."
            } catch (e: Exception) {
                "Falha ao ativar bolha: ${e.message}"
            }
        }

        @JavascriptInterface
        fun stopBubble(): String {
            stopService(Intent(this@MainActivity, ResolutionOverlayService::class.java))
            repository.setBubbleEnabled(false)
            return "Bolha flutuante desativada. O controle manual continua disponível no aplicativo."
        }

        @JavascriptInterface
        fun isBubbleEnabled(): Boolean = repository.isBubbleEnabled()

        @JavascriptInterface
        fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(this@MainActivity)

        /**
         * Retorna todos os dispositivos da biblioteca como JSON.
         */
        @JavascriptInterface
        fun getDevicesJson(): String = buildDevicesJson()

        /**
         * Retorna presets de baixa resolução como JSON.
         */
        @JavascriptInterface
        fun getLowPresetsJson(): String = buildLowPresetsJson()

        @JavascriptInterface
        fun openOverlaySettings() {
            runOnUiThread {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        // ─── Sensibilidade / BSSE ──────────────────────────────

        @JavascriptInterface
        fun setSensitivity(x: Float, y: Float) {
            val ctrl = SensitivitySetup.getOrCreate(this@MainActivity)
            ctrl.updateSensitivity(x, y)
        }

        @JavascriptInterface fun setSensitivityTuning(antiTremor: Float, precision: Float) {
            SensitivitySetup.getOrCreate(this@MainActivity).updateTuning(antiTremor, precision)
        }

        @JavascriptInterface fun setTouchAreaVisible(visible: Boolean) {
            SensitivitySetup.getOrCreate(this@MainActivity).setTouchAreaVisible(visible)
        }

        @JavascriptInterface fun setTouchInjectionEnabled(enabled: Boolean) {
            SensitivitySetup.getOrCreate(this@MainActivity).injectionEnabled = enabled
        }

        @JavascriptInterface
        fun enableSensitivityOverlay(): String {
            return try {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    "Erro: conceda a permissão de sobreposição nas configurações."
                } else if (!ShizukuBridge.isConnected()) {
                    "Erro: conecte o Shizuku primeiro."
                } else {
                    val ctrl = SensitivitySetup.getOrCreate(this@MainActivity)
                    if (ctrl.enable()) {
                        "Bolha de sensibilidade ativada. Arraste ou toque para aplicar."
                    } else {
                        "Erro: não foi possível criar a bolha flutuante."
                    }
                }
            } catch (e: Exception) {
                "Erro: ${e.message}"
            }
        }

        @JavascriptInterface
        fun disableSensitivityOverlay(): String {
            val ctrl = SensitivitySetup.getController()
            ctrl?.disable()
            return "Bolha de sensibilidade desativada"
        }

        @JavascriptInterface
        fun getSensitivityX(): Float = SensitivitySetup.getCurrentConfig().sensitivityX

        @JavascriptInterface
        fun getSensitivityY(): Float = SensitivitySetup.getCurrentConfig().sensitivityY
    }

    // ─── Helpers JSON ──────────────────────────────────────

    private fun buildDevicesJson(): String {
        val json = org.json.JSONArray()
        DevicePresetCatalog.devices.forEach { device ->
            json.put(org.json.JSONObject().apply {
                put("brand", device.brand.label)
                put("model", device.model)
                put("width", device.width)
                put("height", device.height)
                put("referenceOnly", device.referenceOnly)
            })
        }
        return json.toString()
    }

    private fun buildLowPresetsJson(): String {
        val json = org.json.JSONArray()
        LowResolutionCatalog.presets.forEach { preset ->
            json.put(org.json.JSONObject().apply {
                put("name", preset.name)
                put("width", preset.width)
                put("height", preset.height)
            })
        }
        return json.toString()
    }

    // ─── Lifecycle ─────────────────────────────────────────

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) {
            webView.post {
                webView.evaluateJavascript(
                    "window.refreshNativeState && window.refreshNativeState()",
                    null
                )
            }
        }
    }

    override fun onDestroy() {
        rikka.shizuku.Shizuku.removeRequestPermissionResultListener(permissionListener)
        ShizukuBridge.removeListener(shizukuListener)
        SensitivitySetup.destroy()
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }
}
