package com.grx.exclusive.overlay

import kotlin.test.Test
import kotlin.test.assertEquals

class PcAxisStepperTest {

    private val max = 1080f
    private val center = max * 0.5f

    private fun steps(count: Int, delta: Float, gain: Float = 1f, precision: Float = 1f, antiTremor: Float = 0f): Float {
        val stepper = PcAxisStepper()
        var coord = center
        for (i in 0 until count) {
            coord = stepper.step(
                rawDelta = delta,
                antiTremor = antiTremor,
                gain = gain,
                precision = precision,
                coord = coord,
                minBound = 0f,
                maxBound = max,
                centerReset = center
            ).coord
        }
        return coord
    }

    @Test
    fun `deslocamento é linear com deltas constantes`() {
        val moved = steps(5, delta = 1f) - center
        assertEquals(5f, moved, 1e-4f)
    }

    @Test
    fun `deltas variados somam linearmente`() {
        val stepper = PcAxisStepper()
        var coord = center
        for (d in listOf(1f, 2f, 3f)) {
            coord = stepper.step(d, 0f, 1f, 1f, coord, 0f, max, center).coord
        }
        assertEquals(center + 6f, coord, 1e-4f)
    }

    @Test
    fun `frações são preservadas entre eventos e emitidas uma única vez`() {
        val moved = steps(3, delta = 0.4f) - center
        assertEquals(1f, moved, 1e-4f)
    }

    @Test
    fun `fração carregada não é contada em dobro`() {
        val stepper = PcAxisStepper()
        var moved = 0f
        // 10 eventos de 0.5 devem deslocar exatamente 5, não 7.5
        repeat(10) {
            val step = stepper.step(0.5f, 0f, 1f, 1f, center + moved, 0f, 1080f, 540f)
            moved += step.emitted
        }
        assertEquals(5f, moved, 1e-4f)
    }

    @Test
    fun `ganho e precisão escalam o deslocamento`() {
        val moved = steps(2, delta = 1f, gain = 2f, precision = 1.5f) - center
        assertEquals(6f, moved, 1e-4f)
    }

    @Test
    fun `delta negativo desloca no sentido oposto`() {
        val moved = steps(3, delta = -1f) - center
        assertEquals(-3f, moved, 1e-4f)
    }

    @Test
    fun `reset zera o estado acumulado`() {
        val stepper = PcAxisStepper()
        val coord = stepper.step(2.5f, 0f, 1f, 1f, center, 0f, max, center).coord
        stepper.reset()
        val after = stepper.step(0.5f, 0f, 1f, 1f, coord, 0f, max, center).coord
        assertEquals(coord, after, 1e-4f)
    }

    @Test
    fun `ao cruzar a margem o cursor volta ao centro`() {
        val stepper = PcAxisStepper()
        val nearEdge = max - 100f
        val result = stepper.step(60f, 0f, 1f, 1f, nearEdge, 0f, max, center)
        assertEquals(center, result.coord, 1e-4f)
    }

    @Test
    fun `anti-tremor amortiza o primeiro delta`() {
        val stepper = PcAxisStepper()
        val step = stepper.step(10f, antiTremor = 0.85f, gain = 1f, precision = 1f, coord = center, minBound = 0f, maxBound = max, centerReset = center)
        assertEquals(true, step.filtered < 10f)
    }
}
