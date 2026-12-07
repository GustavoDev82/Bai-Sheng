package com.grx.exclusive.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolutionFitTest {
    @Test fun preservesNativeRatioWhenNativeSizeIsPortraitAndPresetIsLandscape() {
        val fitted = ResolutionFit.fitWithin(DisplayProfile(1280, 720), "1080x2400")
        assertEquals(1280, fitted.width)
        assertEquals(576, fitted.height)
        assertTrue(fitted.width <= 1280 && fitted.height <= 720)
    }
    @Test fun preservesNativeRatioWhenBothArePortrait() {
        val fitted = ResolutionFit.fitWithin(DisplayProfile(720, 1280), "1080x2400")
        assertEquals(576, fitted.width)
        assertEquals(1280, fitted.height)
    }
    @Test fun leavesMatchingAspectRatioDimensions() {
        val fitted = ResolutionFit.fitWithin(DisplayProfile(1280, 720), "1920x1080")
        assertEquals(1280, fitted.width)
        assertEquals(720, fitted.height)
    }
}
