package com.grx.exclusive.bsse

data class BSSEInput(
    val deltaInputUnitsX: Double,
    val deltaInputUnitsY: Double
) {
    init {
        require(deltaInputUnitsX.isFinite() &&
                deltaInputUnitsY.isFinite()) {
            "Deslocamentos de entrada devem ser finitos."
        }
    }
}
