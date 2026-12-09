package com.grx.exclusive.bsse

data class AccumulatorResult(
    val whole: Long,
    val remainder: Double
)

class PrecisionAccumulator {
    private var remainder = 0.0

    fun preview(value: Double): AccumulatorResult {
        require(value.isFinite()) {
            "Valor do acumulador deve ser finito."
        }

        val accumulated = remainder + value

        require(accumulated.isFinite()) {
            "Overflow no acumulador."
        }

        // Double representa inteiros consecutivos exatamente até 2^53.
        // O limite é exclusivo para evitar perda de precisão.
        val exactIntegerLimit = 9.007199254740992E15

        require(
            accumulated > -exactIntegerLimit &&
            accumulated < exactIntegerLimit
        ) {
            "Valor excede o intervalo de precisão inteira exata do Double."
        }

        val whole = accumulated.toLong()
        val nextRemainder = accumulated - whole.toDouble()

        check(
            nextRemainder.isFinite() &&
            nextRemainder > -1.0 &&
            nextRemainder < 1.0
        ) {
            "Estado fracionário inválido."
        }

        return AccumulatorResult(whole, nextRemainder)
    }

    fun push(value: Double): AccumulatorResult {
        val result = preview(value)
        remainder = result.remainder
        return result
    }

    fun reset() {
        remainder = 0.0
    }

    fun currentRemainder(): Double = remainder
}
