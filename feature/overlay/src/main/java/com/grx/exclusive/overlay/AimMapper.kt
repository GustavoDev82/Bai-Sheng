package com.grx.exclusive.overlay

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Perfil de mira estilo emulador.
 *
 * [fingerPxPer360] é quantos pixels de arraste do dedo correspondem a uma
 * volta completa (360°) da mira. Valor menor = mira mais rápida.
 * [gamePxPer360] é a referência de velocidade do jogo no ponto de calibração
 * (baseline onde a escala vale 1).
 */
data class AimProfile(
    val fingerPxPer360: Float = DEFAULT_FINGER_PX_PER_360,
    val gamePxPer360: Float = DEFAULT_GAME_PX_PER_360,
    val axisLockEnterDegrees: Float = 20f,
    val axisLockExitDegrees: Float = 30f
) {
    init {
        require(fingerPxPer360 > 0f) { "fingerPxPer360 deve ser positivo" }
        require(gamePxPer360 > 0f) { "gamePxPer360 deve ser positivo" }
    }

    companion object {
        const val DEFAULT_FINGER_PX_PER_360 = 320f
        const val DEFAULT_GAME_PX_PER_360 = 320f
    }
}

/**
 * Converte deltas de arraste do dedo em deltas de mira:
 *
 * 1. Axis-lock com histerese: quando o gesto é predominantemente horizontal
 *    (ou vertical), o eixo é travado para eliminar drift diagonal. O eixo
 *    entra com um cone apertado ([AimProfile.axisLockEnterDegrees]) e só sai
 *    com um cone mais largo ([AimProfile.axisLockExitDegrees]) — a diferença
 *    entre os dois impede oscilação na borda.
 * 2. Escala px/360°: mapped = delta * (gamePxPer360 / fingerPxPer360).
 */
class AimMapper(private var profile: AimProfile = AimProfile()) {

    enum class Axis { NONE, X, Y }

    var lockedAxis: Axis = Axis.NONE
        private set

    fun configure(profile: AimProfile) {
        this.profile = profile
    }

    fun currentProfile(): AimProfile = profile

    /** Libera o travamento de eixo (início/fim de stroke). */
    fun reset() {
        lockedAxis = Axis.NONE
    }

    /**
     * Mapeia um delta do dedo (px) para o delta de mira (px).
     * Delta nulo preserva o estado do lock.
     */
    fun map(dx: Float, dy: Float): Pair<Float, Float> {
        if (!dx.isFinite() || !dy.isFinite()) return 0f to 0f
        if (dx == 0f && dy == 0f) return 0f to 0f

        val axis = resolveAxis(dx, dy)
        val (lockedDx, lockedDy) = when (axis) {
            Axis.X -> dx to 0f
            Axis.Y -> 0f to dy
            Axis.NONE -> dx to dy
        }

        val scale = profile.gamePxPer360 / profile.fingerPxPer360
        return (lockedDx * scale) to (lockedDy * scale)
    }

    private fun resolveAxis(dx: Float, dy: Float): Axis {
        val magnitude = hypot(dx.toDouble(), dy.toDouble())
        if (magnitude < 0.001) return lockedAxis

        // 0° = horizontal puro; 90° = vertical puro.
        val angleDeg =
            Math.toDegrees(atan2(abs(dy).toDouble(), abs(dx).toDouble())).toFloat()
        val enter = profile.axisLockEnterDegrees.coerceIn(1f, 44f)
        val exit = profile.axisLockExitDegrees.coerceIn(enter + 1f, 45f)

        lockedAxis = when (lockedAxis) {
            Axis.X -> if (angleDeg > exit) Axis.NONE else Axis.X
            Axis.Y -> if (angleDeg < 90f - exit) Axis.NONE else Axis.Y
            Axis.NONE -> when {
                angleDeg <= enter -> Axis.X
                angleDeg >= 90f - enter -> Axis.Y
                else -> Axis.NONE
            }
        }
        return lockedAxis
    }
}
