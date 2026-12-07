package com.grx.exclusive.shizuku

import com.grx.exclusive.data.ProfileRepository
import com.grx.exclusive.domain.DisplayProfile
import com.grx.exclusive.domain.DisplaySnapshot
import com.grx.exclusive.domain.OperationResult
import com.grx.exclusive.domain.ResolutionFit
import com.grx.exclusive.domain.ValidationResult

class DisplayController(private val repository: ProfileRepository) {

    fun captureOriginal(): OperationResult {
        val sizeOutput = ShizukuBridge.execute("size_query")
        if (!isSuccess(sizeOutput)) {
            return OperationResult(false, sizeOutput)
        }

        val densityOutput = ShizukuBridge.execute("density_query")
        if (!isSuccess(densityOutput)) {
            return OperationResult(false, densityOutput)
        }

        val physicalSize = Regex("(?m)^Physical size:\\s*(\\d+x\\d+)")
            .find(sizeOutput)
            ?.groupValues
            ?.get(1)
            ?: return OperationResult(
                false,
                "Não foi possível identificar a resolução física.\n$sizeOutput"
            )

        val overrideSize = Regex("(?m)^Override size:\\s*(\\d+x\\d+)")
            .find(sizeOutput)
            ?.groupValues
            ?.get(1)

        val physicalDensity = Regex("(?m)^Physical density:\\s*(\\d+)")
            .find(densityOutput)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()
            ?: return OperationResult(
                false,
                "Não foi possível identificar a densidade física.\n$densityOutput"
            )

        val overrideDensity = Regex("(?m)^Override density:\\s*(\\d+)")
            .find(densityOutput)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()

        repository.saveOriginal(
            DisplaySnapshot(
                physicalSize,
                overrideSize,
                physicalDensity,
                overrideDensity
            )
        )

        return OperationResult(
            true,
            "Configuração original salva: ${overrideSize ?: physicalSize}, " +
                "DPI ${overrideDensity ?: physicalDensity}."
        )
    }

    fun apply(
        profile: DisplayProfile,
        preserveAspectRatio: Boolean = true
    ): OperationResult {

        when (val validation = profile.validate()) {
            is ValidationResult.Invalid ->
                return OperationResult(false, validation.reason)

            ValidationResult.Valid -> Unit
        }

        if (repository.originalSnapshot() == null) {
            val capture = captureOriginal()
            if (!capture.success) return capture
        }

        val nativeSize = repository.originalSnapshot()?.physicalSize

        val appliedProfile =
            if (preserveAspectRatio && nativeSize != null) {
                ResolutionFit.fitWithin(profile, nativeSize)
            } else {
                profile
            }

        val size = ShizukuBridge.execute(
            "size",
            appliedProfile.sizeArgument()
        )

        if (!isSuccess(size)) {
            return OperationResult(
                false,
                "Falha ao aplicar resolução:\n$size"
            )
        }

        if (appliedProfile.densityDpi != null) {
            val density = ShizukuBridge.execute(
                "density",
                appliedProfile.densityDpi.toString()
            )

            if (!isSuccess(density)) {
                val rollback = restoreOriginal()

                return OperationResult(
                    false,
                    "DPI falhou:\n$density\n" +
                        "Restauração de segurança: ${rollback.message}"
                )
            }
        }

        val fitNote =
            if (
                preserveAspectRatio &&
                nativeSize != null &&
                appliedProfile.sizeArgument() != profile.sizeArgument()
            ) {
                " · FIT aplicado para preservar a proporção nativa"
            } else {
                ""
            }

        return OperationResult(
            true,
            "Perfil aplicado: ${appliedProfile.sizeArgument()}" +
                fitNote +
                (
                    appliedProfile.densityDpi?.let {
                        " · $it DPI"
                    } ?: " · DPI preservado"
                )
        )
    }

    fun restoreOriginal(): OperationResult {
        val original = repository.originalSnapshot()
            ?: return OperationResult(
                false,
                "Nenhuma configuração original foi salva. " +
                    "Faça a captura antes de alterar a tela."
            )

        // Cópias locais: evitam smart cast em propriedades
        // públicas provenientes de outro módulo.
        val originalSize = original.overrideSize
        val originalDensity = original.overrideDensity

        val sizeResult =
            if (originalSize != null) {
                ShizukuBridge.execute("size", originalSize)
            } else {
                ShizukuBridge.execute("size_reset")
            }

        if (!isSuccess(sizeResult)) {
            return OperationResult(
                false,
                "Falha ao restaurar resolução:\n$sizeResult"
            )
        }

        val densityResult =
            if (originalDensity != null) {
                ShizukuBridge.execute(
                    "density",
                    originalDensity.toString()
                )
            } else {
                ShizukuBridge.execute("density_reset")
            }

        if (!isSuccess(densityResult)) {
            return OperationResult(
                false,
                "Resolução restaurada, mas DPI falhou:\n$densityResult"
            )
        }

        repository.clearOriginal()

        return OperationResult(
            true,
            "Resolução e densidade originais restauradas."
        )
    }

    private fun isSuccess(output: String): Boolean =
        !output.startsWith("ERROR") && output.contains("EXIT=0")
}
