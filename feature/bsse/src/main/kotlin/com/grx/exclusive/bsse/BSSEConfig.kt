package com.grx.exclusive.bsse

data class BSSEConfig(
    val virtualCpi: Double,
    val targetCm360: Double,
    val axisX: AxisCalibration,
    val axisY: AxisCalibration
) {
    init {
        require(virtualCpi.isFinite() && virtualCpi > 0.0) {
            "Virtual CPI deve ser positivo e finito."
        }
        require(targetCm360.isFinite() && targetCm360 > 0.0) {
            "CM/360 deve ser positivo e finito."
        }
        require(targetDegreesPerMillimeter.isFinite() &&
                targetDegreesPerMillimeter > 0.0) {
            "Referência angular calculada inválida."
        }
    }

    val targetDegreesPerMillimeter: Double
        get() = 360.0 / (targetCm360 * 10.0)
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
