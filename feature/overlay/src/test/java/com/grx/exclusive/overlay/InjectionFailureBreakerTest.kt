package com.grx.exclusive.overlay

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InjectionFailureBreakerTest {

    @Test
    fun `dispara exatamente no limite de falhas consecutivas`() {
        val breaker = InjectionFailureBreaker(limit = 3)

        assertFalse(breaker.recordFailure())
        assertFalse(breaker.recordFailure())
        assertTrue(breaker.recordFailure())
        assertTrue(breaker.isTripped())
        assertEquals(3, breaker.failureCount())
    }

    @Test
    fun `sucesso entre falhas zera a contagem`() {
        val breaker = InjectionFailureBreaker(limit = 3)

        assertFalse(breaker.recordFailure())
        assertFalse(breaker.recordFailure())
        breaker.recordSuccess()

        assertFalse(breaker.recordFailure())
        assertFalse(breaker.isTripped())
        assertEquals(1, breaker.failureCount())
    }

    @Test
    fun `reset volta ao estado inicial`() {
        val breaker = InjectionFailureBreaker(limit = 1)

        assertTrue(breaker.recordFailure())
        breaker.reset()

        assertFalse(breaker.isTripped())
        assertEquals(0, breaker.failureCount())
    }

    @Test
    fun `limite padrao exige falhas repetidas antes de disparar`() {
        val breaker = InjectionFailureBreaker()

        repeat(InjectionFailureBreaker.DEFAULT_LIMIT - 1) {
            assertFalse(breaker.recordFailure())
        }
        assertTrue(breaker.recordFailure())
    }
}
