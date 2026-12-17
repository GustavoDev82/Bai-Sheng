package com.grx.exclusive.overlay

import com.grx.exclusive.bsse.PrecisionAccumulator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Matemática pura do gesto do overlay de sensibilidade.
 * Sem dependências de Android para permitir testes unitários JVM.
 */

class OneEuroFilter1D(
    private val minCutoff: Double = 1.6,
    private val beta: Double = 0.035,
    private val dCutoff: Double = 1.0
) {
    private var prevValue: Double? = null
    private var prevDerivative: Double = 0.0
    private var lastTimestampNs: Long? = null

    fun reset() {
        prevValue = null
        prevDerivative = 0.0
        lastTimestampNs = null
    }

    fun filter(value: Double, timestampNs: Long): Double {
        if (!value.isFinite()) return prevValue ?: 0.0

        val prevTs = lastTimestampNs
        lastTimestampNs = timestampNs
        val xPrev = prevValue
        if (prevTs == null || xPrev == null || timestampNs <= prevTs) {
            prevValue = value
            return value
        }

        val dt = ((timestampNs - prevTs).coerceAtLeast(1L)) / 1_000_000_000.0
        val rawDerivative = (value - xPrev) / dt
        val alphaD = smoothingAlpha(dt, dCutoff)
        val dxHat = alphaD * rawDerivative + (1.0 - alphaD) * prevDerivative
        prevDerivative = dxHat

        val cutoff = minCutoff + beta * abs(dxHat)
        val alpha = smoothingAlpha(dt, cutoff)
        val xHat = alpha * value + (1.0 - alpha) * xPrev
        prevValue = xHat
        return xHat
    }

    private fun smoothingAlpha(dt: Double, cutoff: Double): Double {
        val tau = 1.0 / (2.0 * PI * cutoff.coerceAtLeast(0.01))
        return 1.0 / (1.0 + tau / dt)
    }
}

fun applyDirectionalSnap(
    dx: Float,
    dy: Float,
    coneDegrees: Float = 20.0f,
    crossAttenuation: Float = 0.20f
): Pair<Float, Float> {
    if (!dx.isFinite() || !dy.isFinite()) return 0f to 0f
    val mag = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (mag < 0.001f) return dx to dy

    val angleDeg = (atan2(abs(dy).toDouble(), abs(dx).toDouble()) * 180.0 / PI).toFloat()
    val cone = coneDegrees.coerceIn(1f, 40f)
    val crossFactor = crossAttenuation.coerceIn(0f, 1f)

    if (angleDeg <= cone) {
        val weight = 1f - (angleDeg / cone)
        val scaleY = 1f - weight * (1f - crossFactor)
        return dx to (dy * scaleY)
    }

    if (angleDeg >= 90f - cone) {
        val weight = 1f - ((90f - angleDeg) / cone)
        val scaleX = 1f - weight * (1f - crossFactor)
        return (dx * scaleX) to dy
    }

    return dx to dy
}

data class AxisStep(
    val filtered: Float,
    val emitted: Float,
    val coord: Float
)

/**
 * Converte o delta filtrado de um eixo no deslocamento do cursor.
 *
 * O acumulador retém a fração residual do evento e emite apenas a parte
 * inteira produzida NESTE evento (estilo Bresenham); a fração é somada nos
 * eventos seguintes. Somar também o remainder ao passo — como fazia o código
 * original — contava a fração carregada em dobro e inflava o deslocamento.
 */
class PcAxisStepper {

    private val accumulator = PrecisionAccumulator()
    private var prevSmoothed = 0f

    fun reset() {
        accumulator.reset()
        prevSmoothed = 0f
    }

    fun step(
        rawDelta: Float,
        antiTremor: Float,
        gain: Float,
        precision: Float,
        coord: Float,
        minBound: Float,
        maxBound: Float,
        centerReset: Float
    ): AxisStep {
        val speed = abs(rawDelta)
        val adaptiveBoost = ((speed - 2f) / 18f).coerceIn(0f, 0.30f)
        val alpha = ((1f - antiTremor * 0.75f) + adaptiveBoost).coerceIn(0.35f, 1.0f)
        val filtered = prevSmoothed + alpha * (rawDelta - prevSmoothed)
        prevSmoothed = filtered

        val scaledDelta = (filtered * gain * precision).toDouble()
        val acc = try {
            accumulator.push(scaledDelta)
        } catch (_: IllegalArgumentException) {
            accumulator.reset()
            accumulator.push(scaledDelta.coerceIn(-10000.0, 10000.0))
        }

        val emitted = acc.whole.toFloat()

        val margin = 48f
        var nextCoord = coord + emitted

        if (nextCoord <= minBound + margin || nextCoord >= maxBound - margin) {
            nextCoord = centerReset.coerceIn(minBound + margin, maxBound - margin)
        } else {
            nextCoord = nextCoord.coerceIn(minBound, maxBound)
        }

        return AxisStep(filtered = filtered, emitted = emitted, coord = nextCoord)
    }
}
