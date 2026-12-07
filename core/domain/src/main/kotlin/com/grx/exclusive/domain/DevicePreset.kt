package com.grx.exclusive.domain

enum class DeviceBrand(val label: String) {
    MOTOROLA("Motorola"), SAMSUNG("Samsung"), XIAOMI("Xiaomi / POCO / Redmi"),
    REALME("realme"), REDMAGIC("REDMAGIC"), APPLE("Apple · referência")
}

data class DevicePreset(
    val brand: DeviceBrand,
    val model: String,
    val width: Int,
    val height: Int,
    val referenceOnly: Boolean = false
) {
    val resolution: String get() = "${width}×${height}"
}

object DevicePresetCatalog {
    val devices = listOf(
        DevicePreset(DeviceBrand.MOTOROLA, "Motorola Signature 27", 2772, 1272),
        DevicePreset(DeviceBrand.MOTOROLA, "Motorola Edge 60 Pro", 2712, 1220),
        DevicePreset(DeviceBrand.SAMSUNG, "Galaxy S26 Ultra", 3120, 1440),
        DevicePreset(DeviceBrand.SAMSUNG, "Galaxy Z Fold7 · tela interna", 2160, 1856),
        DevicePreset(DeviceBrand.XIAOMI, "Xiaomi 17 Ultra", 2608, 1200),
        DevicePreset(DeviceBrand.XIAOMI, "POCO F7 Ultra", 3200, 1440),
        DevicePreset(DeviceBrand.REALME, "realme GT 8 Pro", 3136, 1440),
        DevicePreset(DeviceBrand.REALME, "realme GT 7 Pro", 2780, 1264),
        DevicePreset(DeviceBrand.REDMAGIC, "REDMAGIC 11 Pro", 2688, 1216),
        DevicePreset(DeviceBrand.REDMAGIC, "REDMAGIC 10 Pro", 2688, 1216),
        DevicePreset(DeviceBrand.APPLE, "iPhone 17 Pro Max", 2868, 1320, true),
        DevicePreset(DeviceBrand.APPLE, "iPhone 17 Pro", 2622, 1206, true)
    )
}

data class LowResolutionPreset(val name: String, val width: Int, val height: Int) {
    val resolution: String get() = "${width}×${height}"
}

object LowResolutionCatalog {
    val presets = listOf(
        LowResolutionPreset("HD", 1280, 720),
        LowResolutionPreset("HD+", 1366, 768),
        LowResolutionPreset("Compact", 960, 600),
        LowResolutionPreset("Balanced", 1024, 576),
        LowResolutionPreset("Wide", 1152, 648),
        LowResolutionPreset("Wide HD", 1440, 810)
    )
}
