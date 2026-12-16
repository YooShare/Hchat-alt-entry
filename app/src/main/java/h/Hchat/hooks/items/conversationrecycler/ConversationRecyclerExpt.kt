package h.Hchat.hooks.items.conversationrecycler

import android.content.Context
import android.util.Base64
import h.Hchat.utils.HLog
import h.Hchat.utils.KavaReflector
import org.json.JSONArray
import org.json.JSONObject

/**
 * 通过微信的 Expt MMKV 配置开启/关闭实验键 clicfg_conv_recycler_view。
 * 做法与 WABTest 的 ExptManager 一致：<uin>_WxExptAppKeyMmkv 记录实验键 -> exptId，
 * <uin>_WxExptAppIdMmkv 保存 exptId 对应 JSON，Args 里的 Val 是 Base64 编码的值。
 */
internal object ConversationRecyclerExpt {
    private const val TAG = "[Hchat:ConvRecycler]"
    const val EXPT_KEY = "clicfg_conv_recycler_view"
    private const val FAKE_EXPT_ID = 99999
    private const val MMKV_SINGLE_PROCESS_MODE = 1

    data class WriteResult(val ok: Boolean, val message: String)

    fun setEnabled(context: Context, enabled: Boolean): WriteResult {
        val uin = readUin(context)
        if (uin == 0) {
            HLog.e(TAG + " 未读取到微信 UIN，无法写入实验配置")
            return WriteResult(false, "未读取到微信账号信息，写入失败")
        }
        val appKeyName = "${uin}_WxExptAppKeyMmkv"
        val appIdName = "${uin}_WxExptAppIdMmkv"
        val appKey = mmkv(context, appKeyName) ?: return WriteResult(false, "无法打开微信实验配置 MMKV")
        val appId = mmkv(context, appIdName) ?: return WriteResult(false, "无法打开微信实验配置 MMKV")
        val exists = runCatching { containsKey(appKey, EXPT_KEY) }.getOrDefault(false)
        if (!exists && !enabled) {
            HLog.d(TAG + " 关闭：未写入过该实验，无需处理")
            return WriteResult(true, "已关闭（无需改动微信实验配置）")
        }
        return try {
            val exptId = if (exists) getInt(appKey, EXPT_KEY, FAKE_EXPT_ID) else FAKE_EXPT_ID
            val raw = if (exists) getString(appId, exptId.toString(), "") else ""
            val obj = if (raw.isNullOrBlank()) defaultExpt(exptId) else JSONObject(raw)
            val args = obj.optJSONArray("Args") ?: JSONArray().also { obj.put("Args", it) }
            val encoded = Base64.encodeToString((if (enabled) "1" else "0").toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            var found = false
            for (i in 0 until args.length()) {
                val item = args.optJSONObject(i) ?: continue
                if (item.optString("Key") == EXPT_KEY) {
                    item.put("Val", encoded)
                    found = true
                    break
                }
            }
            if (!found) {
                args.put(JSONObject().put("Key", EXPT_KEY).put("Val", encoded))
            }
            obj.put("Args", args)
            putString(appId, exptId.toString(), obj.toString())
            if (exptId == FAKE_EXPT_ID && !exists) {
                putInt(appKey, EXPT_KEY, FAKE_EXPT_ID)
            }
            val readBack = readValue(context)
            HLog.d(TAG + " 写入实验配置: enabled=" + enabled + " uin=" + uin + " exptId=" + exptId + " readBack=" + readBack)
            WriteResult(true, if (enabled) "已开启，重启微信后生效" else "已关闭，重启微信后生效")
        } catch (e: Throwable) {
            HLog.e(TAG + " 写入实验配置失败: " + e.message, e)
            WriteResult(false, "写入微信实验配置失败: " + (e.message ?: "未知错误"))
        }
    }

    fun readValue(context: Context): String? {
        return try {
            val uin = readUin(context)
            if (uin == 0) return null
            val appKey = mmkv(context, "${uin}_WxExptAppKeyMmkv") ?: return null
            val appId = mmkv(context, "${uin}_WxExptAppIdMmkv") ?: return null
            if (!containsKey(appKey, EXPT_KEY)) return null
            val exptId = getInt(appKey, EXPT_KEY, FAKE_EXPT_ID)
            val raw = getString(appId, exptId.toString(), "") ?: return null
            val args = JSONObject(raw).optJSONArray("Args") ?: return null
            for (i in 0 until args.length()) {
                val item = args.optJSONObject(i) ?: continue
                if (item.optString("Key") == EXPT_KEY) {
                    val value = item.optString("Val")
                    return String(Base64.decode(value, Base64.DEFAULT), Charsets.UTF_8)
                }
            }
            null
        } catch (e: Throwable) {
            HLog.e(TAG + " 读取实验配置失败: " + e.message, e)
            null
        }
    }

    private fun defaultExpt(exptId: Int): JSONObject = JSONObject().apply {
        put("ExptId", exptId)
        put("GroupId", 0)
        put("ExptSequence", 1)
        put("Priority", 1)
        put("NeedReport", 0)
        put("StartTime", 0)
        put("EndTime", 0)
        put("ExptType", 4)
        put("SvrType", 1)
        put("ExptCheckSum", "")
        put("Args", JSONArray())
    }

    private fun readUin(context: Context): Int =
        runCatching {
            context.getSharedPreferences("system_config_prefs", Context.MODE_PRIVATE)
                .getInt("default_uin", 0)
        }.getOrDefault(0)

    private fun mmkv(context: Context, name: String): Any? {
        return runCatching {
            val clazz = context.classLoader.loadClass("com.tencent.mmkv.MMKV")
            val intType = Int::class.javaPrimitiveType ?: Integer.TYPE
            val method = KavaReflector.findMethod(clazz, "mmkvWithID", String::class.java, intType)
                ?: KavaReflector.findMethod(clazz, "mmkvWithID", String::class.java, Integer::class.java)
                ?: return null
            KavaReflector.invoke(method, null, name, MMKV_SINGLE_PROCESS_MODE)
        }.getOrNull()
    }

    private fun containsKey(mm: Any, key: String): Boolean =
        KavaReflector.invoke(
            KavaReflector.findMethod(mm.javaClass, "containsKey", String::class.java), mm, key
        ) as? Boolean ?: false

    private fun getInt(mm: Any, key: String, def: Int): Int =
        (KavaReflector.invoke(
            KavaReflector.findMethod(mm.javaClass, "getInt", String::class.java, Int::class.javaPrimitiveType ?: Integer.TYPE),
            mm, key, def
        ) as? Number)?.toInt() ?: def

    private fun putInt(mm: Any, key: String, value: Int) {
        KavaReflector.invoke(
            KavaReflector.findMethod(mm.javaClass, "putInt", String::class.java, Int::class.javaPrimitiveType ?: Integer.TYPE),
            mm, key, value
        )
    }

    private fun getString(mm: Any, key: String, def: String): String? =
        KavaReflector.invoke(
            KavaReflector.findMethod(mm.javaClass, "getString", String::class.java, String::class.java), mm, key, def
        ) as? String

    private fun putString(mm: Any, key: String, value: String) {
        KavaReflector.invoke(
            KavaReflector.findMethod(mm.javaClass, "putString", String::class.java, String::class.java), mm, key, value
        )
    }
}
