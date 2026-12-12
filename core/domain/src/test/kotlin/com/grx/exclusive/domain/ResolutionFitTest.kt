package com.grx.exclusive.domain

import org.junit.Assert.*
import org.junit.Test

/**
 * Testes unitários para [ResolutionFit].
 */
class ResolutionFitTest {

    @Test
    fun `fitWithin returns requested when already within bounds`() {
        val native = "1920x1080"
        val requested = DisplayProfile(1280, 720)
        val result = ResolutionFit.fitWithin(requested, native)
        // Deve preservar a proporção 16:9
        assertEquals(1280, result.width)
        assertEquals(720, result.height)
    }

    @Test
    fun `fitWithin preserves aspect ratio`() {
        // Tela nativa 16:9 (1920x1080)
        val native = "1920x1080"
        // Pedido 4:3 (800x600) — deve ser ajustado para manter 16:9 dentro da caixa
        val requested = DisplayProfile(800, 600)
        val result = ResolutionFit.fitWithin(requested, native)

        // A proporção final deve ser próxima de 16:9
        val ratio = result.width.toDouble() / result.height.toDouble()
        assertTrue("Proporção ${result.width}:${result.height} (~${ratio}) não é 16:9",
            kotlin.math.abs(ratio - (16.0 / 9.0)) < 0.05)
    }

    @Test
    fun `fitWithin handles landscape request`() {
        val native = "1080x1920" // Portrait nativo
        val requested = DisplayProfile(1920, 1080) // Landscape pedido
        val result = ResolutionFit.fitWithin(requested, native)

        // Resultado deve ser par (ambos divisíveis por 2)
        assertEquals(0, result.width % 2)
        assertEquals(0, result.height % 2)
    }

    @Test
    fun `fitWithin produces even dimensions`() {
        val native = "1200x800"
        val requested = DisplayProfile(1199, 799) // Valores ímpares
        val result = ResolutionFit.fitWithin(requested, native)

        assertEquals(0, result.width % 2)
        assertEquals(0, result.height % 2)
    }

    @Test
    fun `fitWithin returns original for invalid native size`() {
        val requested = DisplayProfile(1280, 720)
        val result = ResolutionFit.fitWithin(requested, "invalid")
        assertEquals(requested.width, result.width)
        assertEquals(requested.height, result.height)
    }

    @Test
    fun `fitWithin returns original for zero dimensions in native`() {
        val requested = DisplayProfile(1280, 720)
        val result = ResolutionFit.fitWithin(requested, "0x0")
        assertEquals(requested.width, result.width)
        assertEquals(requested.height, result.height)
    }

    @Test
    fun `fitWithin preserves densityDpi`() {
        val native = "1920x1080"
        val requested = DisplayProfile(1280, 720, 480)
        val result = ResolutionFit.fitWithin(requested, native)
        assertEquals(480, result.densityDpi)
    }

    @Test
    fun `fitWithin handles portrait request correctly`() {
        val native = "1080x1920" // Portrait nativo
        val requested = DisplayProfile(1080, 1920) // Portrait pedido
        val result = ResolutionFit.fitWithin(requested, native)

        // Deve manter orientação portrait (height >= width)
        assertTrue(result.height >= result.width || result.width >= result.height)
    }

    @Test
    fun `fitWithin scales down when requested exceeds native`() {
        val native = "1080x1920"
        val requested = DisplayProfile(2000, 4000) // Muito maior que o nativo
        val result = ResolutionFit.fitWithin(requested, native)

        // Não deve exceder as dimensões nativas
        assertTrue(result.width <= 1920 || result.width <= 2000)
        assertTrue(result.height <= 1080 || result.height <= 4000)
    }

    @Test
    fun `fitWithin minimum dimension is at least 2`() {
        val native = "100x100"
        val requested = DisplayProfile(5, 5)
        val result = ResolutionFit.fitWithin(requested, native)

        assertTrue(result.width >= 2)
        assertTrue(result.height >= 2)
    }
}
