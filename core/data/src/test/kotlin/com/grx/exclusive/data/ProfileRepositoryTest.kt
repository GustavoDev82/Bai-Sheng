package com.grx.exclusive.data

import com.grx.exclusive.domain.DisplayProfile
import com.grx.exclusive.domain.DisplaySnapshot
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * Testes unitários para [ProfileRepository] usando um FileProvider
 * simulado via System property.
 */
class ProfileRepositoryTest {

    /** Cria um diretório temporário para as SharedPreferences. */
    private fun createTempDir(): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "bai_sheng_test_${System.currentTimeMillis()}")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** AndroidContext fake mínimo — apenas getSharedPreferences funciona. */
    private class FakeContext(private val baseDir: File) : android.content.Context() {
        override fun getSharedPreferences(name: String?, mode: Int): android.content.SharedPreferences {
            val prefsFile = File(baseDir, "$name.xml")
            // Usamos SharedPreferences padrão do Android via MemorySharedPreferences
            return MemorySharedPreferences(prefsFile)
        }

        override fun getApplicationContext(): android.content.Context = this
        override fun getFilesDir(): File = baseDir
        override fun getCacheDir(): File = File(baseDir, "cache")
        override fun getDatabasePath(name: String?): File = File(baseDir, "databases/$name")
        override fun openFileOutput(name: String?, mode: Int): java.io.FileOutputStream =
            java.io.FileOutputStream(File(baseDir, name))
        override fun getResources(): android.content.res.Resources? = null
        override fun getPackageManager(): android.content.pm.PackageManager? = null
        override fun getContentResolver(): android.content.ContentResolver? = null
        override fun getMainLooper(): android.os.Looper? = null
        override fun getSystemService(name: String)? = null
        override fun checkPermission(permissionName: String?, processId: Int, ownerUid: Int): Int = 0
        override fun checkCallingPermission(permission: String?): Int = 0
        override fun enforcePermission(holder: android.content.IContentProvider?, callerUid: Int, callerPid: Int, message: String?) {}
        override fun revokeUriPermission(uri: android.net.Uri?, mode: Int) {}
        override fun revokeUriPermission(user: android.content.UserHandle?, uri: android.net.Uri?, mode: Int) {}
        override fun grantUriPermission(toWho: String?, uri: android.net.Uri?, mode: Int) {}
        override fun grantUriPermission(toWho: android.content.ComponentName?, uri: android.net.Uri?, mode: Int) {}
        override fun obtainStyledAttributes(attrs: IntArray?, resId: Int, defStyleAttr: Int, defStyleRes: Int): android.content.res.TypedArray? = null
        override fun obtainStyledAttributes(attrs: IntArray?): android.content.res.TypedArray? = null
        override fun obtainStyledAttributes(attribs: android.util.AttributeSet?, attrs: IntArray?, defStyleAttr: Int, defStyleRes: Int): android.content.res.TypedArray? = null
        override fun getVersion(): Int = 0
        override fun toString(): String = "FakeContext"
        override fun getNoBackupFilesDir(): File = baseDir
        override fun getExternalFilesDirs(type: String?): MutableList<File> = mutableListOf()
        override fun getObbDir(): File = baseDir
        override fun getObbDirs(): MutableList<File> = mutableListOf()
        override fun getExternalCacheDirs(): Array<File> = arrayOf()
        override fun getExternalFilesDirs(type: String?): Array<File> = arrayOf()
        override fun getCodeCacheDir(): File = baseDir
        override fun getNoBackupFilesDir(): File = baseDir
        override fun startForegroundService(intent: android.content.Intent?): ComponentName? = null
        override fun bindService(service: android.content.Intent?, connection: android.content.ServiceConnection?, flags: Int): Boolean = false
        override fun unbindService(connection: android.content.ServiceConnection?) {}
        override fun createPackageContext(packageName: String?, flags: Int): android.content.Context? = null
    }

    private lateinit var repo: ProfileRepository
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = createTempDir()
        repo = ProfileRepository(FakeContext(tempDir))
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
