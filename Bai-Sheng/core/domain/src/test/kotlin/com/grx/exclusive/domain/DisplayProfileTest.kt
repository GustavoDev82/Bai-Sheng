package com.grx.exclusive.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DisplayProfileTest {
    @Test fun acceptsValidProfile() {
        assertEquals(ValidationResult.Valid, DisplayProfile(720, 1600, 320).validate())
    }

    @Test fun rejectsOutOfRangeDimensions() {
        assertIs<ValidationResult.Invalid>(DisplayProfile(100, 1600).validate())
    }

    @Test fun rejectsOutOfRangeDensity() {
        assertIs<ValidationResult.Invalid>(DisplayProfile(720, 1600, 20).validate())
    }
}
