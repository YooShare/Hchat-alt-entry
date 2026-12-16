package h.Hchat.hooks.items.conversationrecycler

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import h.Hchat.hooks.core.BaseFeature
import h.Hchat.hooks.core.FeatureContext
import h.Hchat.utils.HLog

/**
 * 移植 WABTest 的「会话列表 使用 RecyclerView」实验开关：
 * 通过微信 Expt MMKV 的 clicfg_conv_recycler_view 值切换微信原生的 RecyclerView 会话列表实现。
 */
class ConversationRecyclerFeature : BaseFeature() {
    private var prefs: SharedPreferences? = null
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    override fun featureId(): String = ID

    override fun name(): String = "会话列表 使用 RecyclerView"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(ConversationRecyclerSettingsProvider())
    }

    override fun onFeatureInstall(context: FeatureContext) {
        val host = context.hostContext()
        val sp = ConversationRecyclerSettings.prefs(host)
        prefs = sp
        val changeListener = SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
            if (key != ConversationRecyclerSettings.KEY_ENABLE) return@OnSharedPreferenceChangeListener
            val enabled = changed.getBoolean(key, ConversationRecyclerSettings.DEFAULT_ENABLE)
            apply(context, host, enabled, showToast = true)
        }
        listener = changeListener
        runCatching { sp.registerOnSharedPreferenceChangeListener(changeListener) }
            .onFailure { HLog.e(TAG + " 注册实验开关监听失败", it) }
        if (ConversationRecyclerSettings.isEnabled(host)) {
            // 启动时确保已开启的实验值仍在（例如微信重建了 Expt MMKV 文件）。
            apply(context, host, true, showToast = false)
        }
    }

    override fun onFeatureDestroy(context: FeatureContext) {
        val l = listener
        val p = prefs
        if (l != null && p != null) {
            runCatching { p.unregisterOnSharedPreferenceChangeListener(l) }
        }
        listener = null
        prefs = null
    }

    private fun apply(context: FeatureContext, host: Context, enabled: Boolean, showToast: Boolean) {
        val result = ConversationRecyclerExpt.setEnabled(host, enabled)
        if (result.ok) {
            HLog.d(TAG + " " + result.message + " enabled=" + enabled)
        } else {
            HLog.e(TAG + " 应用实验开关失败: " + result.message, null)
        }
        if (showToast) {
            val text = result.message
            Handler(Looper.getMainLooper()).post {
                runCatching { Toast.makeText(host, text, Toast.LENGTH_LONG).show() }
            }
        }
    }

    companion object {
        const val ID = "conversation_recycler_view"
        private const val TAG = "[Hchat:ConvRecycler]"
    }
}
