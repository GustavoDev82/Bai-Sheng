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
import com.grx.exclusive.data.ProfileRepository
import com.grx.exclusive.domain.DisplayProfile
import com.grx.exclusive.domain.DevicePresetCatalog
import com.grx.exclusive.domain.LowResolutionCatalog
import com.grx.exclusive.overlay.ResolutionOverlayService
import com.grx.exclusive.shizuku.DisplayController
import com.grx.exclusive.shizuku.ShizukuBridge
import com.grx.exclusive.app.SensitivitySetup

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var repository: ProfileRepository
    private lateinit var controller: DisplayController
    private val permissionListener = rikka.shizuku.Shizuku.OnRequestPermissionResultListener { _, result ->
        runOnUiThread {
            if (result == android.content.pm.PackageManager.PERMISSION_GRANTED) ShizukuBridge.bind()
            publishStatus(if (result == android.content.pm.PackageManager.PERMISSION_GRANTED) "Permissão concedida. Conectando ao Shizuku…" else "Permissão Shizuku negada.")
        }
    }
    private val shizukuListener: (String) -> Unit = { message -> runOnUiThread { publishStatus(message) } }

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
                    view?.evaluateJavascript("window.refreshNativeState && window.refreshNativeState()", null)
                }
            }
            addJavascriptInterface(NativeBridge(), "BaiSheng")
            loadUrl("file:///android_asset/index.html")
        }
        window.statusBarColor = android.graphics.Color.rgb(7, 12, 22)
        window.navigationBarColor = android.graphics.Color.rgb(7, 12, 22)
        setContentView(webView)
    }

    private fun publishStatus(message: String) {
        if (::webView.isInitialized) {
            val escaped = org.json.JSONObject.quote(message)
            webView.post { webView.evaluateJavascript("window.onNativeStatus && window.onNativeStatus($escaped)", null) }
        }
    }

    inner class NativeBridge {
        @JavascriptInterface fun getStatus(): String = if (ShizukuBridge.isConnected()) "Shizuku conectado" else "Shizuku não conectado"
        @JavascriptInterface fun requestShizuku() { runOnUiThread { ShizukuBridge.requestPermission() } }
        @JavascriptInterface fun captureOriginal(): String = controller.captureOriginal().message
        @JavascriptInterface fun applyResolution(width: Int, height: Int, dpi: Int, fit: Boolean): String {
            val profile = DisplayProfile(width, height, dpi.takeIf { it > 0 })
            val validation = profile.validate()
            if (validation is com.grx.exclusive.domain.ValidationResult.Invalid) return validation.reason
            return controller.apply(profile, fit).message
        }
        @JavascriptInterface fun restoreOriginal(): String = controller.restoreOriginal().message
        @JavascriptInterface fun saveBubbleProfile(isLow: Boolean, width: Int, height: Int, dpi: Int): String {
            val profile = DisplayProfile(width, height, dpi.takeIf { it > 0 })
            val validation = profile.validate()
            if (validation is com.grx.exclusive.domain.ValidationResult.Invalid) return validation.reason
            if (isLow) repository.saveLowProfile(profile) else repository.saveHighProfile(profile)
            return "Perfil ${if (isLow) "LOW" else "HIGH"} salvo: ${width}×${height}."
        }
        @JavascriptInterface fun startBubble(): String {
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                runOnUiThread { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
                return "Conceda a permissão de sobreposição e toque em ativar novamente."
            }
            if (!ShizukuBridge.isConnected()) return "Conecte e autorize o Shizuku antes de ativar a bolha."
            return try {
                startForegroundService(Intent(this@MainActivity, ResolutionOverlayService::class.java))
                repository.setBubbleEnabled(true)
                "Bolha flutuante ativada."
            } catch (e: Exception) { "Falha ao ativar bolha: ${e.message}" }
        }
        @JavascriptInterface fun stopBubble(): String {
            stopService(Intent(this@MainActivity, ResolutionOverlayService::class.java))
            repository.setBubbleEnabled(false)
            return "Bolha flutuante desativada. O controle manual continua disponível no aplicativo."
        }
        @JavascriptInterface fun isBubbleEnabled(): Boolean = repository.isBubbleEnabled()
        @JavascriptInterface fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(this@MainActivity)
        @JavascriptInterface fun getDevicesJson(): String = org.json.JSONArray().apply {
            DevicePresetCatalog.devices.forEach { d -> put(org.json.JSONObject().apply {
                put("brand", d.brand.label); put("model", d.model); put("width", d.width); put("height", d.height); put("referenceOnly", d.referenceOnly)
            }) }
        }.toString()
        @JavascriptInterface fun getLowPresetsJson(): String = org.json.JSONArray().apply {
            LowResolutionCatalog.presets.forEach { p -> put(org.json.JSONObject().apply { put("name", p.name); put("width", p.width); put("height", p.height) }) }
        }.toString()
        @JavascriptInterface fun openOverlaySettings() { runOnUiThread { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) } }

        @JavascriptInterface fun setSensitivity(x: Float, y: Float) {
            SensitivitySetup.getOrCreate(this@MainActivity).updateSensitivity(x, y)
        }

        @JavascriptInterface
        fun enableSensitivityOverlay(): String {
            return try {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    "Erro: conceda a permissão de sobreposição nas configurações."
                } else {
                    val ctrl = SensitivitySetup.getOrCreate(this@MainActivity)
                    if (ctrl.enable()) {
                        "Bolha de sensibilidade ativada. Arraste para mover."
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
            SensitivitySetup.getController()?.disable()
            return "Bolha de sensibilidade desativada"
        }


}

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.post { webView.evaluateJavascript("window.refreshNativeState && window.refreshNativeState()", null) }
    }

    override fun onDestroy() {
        rikka.shizuku.Shizuku.removeRequestPermissionResultListener(permissionListener)
        ShizukuBridge.removeListener(shizukuListener)
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }
}
