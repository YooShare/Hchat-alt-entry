package h.Hchat.hooks.items.antirecall

import android.content.ContentValues
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import h.Hchat.hooks.core.HookCallback
import h.Hchat.hooks.core.HookParam
import h.Hchat.dexkit.DexMethodCache
import h.Hchat.dexkit.locators.AntiRecallLocators
import h.Hchat.event.Events
import h.Hchat.hooks.api.core.WeChatApis
import h.Hchat.hooks.api.model.WeChatMessage
import h.Hchat.hooks.api.model.WeChatRecalledMessage
import h.Hchat.hooks.core.BaseFeature
import h.Hchat.hooks.core.DexInstallScheduler
import h.Hchat.hooks.core.FeatureContext
import h.Hchat.hooks.core.HookRegistry
import h.Hchat.hooks.api.message.MessageRowBindBus
import h.Hchat.hooks.items.hchatextra.MessageDetailsHookListener
import h.Hchat.preferences.HchatStorage
import h.Hchat.utils.KavaReflector
import java.lang.reflect.Method
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import org.luckypray.dexkit.result.MethodData

class AntiRecallFeature : BaseFeature() {
    private val handledRecalls = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val publishedRecallEvents = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val messageCache = ConcurrentHashMap<String, WeChatMessage>()
    private val selfRecallMsgIds = Collections.newSetFromMap(ConcurrentHashMap<Long, Boolean>())
    private val rawMessageRows = ConcurrentHashMap<Long, Map<String, Any>>()
    private val recalledKeys = ConcurrentHashMap.newKeySet<String>()
    /** recalledKeys 的 talker 索引：行绑定时 O(1) 判断该会话是否存在撤回记录。 */
    private val recalledTalkers = ConcurrentHashMap.newKeySet<String>()
    /** 反射字段缓存：避免每条消息都走类继承链 + getDeclaredField。 */
    private val recallFieldCache = java.util.concurrent.ConcurrentHashMap<String, java.lang.reflect.Field>()
    private val recallFieldMisses = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val boundMessageRows = Collections.synchronizedMap(WeakHashMap<View, Any?>())
    private val styledRows = Collections.synchronizedMap(WeakHashMap<View, StyledRow>())
    private val bindVersions = Collections.synchronizedMap(WeakHashMap<View, Long>())
    private val uiHandler = Handler(Looper.getMainLooper())
    @Volatile private var featureContext: FeatureContext? = null
    private var messageBindSubscription: AutoCloseable? = null
    @Volatile private var sysMsgHookInstalled = false
    @Volatile private var sysMsgSuppressAttempted = false
    @Volatile private var methodCachePrefs: android.content.SharedPreferences? = null
    @Volatile private var revokeEntryInstalled = false
    @Volatile private var messageStorageHookInstalled = false
    @Volatile private var msgProcessingHookInstalled = false
    @Volatile private var legacyCleanupHookInstalled = false
    private val styledMessageRows = ConcurrentHashMap<String, View>()
    @Volatile private var chatPageGeneration = 0L
    private var chatPageSubscription: h.Hchat.hooks.api.ui.WeChatChatPageApi.Subscription? = null
    private var clearMarkersListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    /** 上一次进入的会话；用于区分"真的切换会话"与暂停/弹窗产生的伪 enter。 */
    private var lastChatTalker: String = ""
    /** 启动时从 prefs 载入的 key；用来判断某条标记来自历史记录还是本次会话。 */
    private val persistedRecallKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var antiRecallPrefs: SharedPreferences? = null

    override fun featureId(): String = ID

