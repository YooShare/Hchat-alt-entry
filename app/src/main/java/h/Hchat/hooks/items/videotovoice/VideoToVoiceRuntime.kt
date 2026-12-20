package h.Hchat.hooks.items.videotovoice

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import h.Hchat.hooks.api.core.WeChatApis
import h.Hchat.hooks.api.media.WeChatVideoApi
import h.Hchat.hooks.api.message.SingleMessageMenuLocator
import h.Hchat.hooks.api.model.WeChatMessageTypes
import h.Hchat.hooks.core.FeatureContext
import h.Hchat.hooks.core.HookCallback
import h.Hchat.hooks.core.HookParam
import h.Hchat.hooks.core.HookRegistry
import h.Hchat.hooks.items.selectedmessages.SelectedMessageContactRepository
import h.Hchat.hooks.items.selectedmessages.SelectedMessageSnapshot
import h.Hchat.ui.miuix.VoiceForwardMiuixDialog
import h.Hchat.ui.miuix.postAfterDialogClose
import h.Hchat.utils.HLog
import h.Hchat.utils.KavaReflector
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 视频转语音：长按聊天里的视频消息，把视频声音转成语音消息发到当前聊天。 */
internal class VideoToVoiceRuntime(
    private val context: FeatureContext,
    private val logger: (String, Throwable?) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Hchat-VideoToVoice").apply { isDaemon = true }
    }
    private val hookedMethods = Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Method, Boolean>())
    private val bindings = Collections.synchronizedMap(WeakHashMap<MenuItem, VideoBinding>())
    private val bindingsByGroup = Collections.synchronizedMap(WeakHashMap<Int, VideoBinding>())

    @Synchronized
    fun install(): Boolean {
        val createHooked = SingleMessageMenuLocator.menuCreateMethods(context, logger).count { method ->
            hook(method, object : HookCallback {
                override fun after(param: HookParam) {
                    addMenu(param)
                }
            })
        }
        val clickHooked = SingleMessageMenuLocator.menuClickMethods(context, logger).count { method ->
            hook(method, object : HookCallback {
                override fun before(param: HookParam) {
                    handleClick(param)
                }
            })
        }
        if (createHooked <= 0) logger("视频转语音菜单创建Hook未安装", null)
        if (clickHooked <= 0) logger("视频转语音菜单点击Hook未安装", null)
        return createHooked > 0 && clickHooked > 0
    }

    fun destroy() {
        bindings.clear()
        bindingsByGroup.clear()
        executor.shutdownNow()
    }

    private fun hook(method: Method, callback: HookCallback): Boolean {
        if (Modifier.isAbstract(method.modifiers) || method.declaringClass.isInterface) return false
        if (!hookedMethods.add(method)) return true
        return runCatching {
            HookRegistry.get().hook(KavaReflector.accessible(method) ?: method, callback)
            true
        }.getOrElse {
            hookedMethods.remove(method)
            logger("视频转语音Hook安装失败: " + method.toGenericString(), it)
            false
        }
    }

    private fun addMenu(param: HookParam) {
        bindings.clear()
        bindingsByGroup.clear()
        val args = param.args ?: return
        val menu = args.getOrNull(0) ?: return
        val view = args.getOrNull(1) as? View ?: return
        val nativeMessage = resolveNativeMessage(view.tag) ?: return
        if (nativeMessageType(nativeMessage) != WeChatMessageTypes.VIDEO) return
        if (!VideoToVoiceSettings.enabled(context.hostContext())) return
        val groupId = readMenuGroupId(menu)
        if (findMenuItem(menu, MENU_ITEM_ID) != null) return
        val item = addIconMenuItem(menu, view, groupId, MENU_ITEM_ID, MENU_TITLE) ?: return
        val binding = VideoBinding(nativeMessage, WeakReference(view))
        bindings[item] = binding
        bindingsByGroup[groupId] = binding
    }

    private fun handleClick(param: HookParam) {
        val item = param.args?.firstNotNullOfOrNull { it as? MenuItem } ?: return
        if (item.itemId != MENU_ITEM_ID) return
        val binding = bindings.remove(item) ?: bindingsByGroup.remove(item.groupId) ?: return
        bindings.clear()
        bindingsByGroup.clear()
        val activity = findActivity(binding.view.get()?.context)
            ?: (WeChatApis.currentActivity()?.currentActivity() as? Activity)
        val snapshot = runCatching { SelectedMessageSnapshot.fromNative(binding.nativeMessage) }.getOrNull()
        if (snapshot == null) {
            toast(activity, "无法读取该视频消息")
            return
        }
        HLog.d("$TAG handleClick: snapshot ok msgId=" + snapshot.msgId + " type=" + snapshot.type +
            " imagePath=" + snapshot.imagePath + " retransmit=" + (snapshot.retransmit?.fileName ?: "") +
            " videoDurSec=" + snapshot.videoDurationSeconds + "，提交解析任务")
        executor.execute {
            val clickAt = SystemClock.elapsedRealtime()
            val videoPath = resolveVideoPath(snapshot)
            HLog.d("$TAG resolveVideoPath 返回: path=" + videoPath + " cost_ms=" + (SystemClock.elapsedRealtime() - clickAt))
            if (videoPath.isBlank()) {
                HLog.d("$TAG resolveVideoPath 为空 → toast 无法定位视频文件")
                toastMain(activity, "无法定位视频文件，请先播放一次该视频")
                return@execute
            }
            val durationAt = SystemClock.elapsedRealtime()
            val durationMs = videoDurationMillis(videoPath, snapshot.videoDurationSeconds)
            HLog.d("$TAG videoDurationMillis: " + durationMs + " cost_ms=" + (SystemClock.elapsedRealtime() - durationAt))
            if (durationMs <= 0) {
                toastMain(activity, "视频没有可用的音频")
                return@execute
            }
            if (durationMs > MAX_VOICE_MILLIS) {
                toastMain(activity, "视频超过 60 秒，微信语音最长支持 60 秒")
                return@execute
            }
            HLog.d("$TAG main.post → pickTargetAndSend")
            main.post { pickTargetAndSend(activity, videoPath, durationMs) }
        }
    }

    /** 转换前先让用户选择发送对象，不再直接发到当前聊天。 */
    private fun pickTargetAndSend(activity: Activity?, videoPath: String, durationMs: Int) {
        HLog.d("$TAG pickTargetAndSend enter: activity=" + activity?.javaClass?.simpleName + " dur=" + durationMs)
        activity ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val deliver: (List<VoiceForwardMiuixDialog.ContactItem>) -> Unit = { contacts ->
            HLog.d("$TAG deliver: contacts=" + contacts.size)
            if (contacts.isEmpty()) {
                toast(activity, "没有可用联系人")
            } else {
                HLog.d("$TAG showContacts 调用: contacts=" + contacts.size)
                VoiceForwardMiuixDialog.showContacts(
                    activity = activity,
                    contacts = contacts,
                    onConfirm = { selected ->
                        val target = selected.firstOrNull() ?: return@showContacts
                        toast(activity, "正在转换并发送给 " + target.label)
                        executor.execute {
                            val ok = runCatching {
                                WeChatApis.media()?.sendVoice(target.id, videoPath, durationMs) == true
                            }.getOrElse {
                                logger("视频转语音发送异常", it)
                                false
                            }
                            HLog.d("$TAG 视频转语音: target=" + target.id + " durationMs=" + durationMs + " ok=" + ok)
                            toastMain(activity, if (ok) "已转为语音发送" else "视频转语音失败")
                        }
                    },
                    onDismiss = {},
                    title = "选择语音发送对象",
                    confirmText = "发送",
                    showGroupFilter = true,
                    singleSelection = true
                )
            }
        }
        val cachedContacts = SelectedMessageContactRepository.cached(true)
        HLog.d("$TAG 联系人缓存: " + (cachedContacts?.size ?: -1))
        if (cachedContacts != null) {
            deliver(cachedContacts)
            return
        }
        // 联系人加载通常只需几毫秒（实测 4~6ms）：不为它先弹一轮 loading 弹窗（Compose 首帧要 150ms+）。
        // 延迟 LOADING_DIALOG_DELAY_MS 再显示 loading；如果 load 在此之前完成，直接进联系人弹窗（同 cache-hit 路径）。
        val pendingLoading = java.util.concurrent.atomic.AtomicReference<VoiceForwardMiuixDialog.DialogHandle?>()
        val showLoadingSoon = Runnable {
            HLog.d("$TAG load 超过 " + LOADING_DIALOG_DELAY_MS + "ms，显示 showLoading")
            pendingLoading.set(
                VoiceForwardMiuixDialog.showLoading(
                    activity = activity,
                    onDismiss = {},
                    title = "选择语音发送对象",
                    message = "正在载入联系人..."
                )
            )
            HLog.d("$TAG showLoading 显示完成")
        }
        main.postDelayed(showLoadingSoon, LOADING_DIALOG_DELAY_MS)
        HLog.d("$TAG 提交 load(true)，延迟 " + LOADING_DIALOG_DELAY_MS + "ms 显示 loading")
        executor.execute {
            val loadAt = SystemClock.elapsedRealtime()
            HLog.d("$TAG load(true) 开始")
            val result = runCatching { SelectedMessageContactRepository.load(true) }
            HLog.d("$TAG load(true) 结束: ok=" + result.isSuccess + " n=" + result.getOrNull()?.size +
                " cost_ms=" + (SystemClock.elapsedRealtime() - loadAt))
            main.post {
                main.removeCallbacks(showLoadingSoon)
                val loading = pendingLoading.get()
                if (loading != null) {
                    HLog.d("$TAG main.post: loading.close() 开始")
                    loading.close()
                    HLog.d("$TAG main.post: loading.close() 结束 → postAfterDialogClose 后 deliver")
                    // 关闭 loading 弹窗后先等一帧再显示联系人弹窗；同帧连续 show 会让界面卡死。
                    postAfterDialogClose(activity) {
                        result.onSuccess(deliver).onFailure {
                            logger("视频转语音载入联系人失败", it)
                            toast(activity, "联系人列表不可用")
                        }
                    }
                } else {
                    HLog.d("$TAG load 在延迟内完成，直接 deliver（不显示 loading）")
                    result.onSuccess(deliver).onFailure {
                        logger("视频转语音载入联系人失败", it)
                        toast(activity, "联系人列表不可用")
                    }
                }
            }
        }
    }

    private fun resolveVideoPath(snapshot: SelectedMessageSnapshot): String {
        val nativeImgPath = runCatching {
            (KavaReflector.invokeMethod(snapshot.nativeMessage, "getImgPath")
                ?: KavaReflector.readField(snapshot.nativeMessage, "field_imgPath"))
                ?.toString()
                .orEmpty()
        }.getOrDefault("")
        val candidates = listOf(
            snapshot.retransmit?.fileName.orEmpty(),
            snapshot.imagePath,
            nativeImgPath
        )
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        HLog.d("$TAG 视频路径候选: " + candidates.joinToString(","))
        candidates.forEach { c -> HLog.d("$TAG 候选文件检查: " + c + " isFile=" + File(c).isFile) }
        candidates.firstOrNull { File(it).isFile }?.let { HLog.d("$TAG 命中本地候选文件"); return File(it).absolutePath }
        val videos = WeChatApis.media()?.videos()
        HLog.d("$TAG videos api: " + (videos != null))
        if (videos == null) return ""
        val resolved = candidates.firstNotNullOfOrNull { token ->
            val tokenAt = SystemClock.elapsedRealtime()
            HLog.d("$TAG resolvePathToken 开始: token=" + token)
            val p = videos.resolvePathToken(token)
            HLog.d("$TAG resolvePathToken 返回: token=" + token + " path=" + p.take(200) +
                " isFile=" + (p.isNotBlank() && File(p).isFile) + " cost_ms=" + (SystemClock.elapsedRealtime() - tokenAt))
            p.takeIf { it.isNotBlank() && File(it).isFile }
        }
        if (!resolved.isNullOrBlank()) { HLog.d("$TAG 本地路径解析命中: " + resolved); return resolved }
        HLog.d("$TAG 本地无文件，开始 downloadVideo 尝试")
        // 视频未下载：按 CDN 信息下载到缓存目录后再转换。
        return candidates.firstNotNullOfOrNull { token -> downloadVideo(videos, token) }.orEmpty()
    }

    private fun downloadVideo(videos: WeChatVideoApi, token: String): String {
        val downloadAt = SystemClock.elapsedRealtime()
        HLog.d("$TAG downloadVideo 开始: token=" + token)
        val infoAt = SystemClock.elapsedRealtime()
        val info = runCatching { videos.resolveDownloadInfo(token) }.getOrNull()
        HLog.d("$TAG resolveDownloadInfo: null=" + (info == null) + " cost_ms=" + (SystemClock.elapsedRealtime() - infoAt) +
            " md5=" + (info?.md5 ?: "") + " urlLen=" + (info?.cdnUrl?.length ?: 0) + " aesLen=" + (info?.aesKey?.length ?: 0))
        if (info == null) return ""
        val url = info.cdnUrl
        val aesKey = info.aesKey
        if (url.isBlank() || aesKey.isBlank()) {
            HLog.d("$TAG 视频缺少 CDN 信息: token=" + token)
            return ""
        }
        val dir = File(context.hostContext().cacheDir, "hchat_video").apply { mkdirs() }
        val name = info.md5.ifBlank { token.hashCode().toString() } + ".mp4"
        val target = File(dir, name)
        if (target.isFile && target.length() > 0L) { HLog.d("$TAG downloadVideo 缓存已存在: " + target.absolutePath); return target.absolutePath }
        val latch = CountDownLatch(1)
        val result = java.util.concurrent.atomic.AtomicReference("")
        val callback = object : WeChatVideoApi.DownloadCallback {
            override fun onSuccess(file: File?) {
                HLog.d("$TAG downloadCdn 回调 onSuccess: " + (file?.absolutePath ?: "null") + " size=" + (file?.length() ?: -1))
                if (file != null && file.isFile && file.length() > 0L) result.set(file.absolutePath)
                latch.countDown()
            }

            override fun onError(message: String?) {
                logger("视频转语音下载失败: " + message, null)
                latch.countDown()
            }
        }
        HLog.d("$TAG downloadCdn 提交: target=" + target.absolutePath)
        val startAt = SystemClock.elapsedRealtime()
        val started = runCatching {
            videos.downloadCdn(info.md5, url, aesKey, target.absolutePath, callback)
        }.getOrDefault(false)
        HLog.d("$TAG downloadCdn 返回: started=" + started + " cost_ms=" + (SystemClock.elapsedRealtime() - startAt))
        if (!started) return ""
        HLog.d("$TAG downloadCdn 等待回调（最多20s）")
        val awaitAt = SystemClock.elapsedRealtime()
        val awaited = latch.await(20, TimeUnit.SECONDS)
        HLog.d("$TAG downloadCdn 等待结束: awaited=" + awaited + " path=" + result.get() +
            " cost_ms=" + (SystemClock.elapsedRealtime() - awaitAt) + " total_ms=" + (SystemClock.elapsedRealtime() - downloadAt))
        return result.get()
    }

    private fun videoDurationMillis(path: String, fallbackSeconds: Int): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val millis = raw?.toLongOrNull() ?: 0L
            when {
                millis > 0L -> millis.toInt()
                fallbackSeconds > 0 -> fallbackSeconds * 1000
                else -> 0
            }
        } catch (throwable: Throwable) {
            if (fallbackSeconds > 0) fallbackSeconds * 1000 else 0
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun toast(activity: Activity?, text: String) {
        toastMain(activity, text)
    }

    private fun toastMain(activity: Activity?, text: String) {
        main.post {
            val target = activity ?: (WeChatApis.currentActivity()?.currentActivity() as? Activity)
            if (target != null && !target.isFinishing && !target.isDestroyed) {
                Toast.makeText(target, text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun findActivity(context: Context?): Activity? {
        var current = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }

    private fun addIconMenuItem(
        menu: Any,
        view: View,
        groupId: Int,
        itemId: Int,
        title: String
    ): MenuItem? {
        findMenuItem(menu, itemId)?.let { return it }
        val iconRes = menuIconResId(view)
        if (iconRes != 0) {
            val iconMethod = KavaReflector.declaredMethods(menu.javaClass).firstOrNull { method ->
                val types = method.parameterTypes
                method.name == "c" &&
                    types.size == 5 &&
                    types[0] == Integer.TYPE &&
                    types[1] == Integer.TYPE &&
                    types[2] == Integer.TYPE &&
                    types[3].isAssignableFrom(String::class.java) &&
                    types[4] == Integer.TYPE
            }
            if (KavaReflector.invokeSuccessfully(iconMethod, menu, groupId, itemId, 0, title, iconRes)) {
                return findMenuItem(menu, itemId)
            }
        }
        val added = KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title)
            ?: KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title as CharSequence)
        if (added is MenuItem) {
            if (iconRes != 0) runCatching { added.setIcon(iconRes) }
            return added
        }
        if (added != null) return findMenuItem(menu, itemId)
        val fallback = KavaReflector.invokeMethod(menu, "f", itemId, title)
            ?: KavaReflector.invokeMethod(menu, "f", itemId, title as CharSequence)
        return (fallback as? MenuItem) ?: findMenuItem(menu, itemId)
    }

    private fun menuIconResId(view: View?): Int {
        val iconContext = view?.context ?: WeChatApis.currentActivity()?.currentActivity() ?: return 0
        val resources = iconContext.resources
        val packageName = iconContext.packageName
        val candidates = arrayOf(
            "icons_filled_note_voiceinput",
            "icons_filled_finder_record_music",
            "icons_filled_grouptool",
            "icons_filled_share"
        )
        for (name in candidates) {
            for (type in arrayOf("raw", "drawable")) {
                val id = resources.getIdentifier(name, type, packageName)
                if (id != 0) return id
            }
        }
        return 0
    }

    private fun findMenuItem(menu: Any, itemId: Int): MenuItem? =
        KavaReflector.invokeMethod(menu, "findItem", itemId) as? MenuItem

    private fun readMenuGroupId(menu: Any): Int {
        val size = (KavaReflector.invokeMethod(menu, "size") as? Number)?.toInt() ?: 0
        for (index in 0 until size) {
            val item = KavaReflector.invokeMethod(menu, "getItem", index) as? MenuItem ?: continue
            return item.groupId
        }
        return 0
    }

    private fun addTextMenuItem(menu: Any, groupId: Int, itemId: Int, title: String): MenuItem? {
        val added = KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title)
            ?: KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title as CharSequence)
        if (added is MenuItem) return added
        if (added != null) return findMenuItem(menu, itemId)
        val fallback = KavaReflector.invokeMethod(menu, "f", itemId, title)
            ?: KavaReflector.invokeMethod(menu, "f", itemId, title as CharSequence)
        return (fallback as? MenuItem) ?: findMenuItem(menu, itemId)
    }

    private fun resolveNativeMessage(source: Any?): Any? {
        val tag = if (source is View) source.tag else source ?: return null
        if (isNativeMessageClass(tag.javaClass) && messageId(tag) > 0L) return tag
        var current: Class<*>? = tag.javaClass
        while (current != null && current != Any::class.java) {
            for (field in KavaReflector.declaredFields(current)) {
                if (KavaReflector.isStatic(field) || !isNativeMessageClass(field.type)) continue
                val value = KavaReflector.readField(field, tag) ?: continue
                if (messageId(value) > 0L) return value
            }
            current = current.superclass
        }
        current = tag.javaClass
        while (current != null && current != Any::class.java) {
            for (method in KavaReflector.declaredMethods(current)) {
                if (KavaReflector.isStatic(method) || method.parameterTypes.isNotEmpty()) continue
                if (!isNativeMessageClass(method.returnType)) continue
                val value = KavaReflector.invoke(method, tag) ?: continue
                if (messageId(value) > 0L) return value
            }
            current = current.superclass
        }
        return null
    }

    private fun isNativeMessageClass(clazz: Class<*>): Boolean =
        clazz.name.startsWith("com.tencent.mm.storage.")

    private fun nativeMessageType(message: Any): Int? {
        val type = (KavaReflector.invokeMethod(message, "getType") as? Number)?.toInt()
            ?: (KavaReflector.readField(message, "field_type") as? Number)?.toInt()
            ?: return null
        return WeChatMessageTypes.normalize(type)
    }

    private fun messageId(message: Any): Long {
        val method = KavaReflector.declaredMethods(message.javaClass).firstOrNull { candidate ->
            candidate.parameterTypes.isEmpty() &&
                candidate.name in setOf("getMsgId", "getMsgID", "getId") &&
                (candidate.returnType == java.lang.Long.TYPE || candidate.returnType == java.lang.Long::class.java)
        }
        if (method != null) {
            (KavaReflector.invoke(method, message) as? Number)?.toLong()?.let { return it }
        }
        for (name in arrayOf("field_msgId", "msgId", "msgID")) {
            (KavaReflector.readField(message, name) as? Number)?.toLong()?.let { return it }
        }
        return 0L
    }

    private data class VideoBinding(val nativeMessage: Any, val view: WeakReference<View>)

    companion object {
        const val TAG = "[Hchat:VideoToVoice]"
        private const val MENU_ITEM_ID = 0x7A2001
        private const val MENU_TITLE = "转语音发送"
        private const val MAX_VOICE_MILLIS = 60_000
        private const val LOADING_DIALOG_DELAY_MS = 150L
    }
}
