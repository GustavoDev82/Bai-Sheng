package com.grx.exclusive.bsse

object ResolutionCompensation {
    fun calculate(
        targetDegreesPerMillimeter: Double,
        virtualCpi: Double,
        measuredDegreesPerVirtualCount: Double
    ): Double {
        require(targetDegreesPerMillimeter.isFinite() &&
                targetDegreesPerMillimeter > 0.0) {
            "Referência angular inválida."
        }
        require(virtualCpi.isFinite() && virtualCpi > 0.0) {
            "Virtual CPI inválido."
        }
        require(
            measuredDegreesPerVirtualCount.isFinite() &&
            measuredDegreesPerVirtualCount > 0.0
        ) {
            "Ganho angular medido inválido."
        }

        val measuredDegreesPerMillimeter =
            (virtualCpi / 25.4) * measuredDegreesPerVirtualCount

        require(
            measuredDegreesPerMillimeter.isFinite() &&
            measuredDegreesPerMillimeter > 0.0
        ) {
            "Ganho angular por milímetro inválido."
        }

        val compensation =
            targetDegreesPerMillimeter / measuredDegreesPerMillimeter

        require(compensation.isFinite() && compensation > 0.0) {
            "Compensação calculada inválida."
        }

        return compensation
    }
}
