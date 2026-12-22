package h.Hchat.hooks.items.emojilimit

import h.Hchat.dexkit.DexMethodCache
import h.Hchat.dexkit.locators.ChatLocators
import h.Hchat.hooks.api.core.WeChatApis
import h.Hchat.hooks.core.BaseFeature
import h.Hchat.hooks.core.DexInstallScheduler
import h.Hchat.hooks.core.FeatureContext
import h.Hchat.hooks.core.HookCallback
import h.Hchat.hooks.core.HookParam
import h.Hchat.hooks.core.HookRegistry
import h.Hchat.ui.FeatureSettingsProvider
import h.Hchat.ui.SimpleFeatureSettingsProvider
import h.Hchat.utils.HLog
import h.Hchat.utils.KavaReflector
import java.lang.reflect.Method
import java.lang.reflect.Modifier

class EmojiCollectionLimitFeature : BaseFeature() {
    override fun featureId() = ID
    override fun name() = "扩展表情收藏上限"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(object : SimpleFeatureSettingsProvider(
            ID, name(), "将本机收藏上限提高到 5000", FeatureSettingsProvider.CATEGORY_PRACTICAL
        ) {})
    }

    override fun onFeatureInstall(context: FeatureContext) {
        val version = WeChatApis.version()?.current() ?: return
        if (version.packageName != "com.tencent.mm" || version.versionName != "8.0.80" ||
            version.versionCode !in SUPPORTED_VERSION_CODES
        ) return

        // Install the hook on supported hosts so the switch can take effect during this process.
        DexInstallScheduler.schedule(ID, name()) { installLimitHook(context) }
    }

    private fun installLimitHook(context: FeatureContext): Boolean {
        val host = context.hostContext()
        val loader = context.hostClassLoader()
        val prefs = DexMethodCache.prefs(host, "Hchat_emoji_collection_limit_method_cache")
        val runtimeKey = DexMethodCache.runtimeKey(host, loader)
        val cached = DexMethodCache.load(prefs, runtimeKey, loader, CACHE_METHOD)?.takeIf(::isLimitGetter)
        // The storage full check, collection manager and album picker share this getter.
        val known = cached ?: findKnownLimitGetter(loader)
        val method = known ?: ChatLocators.findEmojiLimitGetter(context).firstOrNull {
            runCatching { isLimitGetterShape(it.getMethodInstance(loader)) }.getOrDefault(false)
        }?.getMethodInstance(loader)
        if (method == null) {
            DexMethodCache.clear(prefs, runtimeKey, CACHE_METHOD)
            logError("未匹配表情收藏上限方法，跳过 Hook（锚点 CustomEmojiMaxSize）", null)
            return false
        }
        if (cached == null) DexMethodCache.save(prefs, runtimeKey, CACHE_METHOD, method)

        val config = context.configStore()
        val hitLogged = java.util.concurrent.atomic.AtomicBoolean(false)
        HookRegistry.get().hook(method, object : HookCallback {
            override fun before(param: HookParam) {
                // 列表总开关在全局 <id>_enabled；页面开关在功能自己的 prefs（KEY_ENABLED，默认开）。
                val featureOn = config.getGlobalBoolean(ID + "_enabled", true)
                val pageOn = config.getBoolean(ID, KEY_ENABLED, DEFAULT_ENABLED)
                if (featureOn && pageOn) {
                    param.result = EXPANDED_LIMIT
                    if (hitLogged.compareAndSet(false, true)) {
                        HLog.d("$TAG 收藏上限 getter 命中，返回 " + EXPANDED_LIMIT)
                    }
                }
            }
        })
        HLog.d("$TAG 收藏上限 Hook 安装: method=" + method.toGenericString() +
            " featureOn=" + config.getGlobalBoolean(ID + "_enabled", true) +
            " pageOn=" + config.getBoolean(ID, KEY_ENABLED, DEFAULT_ENABLED))
        if (cached == null) DexMethodCache.save(prefs, runtimeKey, CACHE_METHOD, method)
        return true
    }

    private fun findKnownLimitGetter(loader: ClassLoader): Method? {
        for (className in KNOWN_LIMIT_GETTER_CLASSES) {
            val clazz = runCatching { KavaReflector.loadClass(className, loader) }.getOrNull() ?: continue
            KavaReflector.declaredMethods(clazz).firstOrNull(::isLimitGetterShape)?.let { return it }
        }
        return null
    }

    private fun isLimitGetter(method: Method): Boolean =
        method.declaringClass.name in KNOWN_LIMIT_GETTER_CLASSES && isLimitGetterShape(method)

    private fun isLimitGetterShape(method: Method): Boolean =
        method.name == "a" && method.parameterCount == 0 &&
            method.returnType == Int::class.javaPrimitiveType && Modifier.isPublic(method.modifiers) &&
            Modifier.isStatic(method.modifiers)

    companion object {
        const val ID = "emoji_collection_limit"
        const val KEY_ENABLED = "enabled"
        const val DEFAULT_ENABLED = true
        private const val TAG = "[Hchat:EmojiLimit]"
        private const val EXPANDED_LIMIT = 5000
        private const val CACHE_METHOD = "limit_getter_v2"
        private val SUPPORTED_VERSION_CODES = setOf(3204L, 3220L)
        private val KNOWN_LIMIT_GETTER_CLASSES = setOf("tr.a0", "ts.a0")
    }
}
