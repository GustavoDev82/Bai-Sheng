package com.grx.exclusive.overlay

import java.util.concurrent.atomic.AtomicInteger

/**
 * Circuit breaker de injeção de toque.
 *
 * Enquanto a área de toques está ativa, ela consome todos os eventos do
 * aparelho e o usuário só recupera o controle se a injeção via Shizuku
 * funcionar. Se a injeção falhar em sequência, o breaker dispara e o
 * controlador devolve o toque físico ao usuário removendo a área.
 *
 * [recordFailure] retorna true exatamente quando o limite é atingido.
 */
class InjectionFailureBreaker(private val limit: Int = DEFAULT_LIMIT) {

    private val failures = AtomicInteger(0)

    /** Registra uma falha. Retorna true quando o breaker dispara. */
    fun recordFailure(): Boolean = failures.incrementAndGet() >= limit

    /** Registra sucesso de injeção, zerando a contagem. */
    fun recordSuccess() {
        failures.set(0)
    }

    fun isTripped(): Boolean = failures.get() >= limit

    fun failureCount(): Int = failures.get()

    fun reset() {
        failures.set(0)
    }

    companion object {
        const val DEFAULT_LIMIT = 15
    }
}
