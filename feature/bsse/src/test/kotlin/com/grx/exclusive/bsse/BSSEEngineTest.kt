package com.grx.exclusive.bsse

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BSSEEngineTest {

    private fun createEngine(): BSSEEngine {
        return BSSEEngine(
            BSSEConfig(
                virtualCpi = 800.0,
                targetCm360 = 20.0,
                axisX = AxisCalibration(4.0, 0.05),
                axisY = AxisCalibration(4.0, 0.05)
            )
        )
    }

    @Test
    fun convertsMillimetersToVirtualCounts() {
        assertEquals(
            800.0,
            VirtualCPI.countsFromMillimeters(25.4, 800.0),
            1e-9
        )
    }

    @Test
    fun calculatesCm360Reference() {
        val config = BSSEConfig(
            800.0, 20.0,
            AxisCalibration(4.0, 0.05),
            AxisCalibration(4.0, 0.05)
        )
        assertEquals(1.8, config.targetDegreesPerMillimeter, 1e-9)
    }

    @Test
    fun compensatesMeasuredAngularGain() {
        val config = BSSEConfig(
            800.0, 20.0,
            AxisCalibration(4.0, 0.05),
            AxisCalibration(4.0, 0.05)
        )

        val result = ResolutionCompensation.calculate(
            config.targetDegreesPerMillimeter,
            800.0,
            0.05
        )
        assertEquals(1.143, result, 0.001)
    }

    @Test
    fun convertsMovementAndPreservesAngularTarget() {
        val result = createEngine().process(BSSEInput(40.0, 40.0))

        assertEquals(10.0, result.x.distanceMillimeters, 1e-9)
        assertEquals(18.0, result.x.correctedDegrees, 1e-9)
        assertEquals(18.0, result.y.correctedDegrees, 1e-9)
    }

    @Test
    fun preservesFractionalMovement() {
        val accumulator = PrecisionAccumulator()

        val first = accumulator.push(0.4)
        val second = accumulator.push(0.4)
        val third = accumulator.push(0.4)

        assertEquals(0L, first.whole)
        assertEquals(0L, second.whole)
        assertEquals(1L, third.whole)
        assertEquals(0.2, third.remainder, 1e-9)
    }

    @Test
    fun preservesNegativeFractionalMovement() {
        val accumulator = PrecisionAccumulator()

        accumulator.push(-0.4)
        val result = accumulator.push(-0.4)

        assertEquals(0L, result.whole)
        assertEquals(-0.8, result.remainder, 1e-9)
    }

    @Test
    fun resetClearsFractionalRemainder() {
        val accumulator = PrecisionAccumulator()

        accumulator.push(0.75)
        accumulator.reset()

        assertEquals(0.0, accumulator.currentRemainder(), 1e-9)
    }

    @Test
    fun rejectsAccumulatorOverflowWithoutChangingState() {
        val accumulator = PrecisionAccumulator()
        accumulator.push(0.25)

        assertFailsWith<IllegalArgumentException> {
            accumulator.push(Double.MAX_VALUE)
        }

        assertEquals(0.25, accumulator.currentRemainder(), 1e-9)
    }

    @Test
    fun rejectsValuesOutsideExactDoubleIntegerRangeWithoutChangingState() {
        val accumulator = PrecisionAccumulator()
        accumulator.push(0.25)

        val exactIntegerLimit = 9.007199254740992E15

        assertFailsWith<IllegalArgumentException> {
            accumulator.push(exactIntegerLimit)
        }

        assertEquals(0.25, accumulator.currentRemainder(), 1e-9)

        assertFailsWith<IllegalArgumentException> {
            accumulator.push(-exactIntegerLimit)
        }

        assertEquals(0.25, accumulator.currentRemainder(), 1e-9)
    }

    @Test
    fun rejectsInvalidCpi() {
        assertFailsWith<IllegalArgumentException> {
            VirtualCPI.countsFromMillimeters(10.0, 0.0)
        }
    }

    @Test
    fun rejectsNonFiniteInput() {
        assertFailsWith<IllegalArgumentException> {
            BSSEInput(Double.NaN, 10.0)
        }
    }

    @Test
    fun rejectsInvalidDerivedCm360Reference() {
        assertFailsWith<IllegalArgumentException> {
            BSSEConfig(
                800.0,
                Double.MIN_VALUE,
                AxisCalibration(4.0, 0.05),
                AxisCalibration(4.0, 0.05)
            )
        }
    }

    @Test
    fun rejectsVirtualCpiOverflow() {
        assertFailsWith<IllegalArgumentException> {
            VirtualCPI.countsFromMillimeters(Double.MAX_VALUE, 800.0)
        }
    }

    @Test
    fun rejectsInvalidCompensationResult() {
        assertFailsWith<IllegalArgumentException> {
            ResolutionCompensation.calculate(
                Double.MAX_VALUE,
                Double.MIN_VALUE,
                Double.MIN_VALUE
            )
        }
    }

    @Test
    fun failedAxisDoesNotCommitOtherAxis() {
        val config = BSSEConfig(
            virtualCpi = 800.0,
            targetCm360 = 20.0,
            axisX = AxisCalibration(1.0, 0.05),
            axisY = AxisCalibration(1.0, 0.05)
        )

        val engine = BSSEngine(config)
        val reference = BSSEEngine(config)

        assertFailsWith<IllegalArgumentException> {
            engine.process(BSSEInput(1.0, Double.MAX_VALUE))
        }

        val afterFailure = engine.process(BSSEInput(1.0, 0.0))
        val expected = reference.process(BSSEInput(1.0, 0.0))

        assertEquals(expected.x.emittedCounts, afterFailure.x.emittedCounts)
        assertEquals(
            expected.x.fractionalRemainder,
            afterFailure.x.fractionalRemainder,
            1e-9
        )
    }

}
