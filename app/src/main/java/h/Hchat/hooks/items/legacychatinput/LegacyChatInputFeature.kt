package h.Hchat.hooks.items.legacychatinput

import h.Hchat.hooks.core.HookCallback
import h.Hchat.hooks.core.HookParam
import h.Hchat.hooks.core.BaseFeature
import h.Hchat.hooks.core.FeatureContext
import h.Hchat.hooks.core.HookRegistry
import h.Hchat.utils.KavaReflector

class LegacyChatInputFeature : BaseFeature() {
    override fun featureId(): String = ID

    override fun name(): String = "恢复旧版聊天输入框"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(LegacyChatInputSettingsProvider())
    }

    override fun onFeatureInstall(context: FeatureContext) {
        val loadPackageParam = context.loadPackageParam()
        val packageName = loadPackageParam.packageName ?: return
        if (!packageName.startsWith(WECHAT_PACKAGE_PREFIX)) return
        if (loadPackageParam.processName != null && loadPackageParam.processName != packageName) return

        val versionCode = runCatching {
            context.hostContext().packageManager.getPackageInfo(packageName, 0).versionCode
        }.getOrElse {
            logError("读取微信版本失败，旧版输入框 Hook 未安装", it)
            return
        }
        val spec = LegacyChatInputPolicy.specFor(versionCode) ?: return

        val classLoader = context.hostClassLoader()
        val configManagerClass = KavaReflector.loadClass(spec.configManagerClassName, classLoader)
        val configBaseClass = KavaReflector.loadClass(spec.configBaseClassName, classLoader)
        val inputBarConfigClass = KavaReflector.loadClass(
            spec.inputBarConfigClassName,
            classLoader
        )
        if (configManagerClass == null || configBaseClass == null || inputBarConfigClass == null) {
            logError("微信 8.0.80 输入栏配置类未找到，旧版输入框 Hook 未安装", null)
            return
        }
        if (!configBaseClass.isAssignableFrom(inputBarConfigClass)) {
            logError("输入栏配置类与配置读取方法参数不匹配，旧版输入框 Hook 未安装", null)
            return
        }

        val readMethods = runCatching {
            KavaReflector.declaredMethods(configManagerClass).filter { method ->
                method.name == spec.configReadMethod &&
                    method.returnType == Integer.TYPE &&
                    method.parameterTypes.contentEquals(arrayOf(configBaseClass))
            }
        }.getOrElse {
            logError("定位微信输入栏配置读取方法失败", it)
            return
        }
        val readMethod = readMethods.singleOrNull() ?: run {
            logError(
                "微信输入栏配置读取方法不唯一或不存在: " +
                    "${spec.configManagerClassName}#${spec.configReadMethod}(${configBaseClass.name}):int",
                null
            )
            return
        }
        val preferences = LegacyChatInputSettings.preferences(context.hostContext())

        runCatching {
            HookRegistry.get().hook(readMethod, object : HookCallback {
                override fun before(param: HookParam) {
                    val config = param.args?.firstOrNull() ?: return
                    val enabled = preferences.getBoolean(
                        LegacyChatInputSettings.KEY_ENABLE,
                        LegacyChatInputSettings.DEFAULT_ENABLE
                    )
                    if (LegacyChatInputPolicy.shouldForceLegacy(
                            enabled = enabled,
                            versionCode = versionCode,
                            configClassName = config.javaClass.name
                        )
                    ) {
                        param.result = 0
                    }
                }
            })
        }.onFailure {
            logError("安装微信原生旧版输入栏配置 Hook 失败", it)
        }
    }

    companion object {
        const val ID = "restore_legacy_chat_input"

        private const val WECHAT_PACKAGE_PREFIX = "com.tencent.mm"
    }
}

internal object LegacyChatInputPolicy {
    const val TARGET_VERSION_CODE = 3220
    const val PLAY_VERSION_CODE = 3204
    const val INPUT_BAR_CONFIG_CLASS_NAME =
        "com.tencent.mm.repairer.config.chatting.RepairerConfigInputBarVoiceInput"

    private const val LEGACY_CONFIG_MANAGER_CLASS = "tc2.e"
    private const val LEGACY_CONFIG_BASE_CLASS = "ee5.e"
    private const val PLAY_CONFIG_MANAGER_CLASS = "wd2.e"
    private const val PLAY_CONFIG_BASE_CLASS = "jf5.e"

    data class Spec(
        val configManagerClassName: String,
        val configBaseClassName: String,
        val inputBarConfigClassName: String,
        val configReadMethod: String
    )

    private val legacySpec = Spec(
        LEGACY_CONFIG_MANAGER_CLASS,
        LEGACY_CONFIG_BASE_CLASS,
        INPUT_BAR_CONFIG_CLASS_NAME,
        "c"
    )
    private val playSpec = Spec(
        PLAY_CONFIG_MANAGER_CLASS,
        PLAY_CONFIG_BASE_CLASS,
        INPUT_BAR_CONFIG_CLASS_NAME,
        "c"
    )

    fun specFor(versionCode: Int): Spec? = when (versionCode) {
        TARGET_VERSION_CODE -> legacySpec
        PLAY_VERSION_CODE -> playSpec
        else -> null
    }

    fun shouldForceLegacy(enabled: Boolean, versionCode: Int, configClassName: String): Boolean =
        enabled &&
            specFor(versionCode)?.inputBarConfigClassName == configClassName
}
