package com.grx.exclusive.domain

import kotlin.test.assertIs

import org.junit.Assert.*
import org.junit.Test

/**
 * Testes unitários para [DisplayProfile].
 */
class DisplayProfileTest {

    @Test
    fun `valid profile with all fields`() {
        val profile = DisplayProfile(1280, 720, 480)
        assertEquals(1280, profile.width)
        assertEquals(720, profile.height)
        assertEquals(480, profile.densityDpi)
    }

    @Test
    fun `valid profile without density`() {
        val profile = DisplayProfile(1920, 1080)
        assertEquals(null, profile.densityDpi)
    }

    @Test
    fun `validate returns Valid for acceptable dimensions`() {
        val profile = DisplayProfile(1280, 720)
        val result = profile.validate()
        assertTrue(result is ValidationResult.Valid)
    }

    @Test
    fun `validate rejects width below minimum`() {
        val profile = DisplayProfile(319, 720)
        val result = profile.validate()
        assertIs<ValidationResult.Invalid>(result)
        assertTrue(result.toString().contains("Largura e altura devem estar entre 320"))
    }

    @Test
    fun `validate rejects width above maximum`() {
        val profile = DisplayProfile(10001, 720)
        val result = profile.validate()
        assertIs<ValidationResult.Invalid>(result)
    }

    @Test
    fun `validate rejects height below minimum`() {
        val profile = DisplayProfile(1280, 319)
        val result = profile.validate()
        assertIs<ValidationResult.Invalid>(result)
    }

    @Test
    fun `validate rejects height above maximum`() {
        val profile = DisplayProfile(1280, 10001)
        val result = profile.validate()
        assertIs<ValidationResult.Invalid>(result)
    }

    @Test
    fun `validate rejects DPI below minimum`() {
        val profile = DisplayProfile(1280, 720, 79)
        val result = profile.validate()
        assertIs<ValidationResult.Invalid>(result)
        assertTrue(result.toString().contains("DPI deve estar entre 80"))
    }

    @Test
    fun `validate rejects DPI above maximum`() {
        val profile = DisplayProfile(1280, 720, 1001)
        val result = profile.validate()
        assertIs<ValidationResult.Invalid>(result)
    }

    @Test
    fun `validate accepts boundary values`() {
        // Width/height boundaries
        var p = DisplayProfile(320, 320)
        assertTrue(p.validate() is ValidationResult.Valid)

        p = DisplayProfile(10000, 10000)
        assertTrue(p.validate() is ValidationResult.Valid)

        // DPI boundaries
        p = DisplayProfile(1280, 720, 80)
        assertTrue(p.validate() is ValidationResult.Valid)

        p = DisplayProfile(1280, 720, 1000)
        assertTrue(p.validate() is ValidationResult.Valid)
    }

    @Test
    fun `sizeArgument returns correct format`() {
        val profile = DisplayProfile(1280, 720)
        assertEquals("1280x720", profile.sizeArgument())
    }

    @Test
    fun `sizeArgument with dpi still returns size only`() {
        val profile = DisplayProfile(1920, 1080, 560)
        assertEquals("1920x1080", profile.sizeArgument())
    }
}
