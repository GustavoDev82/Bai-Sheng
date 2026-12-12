# Bai Sheng — Overlay module ProGuard rules

-keep class com.grx.exclusive.overlay.** { *; }
-dontwarn android.view.**

# Mantém métodos do SensitivityOverlayController acessados via SensitivitySetup
-keepclassmembers class com.grx.exclusive.overlay.SensitivityOverlayController {
    public <methods>;
}
