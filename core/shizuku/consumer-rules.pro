# Bai Sheng — ProGuard / R8 consumer rules
# Mantém classes essenciais para Shizuku, WebView, JSON e BSSE.

# ─── Gson (JSON serialization) ──────────────────────────────
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class com.google.gson.reflect.* { *; }
-dontwarn com.google.gson.**

# ─── Shizuku (rikka.shizuku) ───────────────────────────────
-keep class rikka.shizuku.** { *; }
-keep class dev.rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn dev.rikka.shizuku.**

# ─── AIDL generated classes ─────────────────────────────────
-keep class com.grx.exclusive.ipc.** { *; }
-keep interface com.grx.exclusive.ipc.** { *; }

# ─── BSSE Engine (processamento de entrada) ─────────────────
-keepclassmembers class com.grx.exclusive.bsse.** { *; }
-keep class com.grx.exclusive.bsse.** { *; }
-dontwarn com.grx.exclusive.bsse.**

# ─── Overlay / Sensitivity ──────────────────────────────────
-keep class com.grx.exclusive.overlay.** { *; }
-dontwarn android.view.**

# ─── Logging ────────────────────────────────────────────────
-keep class com.grx.exclusive.logging.** { *; }

# ─── MainActivity & JavascriptInterface ─────────────────────
# Não otimizar NativeBridge — métodos @JavascriptInterface são chamados via reflection pelo WebView
-keepclassmembers class com.grx.exclusive.MainActivity$NativeBridge {
    <methods>;
}
-keep class com.grx.exclusive.MainActivity { *; }

# ─── Domain models (usados em JS bridge) ───────────────────
-keep class com.grx.exclusive.domain.** { *; }
-keep class com.grx.exclusive.data.** { *; }

# ─── WebView JavaScript Interface ───────────────────────────
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.grx.exclusive.shizuku.ResolutionUserService { *; }
-keep class com.grx.exclusive.ipc.IResolutionService$Stub { *; }
-keep class com.grx.exclusive.shizuku.InputInjectorService { *; }
-keep class com.grx.exclusive.ipc.IInputInjector$Stub { *; }
