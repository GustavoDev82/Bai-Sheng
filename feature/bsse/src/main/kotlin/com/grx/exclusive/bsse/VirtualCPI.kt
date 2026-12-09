package com.grx.exclusive.bsse

object VirtualCPI {
    fun countsFromMillimeters(
        distanceMillimeters: Double,
        cpi: Double
    ): Double {
        require(distanceMillimeters.isFinite()) {
            "Distância deve ser finita."
        }
        require(cpi.isFinite() && cpi > 0.0) {
            "Virtual CPI deve ser positivo e finito."
        }

        val counts = distanceMillimeters * cpi / 25.4

        require(counts.isFinite()) {
            "Conversão para contagens virtuais excedeu o intervalo numérico."
        }

        return counts
    }
}
