package com.grx.exclusive.domain

data class DisplayProfile(
    val width: Int,
    val height: Int,
    val densityDpi: Int? = null
) {
    fun validate(): ValidationResult {
        if (width !in 320..10000 || height !in 320..10000) {
            return ValidationResult.Invalid("Largura e altura devem estar entre 320 e 10000.")
        }
        if (densityDpi != null && densityDpi !in 80..1000) {
            return ValidationResult.Invalid("DPI deve estar entre 80 e 1000.")
        }
        return ValidationResult.Valid
    }

    fun sizeArgument(): String = "${width}x${height}"
}

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val reason: String) : ValidationResult
}

data class DisplaySnapshot(
    val physicalSize: String,
    val overrideSize: String?,
    val physicalDensity: Int,
    val overrideDensity: Int?
)

data class OperationResult(
    val success: Boolean,
    val message: String
)
