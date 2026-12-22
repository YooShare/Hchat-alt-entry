package h.Hchat.ui.miuix

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import h.Hchat.preferences.HchatStorage

internal const val MODULE_UPDATE_CACHE_VERSION_NAME = "cached_version_name"
internal const val MODULE_UPDATE_CACHE_VERSION_CODE = "cached_version_code"
internal const val MODULE_UPDATE_CACHE_NOTES = "cached_release_notes"
internal const val MODULE_UPDATE_CACHE_DOWNLOAD = "cached_download_url"

/** 设置首页常驻的更新提示入口：有缓存的新版本时显示。 */
@Composable
internal fun UpdateEntryCard(context: Context) {
    val activity = context as? Activity
    val prefs = remember { HchatStorage.preferences(context, MODULE_UPDATE_PREFS) }
    val cached = remember { readCachedModuleUpdate(prefs) }
    var showDialog by remember { mutableStateOf(false) }
    if (cached == null || isModuleUpdateIgnored(prefs, cached)) return
    SettingsCard {
        ActionRow(
            title = "发现新版本 " + cached.versionName,
            summary = "点击查看更新内容并下载"
        ) { showDialog = true }
    }
    if (showDialog) {
        ModuleUpdateDialog(
            context = context,
            activity = activity,
            update = cached,
            prefs = prefs,
            onDismiss = { showDialog = false }
        )
    }
}

/** 用户是否已忽略该版本（设置“忽略此版本”后不再提示）。优先按版本名比较，兼容旧的 code 记录。 */
internal fun isModuleUpdateIgnored(prefs: android.content.SharedPreferences, info: ModuleUpdateInfo): Boolean =
    isModuleUpdateIgnored(prefs, info.versionName, info.versionCode)

internal fun isModuleUpdateIgnored(
    prefs: android.content.SharedPreferences,
    versionName: String,
    versionCode: Int
): Boolean {
    val ignoredName = prefs.getString(MODULE_UPDATE_IGNORED_NAME, "").orEmpty().trim()
    if (ignoredName.isNotBlank()) {
        if (ignoredName.equals(versionName.trim(), ignoreCase = true)) return true
        val ignoredCode = moduleVersionCodeFromName(ignoredName)
        return ignoredCode != 0 && ignoredCode == moduleVersionCodeFromName(versionName)
    }
    return prefs.getInt(MODULE_UPDATE_IGNORED_CODE, -1) == versionCode
}

/** 记录忽略版本；同时写版本名与 code，兼容新旧判断。 */
internal fun ignoreModuleUpdate(prefs: android.content.SharedPreferences, info: ModuleUpdateInfo) {
    prefs.edit()
        .putString(MODULE_UPDATE_IGNORED_NAME, info.versionName)
        .putInt(MODULE_UPDATE_IGNORED_CODE, info.versionCode)
        .putBoolean("has_update", false)
        .apply()
}

/** 读取上次检查更新缓存（仅当版本号高于当前安装版本时返回）。 */
internal fun readCachedModuleUpdate(prefs: android.content.SharedPreferences): ModuleUpdateInfo? {
    val code = prefs.getInt(MODULE_UPDATE_CACHE_VERSION_CODE, 0)
    val name = prefs.getString(MODULE_UPDATE_CACHE_VERSION_NAME, "").orEmpty()
    if (name.isBlank()) return null
    val info = ModuleUpdateInfo(
        versionName = name,
        versionCode = code,
        releaseNotes = prefs.getString(MODULE_UPDATE_CACHE_NOTES, "").orEmpty(),
        downloadUrl = prefs.getString(MODULE_UPDATE_CACHE_DOWNLOAD, "").orEmpty()
    )
    return info.takeIf { it.isNewerThanCurrent() }
}

internal fun cacheModuleUpdate(prefs: android.content.SharedPreferences, info: ModuleUpdateInfo) {
    prefs.edit()
        .putString(MODULE_UPDATE_CACHE_VERSION_NAME, info.versionName)
        .putInt(MODULE_UPDATE_CACHE_VERSION_CODE, info.versionCode)
        .putString(MODULE_UPDATE_CACHE_NOTES, info.releaseNotes)
        .putString(MODULE_UPDATE_CACHE_DOWNLOAD, info.downloadUrl)
        .apply()
}
