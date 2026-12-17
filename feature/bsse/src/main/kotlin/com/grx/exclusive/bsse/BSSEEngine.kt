package com.grx.exclusive.bsse

class BSSEngine(
    private val config: BSSEConfig
) {
    private val accumulatorX = PrecisionAccumulator()
    private val accumulatorY = PrecisionAccumulator()

    @Synchronized
    fun process(input: BSSEInput): BSSEOutput {
        // Primeiro calcula e valida os dois eixos sem alterar o estado.
        // O commit só acontece depois que ambos passaram: um eixo que falha
        // não pode alterar o acumulador do outro (contrato testado em
        // failedAxisDoesNotCommitOtherAxis).
        val pendingX = calculateAxis(
            input.deltaInputUnitsX,
            config.axisX,
            accumulatorX
        )

        val pendingY = calculateAxis(
            input.deltaInputUnitsY,
            config.axisY,
            accumulatorY
        )

        val committedX = accumulatorX.push(pendingX.correctedCounts)
        val committedY = accumulatorY.push(pendingY.correctedCounts)

        check(
            committedX == pendingX.accumulatorResult &&
            committedY == pendingY.accumulatorResult
        ) {
            "Estado inesperado dos acumuladores."
        }

        return BSSEOutput(
            x = pendingX.result,
            y = pendingY.result
        )
    }

    @Synchronized
    fun resetGesture() {
        accumulatorX.reset()
        accumulatorY.reset()
    }

    private fun calculateAxis(
        deltaInputUnits: Double,
        calibration: AxisCalibration,
        accumulator: PrecisionAccumulator
    ): PendingAxis {
        val distanceMm =
            deltaInputUnits / calibration.inputUnitsPerMillimeter
        requireFinite(distanceMm, "Distância")

        val virtualCounts = VirtualCPI.countsFromMillimeters(
            distanceMm,
            config.virtualCpi
        )
        requireFinite(virtualCounts, "Contagens virtuais")

        val measuredDegrees =
            virtualCounts * calibration.measuredDegreesPerVirtualCount
        requireFinite(measuredDegrees, "Ângulo medido previsto")

        val compensation = ResolutionCompensation.calculate(
            config.targetDegreesPerMillimeter,
            config.virtualCpi,
            calibration.measuredDegreesPerVirtualCount
        )
        requireFinite(compensation, "Compensação")

        val correctedCounts = virtualCounts * compensation
        requireFinite(correctedCounts, "Contagens corrigidas")

        val accumulated = accumulator.preview(correctedCounts)

        val reconstructedCounts =
            accumulated.whole.toDouble() + accumulated.remainder

        val correctedDegrees =
            reconstructedCounts *
            calibration.measuredDegreesPerVirtualCount
        requireFinite(correctedDegrees, "Ângulo corrigido previsto")

        return PendingAxis(
            result = AxisResult(
                distanceMillimeters = distanceMm,
                virtualCounts = virtualCounts,
                measuredDegrees = measuredDegrees,
                compensation = compensation,
                correctedCounts = correctedCounts,
                emittedCounts = accumulated.whole,
                fractionalRemainder = accumulated.remainder,
                correctedDegrees = correctedDegrees
            ),
            correctedCounts = correctedCounts,
            accumulatorResult = accumulated
        )
    }

    private fun requireFinite(value: Double, label: String) {
        require(value.isFinite()) {
            "$label resultou em valor não finito."
        }
    }

    private data class PendingAxis(
        val result: AxisResult,
        val correctedCounts: Double,
        val accumulatorResult: AccumulatorResult
    )
}
