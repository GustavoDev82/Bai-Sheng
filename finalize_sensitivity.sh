#!/data/data/com.termux/files/usr/bin/bash
set -e

REPO_DIR="$HOME/Bai-Sheng"
cd "$REPO_DIR"

echo "🔍 Passo 1: Localizando arquivo de configuração da WebView..."
echo ""

WEBVIEW_FILE=$(grep -rl "addJavascriptInterface" --include="*.kt" . 2>/dev/null | grep -v build | head -1)

if [ -z "$WEBVIEW_FILE" ]; then
    WEBVIEW_FILE=$(grep -rl "WebView" --include="*.kt" . 2>/dev/null | grep -v build | grep -iE "activity|fragment|screen|main|web" | head -1)
fi

if [ -z "$WEBVIEW_FILE" ]; then
    echo "⚠️  Não encontrei automaticamente. Candidatos:"
    grep -rl "WebView" --include="*.kt" . 2>/dev/null | grep -v build
    echo ""
    echo "Edite manualmente o arquivo que configura a WebView."
else
    echo "✅ Encontrado: $WEBVIEW_FILE"
fi

# Cria a ponte pronta para uso
APP_DIR="app/src/main/java/com/grx/exclusive/app"
mkdir -p "$APP_DIR"
cat > "$APP_DIR/SensitivitySetup.kt" << 'KOTLIN'
package com.grx.exclusive.app

import android.webkit.WebView
import com.grx.exclusive.overlay.SensitivityOverlayController
import com.grx.exclusive.shizuku.ShizukuBridge

object SensitivitySetup {
    @Volatile private var controller: SensitivityOverlayController? = null

    fun attachToWebView(webView: WebView): SensitivityOverlayController {
        val ctrl = controller ?: SensitivityOverlayController(
            webView.context.applicationContext
        ).also { controller = it }
        webView.addJavascriptInterface(SensitivityJsBridge(ctrl), "Sensitivity")
        // Garante que o injetor de entrada esteja vinculado
        try { ShizukuBridge.bindInputInjector() } catch (_: Throwable) {}
        return ctrl
    }

    fun getController(): SensitivityOverlayController? = controller

    fun destroy() {
        controller?.destroy()
        controller = null
    }
}
KOTLIN
echo "✅ SensitivitySetup.kt criado"

echo ""
echo "═══════════════════════════════════════════════════════════"
echo "📋 PRÓXIMO PASSO (manual, só 1 linha):"
echo "═══════════════════════════════════════════════════════════"
echo ""
if [ -n "$WEBVIEW_FILE" ]; then
    echo "Abra:  $WEBVIEW_FILE"
    echo ""
    echo "1. No topo do arquivo, adicione o import:"
    echo "   import com.grx.exclusive.app.SensitivitySetup"
    echo ""
    echo "2. Logo APÓS a configuração da WebView (depois de settings,"
    echo "   webViewClient, loadUrl, etc.), adicione:"
    echo "   SensitivitySetup.attachToWebView(webView)"
    echo ""
fi
echo "═══════════════════════════════════════════════════════════"