    override fun name(): String = "防撤回"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(AntiRecallSettingsProvider())
    }

    override fun onFeatureInstall(context: FeatureContext) {
        featureContext = context
        methodCachePrefs = DexMethodCache.prefs(context.hostContext(), "Hchat_anti_recall_method_cache")
        val prefs = HchatStorage.preferences(context.hostContext(), AntiRecallSettings.PREFS_NAME)
        antiRecallPrefs = prefs
        recalledKeys.addAll(
            prefs.getStringSet(AntiRecallSettings.KEY_RECALLED_KEYS, emptySet()) ?: emptySet()
        )
        recalledTalkers.clear()
        recalledKeys.forEach { recalledTalkers.add(it.substringBefore(':')) }
        persistedRecallKeys.clear()
        persistedRecallKeys.addAll(recalledKeys)
        h.Hchat.utils.HLog.i("$TAG 载入撤回记录: count=" + recalledKeys.size)
        clearMarkersListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key != AntiRecallSettings.KEY_CLEAR_MARKERS) return@OnSharedPreferenceChangeListener
            recalledKeys.clear()
            recalledTalkers.clear()
            prefs.edit().remove(AntiRecallSettings.KEY_RECALLED_KEYS).apply()
            uiHandler.post {
                val rows = synchronized(styledRows) { styledRows.keys.toList() }
                rows.forEach { clearRowStyle(it) }
            }
            h.Hchat.utils.HLog.i("$TAG 已清除撤回标记记录")
        }
        prefs.registerOnSharedPreferenceChangeListener(clearMarkersListener)
        messageBindSubscription = MessageRowBindBus.addListener(::onMessageBound)
        chatPageSubscription = WeChatApis.chatPage()?.subscribe { event ->
            if (event.isEnter() || event.isExit()) {
                chatPageGeneration++
                val generation = chatPageGeneration
                h.Hchat.utils.HLog.i(
                    "$TAG 聊天页事件: enter=" + event.isEnter() +
                        " talker=" + event.talker + " generation=" + generation
                )
                // 不再在 enter/exit 时清空所有行标记：微信会因为暂停/弹窗/切页发出
                // 成对的 exit+enter（日志里出现 enter=false 后立刻 enter=true），
                // 清空后重放时行往往还没绑定（bound=0），徽标就"时有时无"。
                // 行复用由 onMessageBound 里的显式清理负责，这里只做重放。
                if (event.isEnter()) {
                    // 切换到"不同会话"时清掉上一会话残留的行标记：微信会复用行 View，
                    // 不清的话上一会话的徽标会出现在新会话的消息旁。
                    // 同一会话的伪 exit/enter（暂停/弹窗）不清，避免闪标识。
                    if (event.talker.isNotEmpty() && event.talker != lastChatTalker) {
                        lastChatTalker = event.talker
                        val rows = synchronized(styledRows) { styledRows.keys.toList() }
                        rows.forEach { clearRowStyle(it) }
                        h.Hchat.utils.HLog.d(
                            "$TAG 切换会话清理标记: talker=" + event.talker + " cleared=" + rows.size
                        )
                    }
                    // 两次重放覆盖"先绑定后 enter""后绑定"两种时序。
                    uiHandler.postDelayed({ reapplyRecalledMarks("enter-450") }, 450L)
                    uiHandler.postDelayed({ reapplyRecalledMarks("enter-1200") }, 1200L)
                }
            }
        }
        installMessageCache()
        installSelfRecallUpdateHook(context)
        scheduleDexHooks(context)
        subscribe(Events.DexReady::class.java) {
            scheduleDexHooks(context)
        }
    }

    override fun onFeatureDestroy(context: FeatureContext) {
        clearMarkersListener?.let { listener ->
            antiRecallPrefs?.unregisterOnSharedPreferenceChangeListener(listener)
        }
        clearMarkersListener = null
        antiRecallPrefs = null
        messageBindSubscription?.close()
        messageBindSubscription = null
        chatPageSubscription?.unsubscribe()
        chatPageSubscription = null
        featureContext = null
        // 先清除已经挂在消息行上的徽标、透明度和 preDraw 监听，再丢弃状态。
        val rows = synchronized(styledRows) { styledRows.keys.toList() }
        rows.forEach { clearRowStyle(it) }
        boundMessageRows.clear()
        bindVersions.clear()
        styledRows.clear()
        styledMessageRows.clear()
    }

    private fun scheduleDexHooks(context: FeatureContext) {
        DexInstallScheduler.schedule(ID, name()) {
            installDexHooks(context)
        }
    }

    @Synchronized
    private fun installDexHooks(context: FeatureContext): Boolean {
        val revokeEntries = locateRevokeEntries(context)
        installMsgProcessingClearHook(context)
        installLegacySelfRecallMediaCleanupHook(context)
        installMessageStorageRevokeHook(context, revokeEntries)
        installSysMsgSuppressHook(context)
        if (!revokeEntryInstalled) {
            var installed = false
            revokeEntries.map { it.method }.forEach { method ->
                try {
                    HookRegistry.get().hook(method, object : HookCallback {
                        override fun before(param: HookParam) {
                            val args = param.args ?: return
                            val talker = args.getOrNull(0) as? String ?: ""
                            val svrId = (args.getOrNull(1) as? Number)?.toLong() ?: 0L
                            val replaceMsg = args.getOrNull(3) as? String ?: ""
                            val payload = args.getOrNull(2)
                            val recallTime = resolveRecallEventTime(payload)
                            h.Hchat.utils.HLog.i("$TAG 收到撤回事件: talker=$talker svrId=$svrId")
                            val payloadInfo = parseRevokePayload(talker, svrId, payload, replaceMsg)
                            val recalledInfo = resolveRecalledInfo(talker, svrId, payloadInfo)
                            publishRecallEvent(context, talker, svrId, recalledInfo)
                            if (!isAntiRecallEnabled(context)) return
                            val handledKey = recallHandledKey(talker, svrId, recalledInfo)
                            if (!isHandled(handledKey)) {
                                if (!handleRecall(context, talker, svrId, recalledInfo, recallTime)) return
                                markHandled(handledKey)
                            }
                            param.result = null
                        }
                    })
                    installed = true
                } catch (e: Throwable) {
                    logError("防撤回入口Hook安装失败", e)
                }
            }
            revokeEntryInstalled = installed
            if (revokeEntries.isEmpty()) {
                logError("防撤回入口未找到", null)
            }
        }
        h.Hchat.utils.HLog.i(
            "$TAG Hook状态: revokeEntries=" + revokeEntries.size + " revokeInstalled=" + revokeEntryInstalled +
                " messageStorage=" + messageStorageHookInstalled + " msgProcessing=" + msgProcessingHookInstalled +
                " legacyCleanup=" + legacyCleanupHookInstalled + " sysMsgSuppress=" + sysMsgHookInstalled
        )
        return revokeEntryInstalled &&
            messageStorageHookInstalled &&
            (msgProcessingHookInstalled || legacyCleanupHookInstalled) &&
            (sysMsgHookInstalled || sysMsgSuppressAttempted)
    }

    private fun publishRecallEvent(
        context: FeatureContext,
        talker: String,
        svrId: Long,
        info: WeChatRecalledMessage?
    ) {
        if (talker.isBlank()) return
        val lookupSvrIds = linkedSetOf(
            info?.originSvrId ?: 0L,
            info?.newMsgId ?: 0L,
            svrId
        ).filterTo(linkedSetOf()) { it > 0L }
        val sourceMessage = info?.message?.takeIf {
            it.talker == talker &&
                !it.isRecalled() &&
                it.msgSvrId > 0L &&
                it.msgSvrId in lookupSvrIds
        }
        sourceMessage?.msgSvrId?.takeIf { it > 0L }?.let(lookupSvrIds::add)
        if ((sourceMessage?.msgId ?: 0L) <= 0L && lookupSvrIds.isEmpty()) return
        val eventId = sourceMessage?.msgSvrId?.takeIf { it > 0L }
            ?: lookupSvrIds.firstOrNull()
            ?: sourceMessage?.msgId
            ?: return
        val key = "$talker:$eventId"
        if (!publishedRecallEvents.add(key)) return
        context.eventBus().post(
            Events.MessageRecalled(
                talker = talker,
                sourceMsgId = sourceMessage?.msgId ?: 0L,
                sourceMsgSvrId = sourceMessage?.msgSvrId ?: 0L,
                lookupSvrIds = lookupSvrIds
            )
        )
        if (publishedRecallEvents.size > MAX_CACHED_MESSAGES) {
            publishedRecallEvents.take((publishedRecallEvents.size - MAX_CACHED_MESSAGES).coerceAtLeast(0))
                .forEach { publishedRecallEvents.remove(it) }
        }
    }

    private fun methodCacheKey(context: FeatureContext): String {
        return DexMethodCache.runtimeKey(context.hostContext(), context.hostClassLoader())
    }

    private fun handleRecall(
        context: FeatureContext,
        talker: String,
        svrId: Long,
        payloadInfo: WeChatRecalledMessage?,
        recallTime: Long
    ): Boolean {
        val recalledInfo = resolveRecalledInfo(talker, svrId, payloadInfo)
        val payloadSelfRecall = isSelfRecall(payloadInfo)
        val resolvedSelfRecall = isSelfRecall(recalledInfo)
        val selfRecall = payloadSelfRecall || resolvedSelfRecall
        if (selfRecall && !keepSelfRecallEnabled(context)) {
            return false
        }
        if (selfRecall) markSelfRecallMessage(recalledInfo)
        if (showNoticeEnabled(context)) {
            markRecalledAndRefresh(context, talker, svrId, recalledInfo)
        }
        return true
    }

    private fun markRecalledAndRefresh(
        context: FeatureContext,
        talker: String,
        svrId: Long,
        info: WeChatRecalledMessage?
    ) {
        val keys = AntiRecallKeys.recallKeys(
            talker,
            svrId,
            info?.originSvrId ?: 0L,
            info?.newMsgId ?: 0L
        )
        recalledKeys.addAll(keys)
        keys.forEach { recalledTalkers.add(it.substringBefore(':')) }
        trimRecalledKeys()
        HchatStorage.preferences(context.hostContext(), AntiRecallSettings.PREFS_NAME)
            .edit()
            .putStringSet(AntiRecallSettings.KEY_RECALLED_KEYS, recalledKeys)
            .apply()
        uiHandler.post { reapplyRecalledMarks("recall") }
        h.Hchat.utils.HLog.i("$TAG 已标记撤回消息: talker=$talker keys=$keys")
    }

    private fun trimRecalledKeys() {
        if (recalledKeys.size <= MAX_CACHED_MESSAGES) return
        recalledKeys.take((recalledKeys.size - MAX_CACHED_MESSAGES).coerceAtLeast(0))
            .forEach { recalledKeys.remove(it) }
        recalledTalkers.clear()
        recalledKeys.forEach { recalledTalkers.add(it.substringBefore(':')) }
    }

    /** 对当前已绑定的行重新套用"已撤回"标记；聊天页进入/收到撤回事件后都走这里。 */
    private fun reapplyRecalledMarks(source: String = "recall") {
        val rows = synchronized(boundMessageRows) { boundMessageRows.entries.toList() }
        var styled = 0
        rows.forEach { (row, message) ->
            val key = messageRecallKey(message) ?: return@forEach
            if (!recalledKeys.contains(key)) return@forEach
            val messageTalker = key.substringBefore(':')
            val currentTalker = runCatching {
                h.Hchat.hooks.api.core.WeChatApis.chatPage()?.currentTalker().orEmpty()
            }.getOrDefault("")
            if (currentTalker.isNotEmpty() && currentTalker != messageTalker) return@forEach
            styleRow(row, message)
            styled++
        }
        h.Hchat.utils.HLog.i("$TAG 重放撤回标记: source=" + source + " bound=" + rows.size + " styled=" + styled)
    }

    /**
     * WeKit 方案：防撤回自己确保消息行绑定 Hook 已安装，不依赖 HchatExtra 的绑定总线。
     * 绑定发生在 onMessageBound 里，重进聊天页时也能重新上标记。
     */



    // ── 撤回系统消息拦截（WeKit 方案：保留原消息，不改写消息库） ─────────────────

    private val revokeNewMsgIdPattern = Regex("newmsgid[>\"':=\\s]+(\\d+)", RegexOption.IGNORE_CASE)

    private fun installSysMsgSuppressHook(context: FeatureContext) {
        if (sysMsgHookInstalled || sysMsgSuppressAttempted) return
        sysMsgSuppressAttempted = true
        val methods = runCatching { AntiRecallLocators.findSysMsgInsertMethods(context) }
            .getOrElse {
                logError("定位撤回系统消息插入失败", it)
                emptyList()
            }
            .mapNotNull { data ->
                runCatching { data.getMethodInstance(context.hostClassLoader()) }.getOrNull()
            }
        var installed = false
        methods.forEach { method ->
            try {
                HookRegistry.get().hook(method, object : HookCallback {
                    override fun before(param: HookParam) {
                        if (!shouldSuppressRevokeSysMsg(context, param.args)) return
                        param.result = null
                    }
                })
                installed = true
            } catch (e: Throwable) {
                logError("撤回系统消息插入Hook安装失败", e)
            }
        }
        sysMsgHookInstalled = installed
        h.Hchat.utils.HLog.i("$TAG 系统消息Hook: methods=" + methods.size + " installed=" + installed)
    }

    private fun shouldSuppressRevokeSysMsg(
        context: FeatureContext,
        args: Array<Any?>?
    ): Boolean {
        if (args == null || !isAntiRecallEnabled(context)) return false
        val text = findRevokeXml(args) ?: return false
        val newMsgId = revokeNewMsgIdPattern.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        val selfSent = newMsgId > 0L && revokeMessageIsSelfSent(newMsgId)
        if (selfSent && !keepSelfRecallEnabled(context)) {
            h.Hchat.utils.HLog.i("$TAG 放行自己的撤回: newmsgid=$newMsgId")
            return false
        }
        h.Hchat.utils.HLog.i(
            "$TAG 拦截撤回系统消息: newmsgid=" + newMsgId + " selfSent=" + selfSent +
                " xml=" + text.take(160)
        )
        return true
    }

    /** 在插入 sysmsg 的参数里找 revokemsg XML：直接 String、集合或对象字段都尝试一遍。 */
    private fun findRevokeXml(args: Array<Any?>): String? {
        for (value in args) {
            if (value == null) continue
            if (value is String && isRevokeXml(value)) return value
            if (value is Collection<*>) {
                value.filterIsInstance<String>().firstOrNull(::isRevokeXml)?.let { return it }
                continue
            }
            if (value is Map<*, *>) {
                value.values.filterIsInstance<String>().firstOrNull(::isRevokeXml)?.let { return it }
                continue
            }
            runCatching {
                for (field in value.javaClass.declaredFields) {
                    if (field.type != String::class.java) continue
                    field.isAccessible = true
                    val text = field.get(value) as? String ?: continue
                    if (isRevokeXml(text)) return text
                }
            }
        }
        return null
    }

    private fun isRevokeXml(text: String): Boolean =
        (text.contains("revokemsg", ignoreCase = true) && text.contains("sysmsg", ignoreCase = true)) ||
            text.contains("<revokemsg", ignoreCase = true)

    private fun revokeMessageIsSelfSent(newMsgId: Long): Boolean {
        return runCatching {
            val store = WeChatApis.messageStore() ?: return@runCatching false
            val message = store.getMessageById(newMsgId) ?: store.getMessageBySvrId(newMsgId)
            message != null && (message.isSend == 1 ||
                message.sendTalker() == WeChatApis.account()?.selfWxId().orEmpty())
        }.getOrDefault(false)
    }

    /** adapter 路径只做清理：行被复用到未撤回消息时，移除旧的半透明和徽标。 */

    private fun onMessageBound(root: View, message: Any?) {
        if (featureContext == null) return
        val key = messageRecallKey(message)
        if (key == null) {
            // 绑定事件会重复派发：Adapter payload / 外层绑定 / 非消息对象都会走到这里。
            // 它们不代表“该行换成了其它消息”，一旦这里 clearRowStyle，就会把刚打上的
            // “已撤回”徽标抹掉，表现就是标记时有时无。行复用由下面的显式清理负责。
            return
        }
        // 快路径：该会话没有任何撤回记录时，绝大多数行都不需要任何处理。
        val talkerOfKey = key.substringBefore(':')
        if (!recalledTalkers.contains(talkerOfKey)) {
            boundMessageRows.remove(root)
            bindVersions.remove(root)
            if (styledRows.containsKey(root)) {
                // 行被复用：只在确实打过标时清理一次。
                clearRowStyle(root)
            }
            return
        }
        boundMessageRows[root] = message
        val version = System.nanoTime()
        bindVersions[root] = version
        if (!recalledKeys.contains(key)) {
            // 行被复用给一条未撤回消息：先立即摘掉上一轮的徽标，避免滚动时错位。
            if (styledRows.containsKey(root)) clearRowStyle(root)
            return
        }
        val messageTalker = key.substringBefore(':')
        val generation = chatPageGeneration
        // 聊天页刚打开时 Adapter 会先复用旧 Holder，微信随后才绑定真正消息。
        // 这里延后一拍再上标记，避免旧消息的“已撤回”在新行上一闪而过。
        uiHandler.postDelayed({
            // 不再要求 generation 未变化：聊天页 enter 事件可能晚于首屏绑定，
            // 旧实现会因此丢弃标记（退出再进聊天页看不到"已撤回"）。
            // 行身份 + 版本 + talker 校验已经足以避免旧页延迟任务污染新行。
            // 只在"出现了更新的一次绑定"时放弃；enter 清理会把映射清空，
            // 此时 root 上仍是最新绑定，必须继续套用标记。
            val currentMessage = boundMessageRows[root]
            val currentVersion = bindVersions[root]
            if ((currentMessage != null && currentMessage !== message) ||
                (currentVersion != null && currentVersion != version)
            ) {
                h.Hchat.utils.HLog.d("$TAG 绑定后标记跳过: key=$key reason=stale-row generation=$generation")
                return@postDelayed
            }
            if (!recalledKeys.contains(key)) {
                clearRowStyle(root)
                return@postDelayed
            }
            // 快速切换聊天页时，旧页面的延迟任务可能落到已经复用的新行上。
            val currentTalker = runCatching {
                h.Hchat.hooks.api.core.WeChatApis.chatPage()?.currentTalker().orEmpty()
            }.getOrDefault("")
            if (currentTalker.isNotEmpty() && currentTalker != messageTalker) {
                h.Hchat.utils.HLog.d("$TAG 绑定后标记跳过: key=$key reason=talker-mismatch current=$currentTalker")
                return@postDelayed
            }
            h.Hchat.utils.HLog.d("$TAG 绑定后标记撤回: key=$key attached=${root.isAttachedToWindow}")
            styleRow(root, message)
        }, 250L)
    }

    private fun messageRecallKey(message: Any?): String? {
        if (message == null) return null
        val talker = cachedFieldValue(message, "field_talker", "talker") as? String
        val svrId = cachedFieldValue(message, "field_msgSvrId", "msgSvrId") as? Number
        if (talker.isNullOrBlank() || svrId == null || svrId.toLong() <= 0L) return null
        return "$talker:${svrId.toLong()}"
    }

    /** 按「类名#字段名」缓存 Field，命中后直接 get，避免每行都做继承链查找。 */
    private fun cachedFieldValue(receiver: Any, vararg names: String): Any? {
        val className = receiver.javaClass.name
        for (name in names) {
            val key = className + "#" + name
            if (recallFieldMisses.contains(key)) continue
            val field = recallFieldCache[key] ?: run {
                var current: Class<*>? = receiver.javaClass
                var found: java.lang.reflect.Field? = null
                while (current != null && current != Any::class.java) {
                    found = runCatching { current.getDeclaredField(name) }.getOrNull()
                    if (found != null) break
                    current = current.superclass
                }
                if (found == null) {
                    recallFieldMisses.add(key)
                    null
                } else {
                    runCatching { found.isAccessible = true }
                    recallFieldCache[key] = found
                    found
                }
            } ?: continue
            val value = runCatching { field.get(receiver) }.getOrNull()
            if (value != null) return value
        }
        return null
    }

    private fun styleRow(row: View, message: Any?) {
        if (!row.isAttachedToWindow) return
        val key = messageRecallKey(message) ?: return
        if (!recalledKeys.contains(key)) {
            clearRowStyle(row)
            return
        }
        val messageTalker = key.substringBefore(':')
        val currentTalker = runCatching {
            h.Hchat.hooks.api.core.WeChatApis.chatPage()?.currentTalker().orEmpty()
        }.getOrDefault("")
        if (currentTalker.isNotEmpty() && currentTalker != messageTalker) {
            clearRowStyle(row)
            return
        }
        val content = findMessageContent(row) ?: row
        // 行根必须是"单条消息"的行：若绑定解析拿到的是列表容器，overlay 徽标会按
        // 容器坐标绘制，滚动时跑到别的消息旁（误标观感）。容器高度通常远大于一屏。
        val screenHeight = row.resources.displayMetrics.heightPixels
        if (row.height > 0 && row.height > screenHeight * 0.6f) {
            h.Hchat.utils.HLog.d(
                "$TAG 跳过打标: 行根过大 row=" + row.javaClass.simpleName + " h=" + row.height
            )
            return
        }
        if (!isDescendantOf(content, row)) {
            h.Hchat.utils.HLog.d(
                "$TAG 跳过打标: 内容不在行内 content=" + content.javaClass.simpleName +
                    " row=" + row.javaClass.simpleName
            )
            return
        }
        val old = styledRows[row]
        if (old != null && old.content === content) return
        // 同一消息可能被两个绑定 Hook（完整 + 兜底）派发到不同根 View；
        // 只保留最新一行的徽标，避免同一消息出现两个“已撤回”。
        styledMessageRows[key]?.let { previous ->
            if (previous !== row) clearRowStyle(previous)
        }
        clearRowStyle(row)
        h.Hchat.utils.HLog.d(
            "$TAG 打标: key=" + key + " content=" + messageContentSnippet(message) +
                " text=" + firstTextViewText(content) +
                " source=" + if (persistedRecallKeys.contains(key)) "persisted" else "session" +
                " row=" + row.javaClass.simpleName + " h=" + row.height +
                " selfSent=" + (((KavaReflector.readField(message, "field_isSend")
                    ?: KavaReflector.readField(message, "isSend")) as? Number)?.toInt() == 1)
        )
        content.alpha = RECALL_ALPHA
        val selfSent = (KavaReflector.readField(message, "field_isSend")
            ?: KavaReflector.readField(message, "isSend")) as? Number
        attachRecallBadge(row, content, selfSent?.toInt() == 1)
        styledMessageRows[key] = row
    }


    private fun clearRowStyle(row: View) {
        val style = styledRows.remove(row) ?: return
        runCatching {
            (row.overlay as? android.view.ViewGroupOverlay)?.remove(style.badge)
        }
        runCatching { row.viewTreeObserver.removeOnPreDrawListener(style.preDraw) }
        // 行已经脱离窗口时 overlay 可能拿不到徽标；等它被复用重新附着时再摘一次，
        // 否则孤儿徽标会跟着行跑进其它会话。
        if (!row.isAttachedToWindow) {
            val retry = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) {
                    runCatching { (view.overlay as? android.view.ViewGroupOverlay)?.remove(style.badge) }
                    view.removeOnAttachStateChangeListener(this)
                }
                override fun onViewDetachedFromWindow(view: View) = Unit
            }
            row.addOnAttachStateChangeListener(retry)
        }
        style.content.alpha = 1f
        styledMessageRows.entries.toList().forEach { entry ->
            if (entry.value === row) styledMessageRows.remove(entry.key, row)
        }
    }

    /** 仅用于诊断日志：尽量读出原生消息的正文前 24 字，便于和界面内容核对。 */
    private fun messageContentSnippet(message: Any?): String {
        if (message == null) return "-"
        val raw = (KavaReflector.readField(message, "field_content")
            ?: KavaReflector.readField(message, "content")
            ?: KavaReflector.readField(message, "field_digest")
            ?: KavaReflector.readField(message, "digest")) as? String ?: return "-"
        return raw.replace("\n", " ").take(24)
    }

    private fun findMessageContent(row: View): View? {
        val holder = row.tag
        if (holder != null) {
            val method = KavaReflector.findMethodRecursive(holder.javaClass, "getMainContainerView")
            val view = KavaReflector.invoke(method, holder) as? View
            if (view != null) return view
        }
        return (row as? ViewGroup)?.let { findTaggedBubble(it) }
    }

    private fun findTaggedBubble(group: ViewGroup): View? {
        for (index in 0 until group.childCount) {
            val child = group.getChildAt(index) ?: continue
            if (child.visibility == View.VISIBLE &&
                child.tag?.javaClass?.name?.startsWith("com.tencent.mm.ui.chatting.viewitems") == true
            ) {
                return child
            }
            if (child is ViewGroup) findTaggedBubble(child)?.let { return it }
        }
        return null
    }

    private fun attachRecallBadge(row: View, content: View, selfSent: Boolean) {
        val context = row.context
        val badge = TextView(context).apply {
            text = "已撤回"
            textSize = 10f
            setTextColor(Color.WHITE)
            includeFontPadding = false
            setPadding(dp(5f), dp(2f), dp(5f), dp(2f))
            background = GradientDrawable().apply {
                cornerRadius = dp(8f).toFloat()
                setColor(0x99000000.toInt())
            }
        }
        badge.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        badge.layout(0, 0, badge.measuredWidth, badge.measuredHeight)
        (row.overlay as? android.view.ViewGroupOverlay)?.add(badge)
        val textSnapshot = firstTextViewText(content)
        val styleRef = arrayOfNulls<StyledRow>(1)
        val preDrawRef = arrayOfNulls<ViewTreeObserver.OnPreDrawListener>(1)
        val preDraw = ViewTreeObserver.OnPreDrawListener {
            val liveStyle = styledRows[row]
            if (liveStyle !== styleRef[0]) {
                // styledRows 里已经没有这个样式（被清理/覆盖）：防止徽标变成孤儿继续跟随行复用。
                runCatching { (row.overlay as? android.view.ViewGroupOverlay)?.remove(badge) }
                runCatching {
                    preDrawRef[0]?.let { row.viewTreeObserver.removeOnPreDrawListener(it) }
                }
                return@OnPreDrawListener true
            }
            // 微信滚动/复用时可能重建行的 overlay，把徽标吞掉；每帧自检并补挂，
            // 顺带确保半透明没有被其它功能重置。这是"标记时有时无"的最后一道保险。
            if (!content.isAttachedToWindow || row.parent == null) {
                clearRowStyle(row)
                return@OnPreDrawListener true
            }
            // 行被回收复用到另一条消息时，overlay 徽标会跟着行走、看起来"贴错消息"。
            // 内容文本变了说明这行已经不是打标时那条消息，立即清理。
            val style = styleRef[0]
            val currentText = firstTextViewText(content)
            if (style != null && currentText.isNotEmpty()) {
                if (style.textSnapshot.isEmpty()) {
                    // 绑定瞬间 TextView 还没被塞文本，第一帧再记。
                    style.textSnapshot = currentText
                } else if (currentText != style.textSnapshot) {
                    clearRowStyle(row)
                    return@OnPreDrawListener true
                }
            }
            // 内容已经被滚出该行的可视范围（或行被复用到别处）时清理，避免徽标悬在别的消息旁。
            if (!contentVisibleInRow(row, content)) {
                clearRowStyle(row)
                return@OnPreDrawListener true
            }
            if (badge.parent == null) {
                val readded = runCatching {
                    (row.overlay as? android.view.ViewGroupOverlay)?.add(badge)
                }.isSuccess
                h.Hchat.utils.HLog.wRateLimited(
                    "antiRecall.badge",
                    "$TAG 徽标重新挂载: row=" + row.hashCode() + " ok=" + readded,
                    null
                )
            }
            if (content.alpha != RECALL_ALPHA) content.alpha = RECALL_ALPHA
            positionRecallBadge(row, content, badge, selfSent)
            true
        }
        preDrawRef[0] = preDraw
        row.viewTreeObserver.addOnPreDrawListener(preDraw)
        val styled = StyledRow(content, badge, preDraw, textSnapshot)
        styleRef[0] = styled
        styledRows[row] = styled
    }

    private fun positionRecallBadge(row: View, content: View, badge: TextView, selfSent: Boolean) {
        if (!row.isAttachedToWindow || row.width <= 0) return
        val rowLocation = IntArray(2)
        val contentLocation = IntArray(2)
        row.getLocationOnScreen(rowLocation)
        content.getLocationOnScreen(contentLocation)
        val contentLeft = contentLocation[0] - rowLocation[0]
        val contentBottom = contentLocation[1] - rowLocation[1] + content.height
        val gap = dp(4f).toFloat()
        val maxX = (row.width - badge.measuredWidth).coerceAtLeast(0)
        // 自己发送的消息头像在右侧，徽标必须放到气泡左侧，否则会盖住头像。
        val x = if (selfSent) {
            (contentLeft - gap - badge.measuredWidth).coerceIn(0f, maxX.toFloat())
        } else {
            (contentLeft + content.width + gap).coerceIn(0f, maxX.toFloat())
        }
        val y = (contentBottom - badge.measuredHeight)
            .coerceIn(0, (row.height - badge.measuredHeight).coerceAtLeast(0)).toFloat()
        badge.translationX = x
        badge.translationY = y
    }

    /** 取内容区第一个非空 TextView 文本；没有文本的消息（图片/语音）返回空串，跳过校验。 */
    private fun firstTextViewText(view: View): String {
        fun walk(current: View): String {
            if (current is TextView) {
                val text = current.text?.toString().orEmpty()
                if (text.isNotEmpty()) return text
            }
            if (current is android.view.ViewGroup) {
                for (index in 0 until current.childCount) {
                    val found = walk(current.getChildAt(index) ?: continue)
                    if (found.isNotEmpty()) return found
                }
            }
            return ""
        }
        return walk(view)
    }

    private fun isDescendantOf(view: View, ancestor: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current === ancestor) return true
            current = current.parent as? View
        }
        return false
    }

    /** 内容视图与行在屏幕上是否还有交集；滚动复用/容器错位时用来丢弃徽标。 */
    private fun contentVisibleInRow(row: View, content: View): Boolean {
        if (!row.isAttachedToWindow || !content.isAttachedToWindow) return false
        val rowLocation = IntArray(2)
        val contentLocation = IntArray(2)
        row.getLocationOnScreen(rowLocation)
        content.getLocationOnScreen(contentLocation)
        val rowTop = rowLocation[1]
        val rowBottom = rowTop + row.height
        val contentTop = contentLocation[1]
        val contentBottom = contentTop + content.height
        return contentBottom > rowTop && contentTop < rowBottom
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
            android.content.res.Resources.getSystem().displayMetrics).toInt()

    private fun installMessageCache() {
        trackSubscription(WeChatApis.messageEvents()?.subscribeMessage { event ->
            rememberMessage(event)
        })
        trackSubscription(WeChatApis.messageChanges()?.subscribe { change ->
            rememberMessage(change?.message)
        })
    }

    private fun rememberMessage(event: Events.MessageReceived?) {
        if (event == null || event.msgSvrId <= 0L || event.talker.isNullOrBlank()) return
        rememberMessage(
            WeChatMessage.transient(
                event.talker,
                event.sender,
                event.content,
                if (event.createTimeSeconds > 0L) event.createTimeSeconds * 1000L else 0L,
                event.outgoing,
                event.msgType?.toIntOrNull() ?: 0,
                event.msgSvrId,
                event.msgSource,
                event.selfWxId
            )
        )
    }

    private fun rememberMessage(message: WeChatMessage?) {
        if (message == null || message.talker.isBlank() || message.msgSvrId <= 0L || message.isRecalled()) return
        messageCache[cacheKey(message.talker, message.msgSvrId)] = message
        if (messageCache.size > MAX_CACHED_MESSAGES) {
            messageCache.keys.take((messageCache.size - MAX_CACHED_MESSAGES).coerceAtLeast(0)).forEach { messageCache.remove(it) }
        }
    }

    private fun installMessageStorageRevokeHook(context: FeatureContext, revokeEntries: List<RevokeEntry>) {
        if (messageStorageHookInstalled) return
        val methods = locateMessageStorageUpdateMethods(context, revokeEntries)
        var installed = false
        methods.forEach { method ->
            try {
                HookRegistry.get().hook(method, object : HookCallback {
                    override fun before(param: HookParam) {
                        if (!isAntiRecallEnabled(context) || !keepSelfRecallEnabled(context)) return
                        val msgId = (param.args?.getOrNull(0) as? Number)?.toLong() ?: return
                        val msg = param.args?.getOrNull(1) ?: return
                        val type = messageObjectType(msg)
                        if (!isWechatRecallType(type)) return
                        val outgoing = selfRecallMsgIds.contains(msgId) || messageObjectIsSend(msg)
                        if (!outgoing) return
                        markSelfRecallMsgId(msgId)
                        param.result = blockedReturnValue(method)
                    }
                })
                installed = true
            } catch (e: Throwable) {
                logError("自己撤回消息存储Hook安装失败", e)
            }
        }
        messageStorageHookInstalled = installed
        if (methods.isEmpty()) {
            logError("自己撤回消息存储Hook未找到", null)
        }
    }

    private fun installMsgProcessingClearHook(context: FeatureContext) {
        if (msgProcessingHookInstalled) return
        val methods = locateMsgProcessingClearMethods(context)
        var installed = false
        methods.forEach { method ->
            try {
                HookRegistry.get().hook(method, object : HookCallback {
                    override fun before(param: HookParam) {
                        if (!isAntiRecallEnabled(context) || !keepSelfRecallEnabled(context)) return
                        if (!shouldBlockMsgProcessingClear(param.args)) return
                        param.result = null
                    }
                })
                installed = true
            } catch (e: Throwable) {
                logError("媒体处理信息清理Hook安装失败", e)
            }
        }
        msgProcessingHookInstalled = installed
    }

    private fun installLegacySelfRecallMediaCleanupHook(context: FeatureContext) {
        if (legacyCleanupHookInstalled) return
        val methods = locateLegacySelfRecallMediaCleanupMethods(context)
        var installed = false
        methods.forEach { method ->
            try {
                HookRegistry.get().hook(method, object : HookCallback {
                    override fun before(param: HookParam) {
                        if (!isAntiRecallEnabled(context) || !keepSelfRecallEnabled(context)) return
                        if (!shouldBlockLegacySelfRecallMediaCleanup(param.args)) return
                        param.result = null
                    }
                })
                installed = true
            } catch (e: Throwable) {
                logError("旧版自己撤回媒体清理Hook安装失败", e)
            }
        }
        legacyCleanupHookInstalled = installed
    }

    private fun locateMessageStorageUpdateMethods(
        context: FeatureContext,
        revokeEntries: List<RevokeEntry>
    ): List<Method> {
        loadCachedMethods(context, "message_storage_update")
            .filter { isMessageStorageUpdateMethod(it) }
            .takeIf { it.isNotEmpty() }
            ?.let { return it }
        // 命中 revoke_entries 方法缓存时 RevokeEntry.data 为 null，无法取 invokes；
        // 此时用同一批锚点重查一次带 MethodData 的入口，避免 message_storage_update 永为空。
        var effectiveEntries = revokeEntries
        if (effectiveEntries.isNotEmpty() && effectiveEntries.all { it.data == null }) {
            for (strings in REVOKE_ENTRY_ANCHORS) {
                val fresh = findRevokeEntriesByStrings(context, *strings)
                if (fresh.isNotEmpty()) {
                    effectiveEntries = fresh
                    break
                }
            }
        }
        val result = LinkedHashSet<Method>()
        for (entry in effectiveEntries) {
            val data = entry.data ?: continue
            val invokes = runCatching { data.invokes }.getOrDefault(emptyList())
            for (invoke in invokes) {
                val method = runCatching { invoke.getMethodInstance(context.hostClassLoader()) }.getOrNull()
                    ?: continue
                if (isMessageStorageUpdateMethod(method)) result.add(method)
            }
        }
        val methods = if (result.isNotEmpty()) {
            result.toList()
        } else {
            locateLegacyMessageStorageUpdateMethod(context, effectiveEntries.map { it.method })
        }
        saveCachedMethods(context, "message_storage_update", methods)
        return methods
    }

    private fun locateLegacyMessageStorageUpdateMethod(context: FeatureContext, revokeMethods: List<Method>): List<Method> {
        val loader = revokeMethods.firstOrNull()?.declaringClass?.classLoader ?: context.hostClassLoader()
        val storageClass = runCatching { loader.loadClass("com.tencent.mm.storage.m9") }.getOrNull()
            ?: return emptyList()
        val msgClass = runCatching { loader.loadClass("com.tencent.mm.storage.k9") }.getOrNull()
            ?: return emptyList()
        return KavaReflector.declaredMethods(storageClass).filter { method ->
            method.parameterTypes.size == 2 &&
                method.parameterTypes[0] == java.lang.Long.TYPE &&
                method.parameterTypes[1] == msgClass
        }
    }

    private fun isMessageStorageUpdateMethod(method: Method): Boolean {
        val types = method.parameterTypes
        if (types.size != 2 && types.size != 3) return false
        if (types[0] != java.lang.Long.TYPE) return false
        if (!isWechatMessageClass(types[1])) return false
        if (types.size == 3 && types[2] != java.lang.Boolean.TYPE && types[2] != java.lang.Boolean::class.java) return false
        return method.returnType == java.lang.Integer.TYPE ||
            method.returnType == java.lang.Boolean.TYPE ||
            method.returnType == Void.TYPE
    }

    private fun blockedReturnValue(method: Method): Any? {
        return when (method.returnType) {
            java.lang.Integer.TYPE -> 0
            java.lang.Boolean.TYPE -> false
            else -> null
        }
    }

    private fun isWechatMessageClass(clazz: Class<*>): Boolean {
        return KavaReflector.findMethod(clazz, "getMsgId") != null &&
            KavaReflector.findMethod(clazz, "getType") != null &&
            KavaReflector.findMethod(clazz, "setType", java.lang.Integer.TYPE) != null
    }

    private fun messageObjectType(msg: Any): Int {
        return runCatching {
            KavaReflector.invoke(KavaReflector.findMethod(msg.javaClass, "getType"), msg) as? Number
        }.getOrNull()?.toInt() ?: 0
    }

    private fun messageObjectIsSend(msg: Any): Boolean {
        for (name in arrayOf("isSend", "field_isSend")) {
            val value = KavaReflector.readField(msg, name)
            if ((value as? Number)?.toInt() == 1) return true
        }
        return false
    }

    private fun messageObjectMsgId(msg: Any): Long {
        runCatching {
            val method = KavaReflector.findMethod(msg.javaClass, "getMsgId")
            val value = KavaReflector.invoke(method, msg)
            if (value is Number) return value.toLong()
        }
        for (name in arrayOf("msgId", "field_msgId")) {
            val value = KavaReflector.readField(msg, name)
            if (value is Number) return value.toLong()
        }
        return 0L
    }

    private fun shouldBlockMsgProcessingClear(args: Array<Any?>?): Boolean {
        if (args.isNullOrEmpty()) return false
        val first = args[0]
        if (first != null && isWechatMessageClass(first.javaClass)) {
            val msgId = messageObjectMsgId(first)
            val type = messageObjectType(first)
            if (selfRecallMsgIds.contains(msgId) && isMediaMessageType(type)) {
                return true
            }
        }
        if (args.size >= 2 && first is String) {
            val msgId = (args[1] as? Number)?.toLong() ?: 0L
            return msgId > 0L && selfRecallMsgIds.contains(msgId)
        }
        return false
    }

    private fun shouldBlockLegacySelfRecallMediaCleanup(args: Array<Any?>?): Boolean {
        if (args == null || args.size < 2) return false
        val msg = args[0] ?: return false
        if (!isWechatMessageClass(msg.javaClass)) return false
        if (args[1] != false) return false
        if (!isInNetSceneRevokeMsgCallback()) return false
        val type = messageObjectType(msg)
        if (!isMediaMessageType(type)) return false
        val msgId = messageObjectMsgId(msg)
        val outgoing = selfRecallMsgIds.contains(msgId) || messageObjectIsSend(msg)
        if (!outgoing) return false
        markSelfRecallMsgId(msgId)
        return true
    }

    private fun isInNetSceneRevokeMsgCallback(): Boolean {
        return Throwable().stackTrace.any { element ->
            element.methodName == "onGYNetEnd" &&
                element.className.startsWith("com.tencent.mm.modelsimple.")
        }
    }

    private fun installSelfRecallUpdateHook(context: FeatureContext) {
        var count = 0
        count += hookDatabaseUpdates("com.tencent.wcdb.database.SQLiteDatabase", context)
        count += hookDatabaseUpdates("android.database.sqlite.SQLiteDatabase", context)
    }

    private fun hookDatabaseUpdates(className: String, context: FeatureContext): Int {
        val dbClass = KavaReflector.loadClass(className, context.hostClassLoader())
            ?: return 0
        var count = 0
        for (method in KavaReflector.declaredMethods(dbClass)) {
            if (!isUpdateMethod(method)) continue
            HookRegistry.get().hook(method, object : HookCallback {
                override fun before(param: HookParam) {
                    if (!isAntiRecallEnabled(context) || !keepSelfRecallEnabled(context)) return
                    if (!fixSelfRecallUpdateValues(param.args)) return
                }
            })
            count++
        }
        return count
    }

    private fun isUpdateMethod(method: Method): Boolean {
        if (method.returnType != Integer.TYPE) return false
        if (method.name != "update" && method.name != "updateWithOnConflict") return false
        return method.parameterTypes.any { ContentValues::class.java.isAssignableFrom(it) }
    }

    private fun fixSelfRecallUpdateValues(args: Array<Any?>?): Boolean {
        if (args == null) return false
        val table = tableArg(args)
        if (!isMessageTable(table)) return false
        val values = contentValuesArg(args) ?: return false
        val content = values.getAsString("content").orEmpty()
        val type = runCatching { values.getAsInteger("type") ?: 0 }.getOrDefault(0)
        if (!isWechatRecallType(type) && !content.contains("撤回") && !content.contains("revokemsg", ignoreCase = true)) {
            return false
        }
        val msgId = msgIdFromWhere(whereClauseArg(args), stringArrayArg(args))
        if (msgId <= 0L) return false
        val rawRow = rawMessageRows[msgId] ?: queryRawMessageRow(table, msgId)?.also {
            rememberRawMessageRow(msgId, it)
        }
        val original = WeChatApis.messageStore()?.getMessageById(msgId)
        val self = selfRecallMsgIds.contains(msgId) || original?.isSend() == true
        if (self) {
            markSelfRecallMsgId(msgId)
            restoreRawRow(values, rawRow)
            values.put("type", original?.type?.takeIf { it > 0 && !isWechatRecallType(it) } ?: 1)
            values.put("isSend", original?.isSend ?: 1)
            if (original != null && original.status > 0) values.put("status", original.status)
            if (original != null) {
                if (original.imagePath.isNotBlank()) values.put("imgPath", original.imagePath)
                if (original.reserved.isNotBlank()) values.put("reserved", original.reserved)
                if (original.translatedContent.isNotBlank()) values.put("transContent", original.translatedContent)
                if (original.msgSource.isNotBlank()) values.put("msgSource", original.msgSource)
                if (original.flag != 0) values.put("flag", original.flag)
            }
            if (content.contains("撤回") || content.contains("revokemsg", ignoreCase = true)) {
                val originalContent = original?.content.orEmpty()
                if (originalContent.isNotBlank()) values.put("content", originalContent)
            }
        }
        return self
    }

    private fun queryRawMessageRow(table: String, msgId: Long): Map<String, Any>? {
        val db = WeChatApis.database() ?: return null
        queryRawMessageRowInTable(table, msgId)?.let { return it }
        for (candidate in db.messageTables()) {
            queryRawMessageRowInTable(candidate, msgId)?.let { return it }
        }
        return queryRawMessageRowInTable("message", msgId)
    }

    private fun queryRawMessageRowInTable(table: String, msgId: Long): Map<String, Any>? {
        if (table.isBlank()) return null
        val db = WeChatApis.database() ?: return null
        return runCatching {
            db.query(
                "SELECT * FROM ${quoteSqlName(table)} WHERE msgId=? LIMIT 1",
                arrayOf(msgId.toString())
            ).firstOrNull()
        }.getOrNull()
    }

    private fun restoreRawRow(values: ContentValues, rawRow: Map<String, Any>?) {
        if (rawRow == null) return
        for ((key, value) in rawRow) {
            if (key.isBlank() || NEVER_RESTORE_COLUMNS.contains(key.lowercase(Locale.US))) continue
            putContentValue(values, key, value)
        }
    }

    private fun putContentValue(values: ContentValues, key: String, value: Any) {
        when (value) {
            is ByteArray -> values.put(key, value)
            is String -> values.put(key, value)
            is Int -> values.put(key, value)
            is Long -> values.put(key, value)
            is Short -> values.put(key, value)
            is Float -> values.put(key, value)
            is Double -> values.put(key, value)
            is Boolean -> values.put(key, value)
            else -> values.put(key, value.toString())
        }
    }

    private fun markSelfRecallMessage(info: WeChatRecalledMessage?) {
        val msgId = info?.message?.msgId ?: 0L
        if (msgId > 0L) markSelfRecallMsgId(msgId)
    }

    private fun markSelfRecallMsgId(msgId: Long) {
        if (msgId <= 0L) return
        selfRecallMsgIds.add(msgId)
        if (selfRecallMsgIds.size > MAX_CACHED_MESSAGES) {
            selfRecallMsgIds.take((selfRecallMsgIds.size - MAX_CACHED_MESSAGES).coerceAtLeast(0)).forEach { selfRecallMsgIds.remove(it) }
        }
    }

    private fun rememberRawMessageRow(msgId: Long, row: Map<String, Any>) {
        synchronized(rawMessageRows) {
            rawMessageRows[msgId] = row
            val keys = rawMessageRows.keys.iterator()
            while (rawMessageRows.size > MAX_CACHED_MESSAGES && keys.hasNext()) {
                rawMessageRows.remove(keys.next())
            }
        }
    }

    private fun resolveRecalledInfo(
        talker: String,
        svrId: Long,
        payloadInfo: WeChatRecalledMessage?
    ): WeChatRecalledMessage? {
        var merged = payloadInfo
        val message = resolveRecalledMessage(talker, svrId, payloadInfo)
        if (message != null) {
            val fromMessage = WeChatRecalledMessage.fromMessage(message)
            merged = merged?.merge(fromMessage) ?: fromMessage
        }
        return merged
    }

    private fun resolveRecalledMessage(
        talker: String,
        svrId: Long,
        payloadInfo: WeChatRecalledMessage?
    ): WeChatMessage? {
        for (id in recallLookupIds(svrId, payloadInfo)) {
            messageCache[cacheKey(talker, id)]?.let { return it }
            val message = WeChatApis.messageStore()?.getMessageById(id)
                ?: WeChatApis.messageStore()?.getMessageBySvrId(talker, id)
                ?: WeChatApis.messageStore()?.getMessageBySvrId(id)
            if (message != null) {
                rememberMessage(message)
                return message
            }
        }
        return null
    }

    private fun normalizeMillis(createTime: Long): Long {
        return if (createTime > 0L && createTime < 10_000_000_000L) createTime * 1000L else createTime
    }

    private fun recallLookupIds(svrId: Long, payloadInfo: WeChatRecalledMessage?): List<Long> =
        AntiRecallKeys.lookupIds(svrId, payloadInfo?.originSvrId ?: 0L, payloadInfo?.newMsgId ?: 0L)

    private fun resolveRecallEventTime(payload: Any?): Long {
        val addMsg = KavaReflector.readField(payload, "a")
        val selfWxId = WeChatApis.account()?.selfWxId().orEmpty()
        val createTimeSeconds = runCatching {
            WeChatApis.messageParser()?.parseAddMsg(addMsg, selfWxId)?.createTimeSeconds ?: 0L
        }.getOrDefault(0L)
        return normalizeMillis(createTimeSeconds).takeIf { it > 0L } ?: System.currentTimeMillis()
    }

    private fun cleanWxId(value: String): String {
        return value.substringBefore(":").trim()
    }

    private fun recallHandledKey(talker: String, svrId: Long, payloadInfo: WeChatRecalledMessage?): String {
        val id = if (isSelfRecall(payloadInfo)) {
            svrId
        } else {
            payloadInfo?.originSvrId?.takeIf { it > 0L }
                ?: payloadInfo?.newMsgId?.takeIf { it > 0L }
                ?: svrId
        }
        return "$talker:$id"
    }

    private fun isHandled(key: String): Boolean {
        if (key.isBlank()) return false
        return handledRecalls.contains(key)
    }

    private fun markHandled(key: String) {
        if (key.isBlank()) return
        handledRecalls.add(key)
        if (handledRecalls.size > MAX_CACHED_MESSAGES) {
            handledRecalls.take((handledRecalls.size - MAX_CACHED_MESSAGES).coerceAtLeast(0)).forEach { handledRecalls.remove(it) }
        }
    }

    private fun cacheKey(talker: String, svrId: Long): String = "$talker:$svrId"

    private fun parseRevokePayload(
        talker: String,
        originSvrId: Long,
        payload: Any?,
        replaceMsg: String
    ): WeChatRecalledMessage? {
        val addMsg = KavaReflector.readField(payload, "a")
        val commandContent = decodeStringField(addMsg, "h")
        val rawFrom = decodeStringField(addMsg, "e")
        val from = when {
            isSelfRevokeText(replaceMsg) -> SELF_REVOKE_SENDER
            isUsefulSender(talker, rawFrom) -> rawFrom
            else -> revokeNameFromText(replaceMsg)
        }
        val to = decodeStringField(addMsg, "f")
        val originFromXml = xmlLong(commandContent, "msgid")
        val newMsgId = (KavaReflector.readField(addMsg, "r") as? Number)?.toLong()
            ?: xmlLong(commandContent, "newmsgid")
            ?: 0L
        val flag = payloadFlag(payload)
        val resolvedOrigin = originFromXml ?: originSvrId
        if (from.isBlank() && to.isBlank() && resolvedOrigin <= 0L && newMsgId <= 0L) {
            return null
        }
        return WeChatRecalledMessage(
            resolvedOrigin,
            newMsgId,
            talker,
            from,
            to,
            0L,
            "",
            "",
            flag,
            null
        )
    }

    private fun revokeNameFromText(text: String): String {
        if (text.isBlank()) return ""
        val quoted = Regex("[\"“](.*?)[\"”]\\s*撤回").find(text)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        if (!quoted.isNullOrBlank()) return quoted
        return text.substringBefore("撤回").trim().trim('"', '“', '”')
    }

    private fun isUsefulSender(talker: String, value: String): Boolean {
        if (value.isBlank()) return false
        if (isGroupTalker(talker) && value == talker) return false
        return !value.endsWith("@chatroom") && !value.endsWith("@im.chatroom")
    }

    private fun isSelfRecall(info: WeChatRecalledMessage?): Boolean {
        val message = info?.message
        if (message?.isSend() == true) return true
        val self = WeChatApis.account()?.selfWxId().orEmpty()
        val sender = cleanWxId(info?.bestSender().orEmpty())
        if (sender == SELF_REVOKE_SENDER || sender.startsWith("你撤回")) return true
        return self.isNotBlank() && sender == self
    }

    private fun isSelfRevokeText(text: String): Boolean {
        val raw = text.trim()
        return raw.startsWith("你撤回") || raw.startsWith("\"你\"撤回") || raw.startsWith("“你”撤回")
    }

    private fun isGroupTalker(talker: String): Boolean {
        return talker.endsWith("@chatroom") || talker.endsWith("@im.chatroom")
    }

    private fun isWechatRecallType(type: Int): Boolean {
        return type == RECALLED_MESSAGE_TYPE ||
            type == SELF_RECALLED_MESSAGE_TYPE ||
            type == MEDIA_RECALLED_MESSAGE_TYPE
    }

    private fun isMediaMessageType(type: Int): Boolean {
        return type == 3 || type == 34 || type == 43 || type == 47
    }

    private fun payloadFlag(payload: Any?): Int {
        val value = KavaReflector.readField(payload, "c") ?: KavaReflector.readField(payload, "d")
        return (value as? Number)?.toInt() ?: 0
    }

    private fun tableArg(args: Array<Any?>): String {
        val first = args.firstOrNull() as? String
        if (!first.isNullOrBlank()) return first
        return args.filterIsInstance<String>().firstOrNull { isMessageTable(it) }.orEmpty()
    }

    private fun isMessageTable(value: String): Boolean {
        val table = value.trim('`', '"', '[', ']')
        return table.equals("message", ignoreCase = true) ||
            table.startsWith("message", ignoreCase = true) ||
            table.contains("message", ignoreCase = true)
    }

    private fun quoteSqlName(value: String): String {
        return "`${value.replace("`", "``")}`"
    }

    private fun contentValuesArg(args: Array<Any?>): ContentValues? {
        return args.firstOrNull { it is ContentValues } as? ContentValues
    }

    private fun whereClauseArg(args: Array<Any?>): String {
        var afterValues = false
        for (arg in args) {
            if (arg is ContentValues) {
                afterValues = true
                continue
            }
            if (afterValues && arg is String) return arg
        }
        return ""
    }

    private fun stringArrayArg(args: Array<Any?>): Array<String>? {
        return args.firstOrNull { it is Array<*> && it.javaClass.componentType == String::class.java } as? Array<String>
    }

    private fun msgIdFromWhere(whereClause: String, whereArgs: Array<String>?): Long {
        if (whereClause.isBlank() || whereArgs.isNullOrEmpty()) return 0L
        if (!whereClause.contains("msgId", ignoreCase = true)) return 0L
        return whereArgs.firstNotNullOfOrNull { it.toLongOrNull()?.takeIf { value -> value > 0L } } ?: 0L
    }

    private fun decodeStringField(target: Any?, fieldName: String): String {
        val value = KavaReflector.readField(target, fieldName) ?: return ""
        if (value is String) return value
        for (name in arrayOf("d", "e", "f", "g", "a")) {
            val inner = KavaReflector.readField(value, name)
            if (inner is String && inner.isNotBlank()) return inner
        }
        return ""
    }

    private fun xmlLong(xml: String, tag: String): Long? {
        if (xml.isBlank()) return null
        val value = Regex("<$tag\\b[^>]*>\\s*(.*?)\\s*</$tag>", RegexOption.IGNORE_CASE)
            .find(xml)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace("<![CDATA[", "")
            ?.replace("]]>", "")
            ?.trim()
        return value?.toLongOrNull()
    }

    private fun locateRevokeEntries(context: FeatureContext): List<RevokeEntry> {
        loadCachedMethods(context, "revoke_entries")
            .filter { isRevokeEntry(it) }
            .takeIf { it.isNotEmpty() }
            ?.map { RevokeEntry(it, null) }
            ?.let { return it }
        val anchors = REVOKE_ENTRY_ANCHORS
        val result = LinkedHashMap<String, RevokeEntry>()
        for (strings in anchors) {
            for (entry in findRevokeEntriesByStrings(context, *strings)) {
                result[entry.method.toGenericString()] = entry
            }
            if (result.isNotEmpty()) break
        }
        saveCachedMethods(context, "revoke_entries", result.values.map { it.method })
        return result.values.toList()
    }

    private fun locateMsgProcessingClearMethods(context: FeatureContext): List<Method> {
        loadCachedMethods(context, "msg_processing_clear")
            .filter { isMsgProcessingClearByMessage(it) || isMsgProcessingClearByKey(it) }
            .takeIf { it.isNotEmpty() }
            ?.let { return it }
        return runCatching {
            val methods = AntiRecallLocators.findMsgProcessingClear(context).flatMap { data ->
                val owner = data.getMethodInstance(context.hostClassLoader()).declaringClass
                KavaReflector.declaredMethods(owner).filter { method ->
                    isMsgProcessingClearByMessage(method) || isMsgProcessingClearByKey(method)
                }
            }.distinctBy { it.toGenericString() }
            saveCachedMethods(context, "msg_processing_clear", methods)
            methods
        }.getOrElse {
            logError("定位媒体处理信息清理方法失败", it)
            emptyList()
        }
    }

    private fun locateLegacySelfRecallMediaCleanupMethods(context: FeatureContext): List<Method> {
        loadCachedMethods(context, "legacy_self_recall_media_cleanup")
            .filter { isLegacySelfRecallMediaCleanupMethod(it) }
            .takeIf { it.isNotEmpty() }
            ?.let { return it }
        return runCatching {
            val methods = AntiRecallLocators.findLegacyRevokeScene(context).flatMap { data ->
                data.invokes.mapNotNull { invoke ->
                    runCatching { invoke.getMethodInstance(context.hostClassLoader()) }.getOrNull()
                }
            }.filter { method ->
                isLegacySelfRecallMediaCleanupMethod(method)
            }.distinctBy { it.toGenericString() }
            saveCachedMethods(context, "legacy_self_recall_media_cleanup", methods)
            methods
        }.getOrElse {
            logError("定位旧版自己撤回媒体清理方法失败", it)
            emptyList()
        }
    }

    private fun isLegacySelfRecallMediaCleanupMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return method.returnType == Void.TYPE &&
            types.size == 2 &&
            isWechatMessageClass(types[0]) &&
            types[1] == java.lang.Boolean.TYPE
    }

    private fun isMsgProcessingClearByMessage(method: Method): Boolean {
        val types = method.parameterTypes
        return method.returnType == Void.TYPE &&
            types.size == 1 &&
            isWechatMessageClass(types[0])
    }

    private fun isMsgProcessingClearByKey(method: Method): Boolean {
        val types = method.parameterTypes
        return method.returnType == Void.TYPE &&
            types.size == 2 &&
            types[0] == String::class.java &&
            types[1] == java.lang.Long.TYPE
    }

    private fun findRevokeEntriesByStrings(context: FeatureContext, vararg strings: String): List<RevokeEntry> {
        return runCatching {
            AntiRecallLocators.findRevokeEntries(context, strings).mapNotNull { data ->
                val method = runCatching { data.getMethodInstance(context.hostClassLoader()) }.getOrNull()
                    ?: return@mapNotNull null
                if (isRevokeEntry(method)) RevokeEntry(method, data) else null
            }
        }.getOrElse {
            logError("防撤回入口定位失败", it)
            emptyList()
        }
    }

    private fun loadCachedMethods(context: FeatureContext, name: String): List<Method> {
        val prefs = methodCachePrefs ?: return emptyList()
        return DexMethodCache.loadList(prefs, methodCacheKey(context), context.hostClassLoader(), name)
    }

    private fun saveCachedMethods(context: FeatureContext, name: String, methods: List<Method>) {
        val prefs = methodCachePrefs ?: return
        if (methods.isEmpty()) {
            DexMethodCache.clear(prefs, methodCacheKey(context), name)
        } else {
            DexMethodCache.saveList(prefs, methodCacheKey(context), name, methods)
        }
    }

    private fun isRevokeEntry(method: Method): Boolean {
        val types = method.parameterTypes
        return method.returnType == Void.TYPE &&
            types.size == 6 &&
            types[0] == String::class.java &&
            types[1] == java.lang.Long.TYPE &&
            types[3] == String::class.java &&
            types[4] == String::class.java &&
            types[5] == String::class.java
    }

    private fun isAntiRecallEnabled(context: FeatureContext): Boolean {
        return HchatStorage.preferences(context.hostContext(), AntiRecallSettings.PREFS_NAME)
            .getBoolean(AntiRecallSettings.KEY_ENABLE, AntiRecallSettings.DEFAULT_ENABLE)
    }

    private fun keepSelfRecallEnabled(context: FeatureContext): Boolean {
        return HchatStorage.preferences(context.hostContext(), AntiRecallSettings.PREFS_NAME)
            .getBoolean(AntiRecallSettings.KEY_KEEP_SELF_RECALL, AntiRecallSettings.DEFAULT_KEEP_SELF_RECALL)
    }

    private fun showNoticeEnabled(context: FeatureContext): Boolean {
        return HchatStorage.preferences(context.hostContext(), AntiRecallSettings.PREFS_NAME)
            .getBoolean(AntiRecallSettings.KEY_SHOW_NOTICE, AntiRecallSettings.DEFAULT_SHOW_NOTICE)
    }


    companion object {
        const val ID = "anti_recall"
        private const val TAG = "[Hchat:AntiRecall]"
        private val REVOKE_ENTRY_ANCHORS = arrayOf(
            arrayOf("doRevokeMsg xmlSrvMsgId", "summerbadcr get a revoke"),
            arrayOf("MM_DATA_SYSCMD_NEWXML_SUBTYPE_REVOKE", ".sysmsg.revokemsg.newmsgid"),
            arrayOf("ashutest::[oneliang][xml parse]", ".sysmsg.revokemsg.replacemsg")
        )
        private const val RECALL_ALPHA = 0.4f
        private const val MAX_CACHED_MESSAGES = 1000
        private const val SELF_REVOKE_SENDER = "你"
        private const val RECALLED_MESSAGE_TYPE = 268445456
        private const val SELF_RECALLED_MESSAGE_TYPE = 268445458
        private const val MEDIA_RECALLED_MESSAGE_TYPE = 285222674
        private val NEVER_RESTORE_COLUMNS = setOf("rowid")
    }

    private data class StyledRow(
        val content: View,
        val badge: TextView,
        val preDraw: ViewTreeObserver.OnPreDrawListener,
        /** 内容文本快照：绑定当时可能还没填文本，首次 preDraw 时补记，之后用于发现行复用。 */
        var textSnapshot: String
    )

    private data class RevokeEntry(
        val method: Method,
        val data: MethodData?
    )
}
