package h.Hchat.ui.miuix

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import h.Hchat.BuildConfig
import h.Hchat.preferences.HchatStorage

/** 检查更新缓存：只在新版本号高于当前安装版本时提示。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModuleUpdateCacheTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = HchatStorage.preferences(context, MODULE_UPDATE_PREFS)

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
    }

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
    }

    @Test
    fun emptyCacheReturnsNull() {
        assertNull(readCachedModuleUpdate(prefs))
    }

    @Test
    fun currentVersionIsNotReportedAsUpdate() {
        cacheModuleUpdate(
            prefs,
            ModuleUpdateInfo(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                releaseNotes = "same",
                downloadUrl = "https://example.com/a.apk"
            )
        )
        assertNull(readCachedModuleUpdate(prefs))
    }

    @Test
    fun newerVersionRoundTrips() {
        val newer = ModuleUpdateInfo(
            versionName = "991231999",
            versionCode = BuildConfig.VERSION_CODE + 1,
            releaseNotes = "修复与优化",
            downloadUrl = "https://example.com/new.apk"
        )
        cacheModuleUpdate(prefs, newer)
        assertEquals(newer, readCachedModuleUpdate(prefs))
    }

    @Test
    fun inheritedSemverCacheIsNotReportedAsDateSeriesUpdate() {
        cacheModuleUpdate(prefs, ModuleUpdateInfo("6.7.11", 1043, "旧版本", "https://example.com/old.apk"))
        assertNull(readCachedModuleUpdate(prefs))
    }

    @Test
    fun ignoringOneDateVersionDoesNotIgnoreAnotherWithZeroCode() {
        ignoreModuleUpdate(prefs, ModuleUpdateInfo("991231998", 0, "notes", "https://example.com/a.apk"))
        assertTrue(isModuleUpdateIgnored(prefs, "991231998", 0))
        assertFalse(isModuleUpdateIgnored(prefs, "991231999", 0))
    }

    @Test
    fun ignoredVersionIsReportedByCodeForLegacyRecord() {
        prefs.edit().putInt(MODULE_UPDATE_IGNORED_CODE, 42).commit()
        assertTrue(isModuleUpdateIgnored(prefs, "6.7.1", 42))
        assertFalse(isModuleUpdateIgnored(prefs, "6.7.2", 41))
    }

    @Test
    fun ignoredVersionUsesNameAcrossDifferentCodeSources() {
        prefs.edit()
            .putString(MODULE_UPDATE_IGNORED_NAME, "6.7.1")
            .putInt(MODULE_UPDATE_IGNORED_CODE, 1033)
            .commit()
        // 同一版本从服务端（1033）或 GitHub（合成 6007001）到达时都算已忽略。
        assertTrue(isModuleUpdateIgnored(prefs, "6.7.1", 1033))
        assertTrue(isModuleUpdateIgnored(prefs, "6.7.1", 6_007_001))
        assertFalse(isModuleUpdateIgnored(prefs, "6.7.2", 6_007_002))
    }

    @Test
    fun ignoreModuleUpdateWritesNameAndClearsHasUpdate() {
        prefs.edit().putBoolean("has_update", true).commit()
        ignoreModuleUpdate(
            prefs,
            ModuleUpdateInfo("6.7.1", 6_007_001, "notes", "https://example.com/a.apk")
        )
        assertEquals("6.7.1", prefs.getString(MODULE_UPDATE_IGNORED_NAME, ""))
        assertEquals(6_007_001, prefs.getInt(MODULE_UPDATE_IGNORED_CODE, 0))
        assertFalse(prefs.getBoolean("has_update", true))
        assertTrue(isModuleUpdateIgnored(prefs, "6.7.1", 1033))
    }

    @Test
    fun unsetIgnoreMatchesNothing() {
        assertFalse(isModuleUpdateIgnored(prefs, "9.9.9", BuildConfig.VERSION_CODE + 1))
    }

    @Test
    fun blankVersionNameIsIgnored() {
        cacheModuleUpdate(
            prefs,
            ModuleUpdateInfo(
                versionName = "",
                versionCode = BuildConfig.VERSION_CODE + 5,
                releaseNotes = "",
                downloadUrl = ""
            )
        )
        assertNull(readCachedModuleUpdate(prefs))
    }
}
