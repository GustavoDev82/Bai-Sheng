#!/data/data/com.termux/files/usr/bin/bash
echo "═══════════════════════════════════════════════════════"
echo "  VERIFICAÇÃO DA CADEIA X/Y"
echo "═══════════════════════════════════════════════════════"

check() {
  if [ -e "$1" ]; then echo "✅ $2"; else echo "❌ $2  ($1 AUSENTE)"; fi
}

check "core/ipc/src/main/aidl/com/grx/exclusive/ipc/IInputInjector.aidl" "AIDL IInputInjector"
check "core/shizuku/src/main/kotlin/com/grx/exclusive/shizuku/InputInjectorService.kt" "InputInjectorService.kt"
check "feature/overlay/src/main/java/com/grx/exclusive/overlay/SensitivityOverlayController.kt" "SensitivityOverlayController.kt"
check "app/src/main/java/com/grx/exclusive/app/SensitivitySetup.kt" "SensitivitySetup.kt"

echo ""
echo "── ShizukuBridge.kt ──"
grep -q "bindInputInjector" core/shizuku/src/main/kotlin/com/grx/exclusive/shizuku/ShizukuBridge.kt \
  && echo "✅ bindInputInjector() presente" || echo "❌ bindInputInjector() AUSENTE"
grep -q "getInputInjector" core/shizuku/src/main/kotlin/com/grx/exclusive/shizuku/ShizukuBridge.kt \
  && echo "✅ getInputInjector() presente" || echo "❌ getInputInjector() AUSENTE"

echo ""
echo "── MainActivity.kt (NativeBridge) ──"
grep -q "fun setSensitivity" app/src/main/java/com/grx/exclusive/MainActivity.kt \
  && echo "✅ setSensitivity() presente" || echo "❌ setSensitivity() AUSENTE"
grep -q "fun enableSensitivityOverlay" app/src/main/java/com/grx/exclusive/MainActivity.kt \
  && echo "✅ enableSensitivityOverlay() presente" || echo "❌ AUSENTE"
grep -q "fun getSensitivityStatus" app/src/main/java/com/grx/exclusive/MainActivity.kt \
  && echo "✅ getSensitivityStatus() presente" || echo "❌ AUSENTE"

echo ""
echo "── HTML/JS (onde o usuário envia X/Y) ──"
HTML=$(find app/src/main/assets -name "*.html" 2>/dev/null | head -1)
if [ -n "$HTML" ]; then
  echo "📄 HTML: $HTML"
  grep -q "setSensitivity" "$HTML" \
    && echo "✅ Sliders/JS de sensibilidade presentes" \
    || echo "❌ HTML AINDA NÃO TEM os controles X/Y"
else
  echo "⚠️  Nenhum HTML em app/src/main/assets/"
fi

echo ""
echo "═══════════════════════════════════════════════════════"
