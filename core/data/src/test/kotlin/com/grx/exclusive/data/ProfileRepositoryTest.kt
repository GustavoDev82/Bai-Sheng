package com.grx.exclusive.data

import com.grx.exclusive.domain.DisplayProfile
import com.grx.exclusive.domain.DisplaySnapshot
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Testes unitários para [ProfileRepository] usando [MemorySharedPreferences].
 */
class ProfileRepositoryTest {

    private lateinit var repo: ProfileRepository

    @Before
    fun setUp() {
        repo = ProfileRepository(MemorySharedPreferences())
    }

    @Test
    fun `save and retrieve low profile`() {
        val profile = DisplayProfile(720, 1600, 480)
        repo.saveLowProfile(profile)

        val retrieved = repo.lowProfile()
        assertEquals(720, retrieved.width)
        assertEquals(1600, retrieved.height)
        assertEquals(480, retrieved.densityDpi)
    }

    @Test
    fun `save and retrieve high profile`() {
        val profile = DisplayProfile(1080, 2400, 560)
        repo.saveHighProfile(profile)

        val retrieved = repo.highProfile()
        assertEquals(1080, retrieved.width)
        assertEquals(2400, retrieved.height)
        assertEquals(560, retrieved.densityDpi)
    }

    @Test
    fun `default low profile is 720x1600 without density`() {
        val defaultProfile = repo.lowProfile()
        assertEquals(720, defaultProfile.width)
        assertEquals(1600, defaultProfile.height)
        assertNull(defaultProfile.densityDpi)
    }

    @Test
    fun `default high profile is 1080x2400 without density`() {
        val defaultProfile = repo.highProfile()
        assertEquals(1080, defaultProfile.width)
        assertEquals(2400, defaultProfile.height)
        assertNull(defaultProfile.densityDpi)
    }

    @Test
    fun `save and retrieve original snapshot`() {
        val snapshot = DisplaySnapshot(
            physicalSize = "1080x2340",
            overrideSize = "1080x2340",
            physicalDensity = 480,
            overrideDensity = 480
        )
        repo.saveOriginal(snapshot)

        val retrieved = repo.originalSnapshot()
        assertNotNull(retrieved)
        assertEquals("1080x2340", retrieved?.physicalSize)
        assertEquals("1080x2340", retrieved?.overrideSize)
        assertEquals(480, retrieved?.physicalDensity)
        assertEquals(480, retrieved?.overrideDensity)
    }

    @Test
    fun `original snapshot with no override returns null for override fields`() {
        val snapshot = DisplaySnapshot(
            physicalSize = "1080x2340",
            overrideSize = null,
            physicalDensity = 480,
            overrideDensity = null
        )
        repo.saveOriginal(snapshot)

        val retrieved = repo.originalSnapshot()
        assertNotNull(retrieved)
        assertEquals(null, retrieved?.overrideSize)
        assertEquals(null, retrieved?.overrideDensity)
    }

    @Test
    fun `original snapshot is null before capture`() {
        assertNull(repo.originalSnapshot())
    }

    @Test
    fun `clear original removes all data`() {
        val snapshot = DisplaySnapshot(
            physicalSize = "1080x2340",
            overrideSize = "1080x2340",
            physicalDensity = 480,
            overrideDensity = 480
        )
        repo.saveOriginal(snapshot)
        assertNotNull(repo.originalSnapshot())

        repo.clearOriginal()
        assertNull(repo.originalSnapshot())
    }

    @Test
    fun `bubble enabled defaults to false`() {
        assertFalse(repo.isBubbleEnabled())
    }

    @Test
    fun `set and get bubble enabled state`() {
        repo.setBubbleEnabled(true)
        assertTrue(repo.isBubbleEnabled())

        repo.setBubbleEnabled(false)
        assertFalse(repo.isBubbleEnabled())
    }

    @Test
    fun `save profiles saves both low and high`() {
        val low = DisplayProfile(720, 1600, 400)
        val high = DisplayProfile(1080, 2400, 500)
        repo.saveProfiles(low, high)

        assertEquals(720, repo.lowProfile().width)
        assertEquals(400, repo.lowProfile().densityDpi)
        assertEquals(1080, repo.highProfile().width)
        assertEquals(500, repo.highProfile().densityDpi)
    }
}
