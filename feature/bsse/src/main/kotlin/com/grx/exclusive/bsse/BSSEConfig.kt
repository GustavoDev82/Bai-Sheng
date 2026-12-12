package com.grx.exclusive.bsse

/**
 * Configuração completa do motor BSSE.
 *
 * @param virtualCpi       Contagens virtuais por polegada (counts/inch).
 * @param targetCm360      Centímetros para girar 360° no jogo.
 * @param sensitivityX     Multiplicador do eixo X (0.5 – 4.0).
 * @param sensitivityY     Multiplicador do eixo Y (0.5 – 4.0).
 */
data class BSSEConfig(
    val virtualCpi: Double,
    val targetCm360: Double,
    val sensitivityX: Float = 1.4f,
    val sensitivityY: Float = 1.7f
) {

    /** Calibra os eixos com base na sensibilidade aplicada. */
    val axisX: AxisCalibration
        get() = AxisCalibration(
            inputUnitsPerMillimeter = 1.0,
            measuredDegreesPerVirtualCount = (sensitivityX.toDouble() * 0.035)
        )

    val axisY: AxisCalibration
        get() = AxisCalibration(
            inputUnitsPerMillimeter = 1.0,
            measuredDegreesPerVirtualCount = (sensitivityY.toDouble() * 0.035)
        )

    /** Referência angular: graus por milímetro de movimento físico. */
    val targetDegreesPerMillimeter: Double
        get() = 360.0 / (targetCm360 * 10.0)

    init {
        require(virtualCpi.isFinite() && virtualCpi > 0.0) {
            "Virtual CPI deve ser positivo e finito."
        }
        require(targetCm360.isFinite() && targetCm360 > 0.0) {
            "CM/360 deve ser positivo e finito."
        }
        require(sensitivityX.isFinite() && sensitivityX > 0.0f) {
            "Sensitividade X deve ser positiva."
        }
        require(sensitivityY.isFinite() && sensitivityY > 0.0f) {
            "Sensitividade Y deve ser positiva."
        }
    }

    /** Cria uma configuração padrão otimizada para mouse gamer. */
    companion object {
        fun default(): BSSEConfig {
            return BSSEConfig(
                virtualCpi = 8000.0,
                targetCm360 = 18.0,
                sensitivityX = 1.4f,
                sensitivityY = 1.7f
            )
        }
    }
}

data class AxisCalibration(
    val inputUnitsPerMillimeter: Double,
    val measuredDegreesPerVirtualCount: Double
) {
    init {
        require(inputUnitsPerMillimeter.isFinite() &&
                inputUnitsPerMillimeter > 0.0) {
            "Unidades de entrada por milímetro inválidas."
        }
        require(measuredDegreesPerVirtualCount.isFinite() &&
                measuredDegreesPerVirtualCount > 0.0) {
            "Ganho angular medido inválido."
        }
    }
}
