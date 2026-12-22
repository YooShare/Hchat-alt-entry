package h.Hchat.hooks.items.conversationtabs

import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.HorizontalScrollView
import android.widget.ListView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.RelativeLayout
import android.widget.FrameLayout
import h.Hchat.hooks.core.HookCallback
import h.Hchat.hooks.core.HookParam
import h.Hchat.hooks.core.DexInstallScheduler
import h.Hchat.hooks.core.FeatureContext
import h.Hchat.hooks.core.HookRegistry
import h.Hchat.hooks.items.conversationgroup.ConversationGroupHomeProjection
import h.Hchat.hooks.items.conversationgroup.ConversationGroupStorageLocator
import h.Hchat.preferences.HchatStorage
import h.Hchat.utils.HLog
import h.Hchat.utils.KavaReflector
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** A page-local overlay below the native title; no row hooks or scroll-time tree scans. */
internal object ConversationTabsRuntime {
    private const val TAG = "[Hchat:ConversationTabs]"
    private const val ROOT_TAG = "hchat:conversation-tabs-root"
    private const val GEOMETRY_SUPPRESS_MS = 400L
    private const val SCROLL_ANCHOR_TOLERANCE = 300
    /** 切标签后覆盖 Hchat 的 80ms + 350ms×5 重试链，窗口内才预调空 footer 检查。 */
    private const val TAB_SWITCH_FOOTER_WINDOW_MS = 2200L
    private const val HOST_TAG_ID = 0x48435401
    private const val MAIN_VIEW_CLASS = "com.tencent.mm.ui.conversation.MainUIView"
    private const val CONTENT_ID_NAME = "jlt"
    private const val ACTION_BAR_ID_NAME = "ei"
    private val main = Handler(Looper.getMainLooper())
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue<Runnable>(1),
        { task -> Thread(task, "Hchat-ConversationTabs").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy())
    private val reloadLock = Any()
    private val revision = AtomicLong()
    private val lifecycle = AtomicLong()
    private var pendingDelivery: Runnable? = null
    // Host 由标签栏自身持有；全局索引不能经 View/Activity 反向保活 MainUI。
    private val hosts = WeakHashMap<Any, WeakReference<Host>>()
    private val bitmaps = object : LruCache<String, Bitmap>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    @Volatile private var context: FeatureContext? = null
    private var hookedMainUi: Class<*>? = null
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var account = ""
    private var selectedId = "all"
    private var config = ConversationTabsConfig()
    private var loadedIcons: Map<String, Bitmap> = emptyMap()
    private var compiledFilters: Map<String, ConversationTabFilter> = emptyMap()
    @Volatile private var filter: ConversationTabFilter? = null
    @Volatile private var ready = false
    private val refresh = Runnable { ConversationGroupHomeProjection.refresh() }
    private var refreshChainTask: Runnable? = null
    private var hostAdapterRefreshTask: Runnable? = null
    private var refreshGeneration = 0L
    private var lastConfigLogSignature: String? = null
    private var lastPublishLogSignature: String? = null
    /** 8.0.81 的 ConversationStorage (com.tencent.mm.storage.n4)；仅 ListView 标签刷新用。 */
    @Volatile private var listViewConversationStorage: Any? = null

    private data class Host(
        val root: ViewGroup,
        val fixedParent: FrameLayout,
        val strip: HorizontalScrollView,
        val content: LinearLayout,
        var list: View? = null,
        var baseTopMargin: Int? = null,
        var appliedTopMargin: Int? = null,
        var scrollAnchorTop: Int = Int.MIN_VALUE,
        val actionBarId: Int,
        var actionBar: View? = null,
        val titleLocation: IntArray = IntArray(2),
        val parentLocation: IntArray = IntArray(2),
        var enabled: Boolean = false,
        var dirty: Boolean = true,
        var observer: ViewTreeObserver? = null,
        var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null,
        var drawListener: ViewTreeObserver.OnPreDrawListener? = null,
        var attachListener: View.OnAttachStateChangeListener? = null,
        val buttons: MutableList<Pair<String, LinearLayout>> = arrayListOf()
    )

    fun initialize(featureContext: FeatureContext) {
        if (context != null) return
        if (!installUiHooks(featureContext.hostClassLoader())) return
        synchronized(reloadLock) {
            lifecycle.incrementAndGet()
            context = featureContext
        }
        ConversationGroupHomeProjection.setTabFilter { filter }
        listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reload() }.also {
            HchatStorage.preferences(featureContext.hostContext(), ConversationTabsStore.PREFS_NAME)
                .registerOnSharedPreferenceChangeListener(it)
        }
        // Hosts created before the DexKit-backed feature initialization are rendered here too.
        reload()
    }

    /** Register before LauncherUI is created; this path does not need DexKit or account state. */
    @Synchronized
    fun installUiHooks(classLoader: ClassLoader): Boolean {
        val clazz = KavaReflector.loadClass("com.tencent.mm.ui.conversation.MainUI", classLoader)
            ?: run {
                HLog.e("$TAG 未找到 com.tencent.mm.ui.conversation.MainUI，标签分组未安装")
                return false
            }
        if (hookedMainUi == clazz) return true
        val layout = KavaReflector.findMethodRecursive(clazz, "getLayoutView") ?: run {
            HLog.e("$TAG 未找到 MainUI.getLayoutView，标签分组未安装")
            return false
        }
        val resume = KavaReflector.findMethodRecursive(clazz, "onResume") ?: return false
        val destroy = KavaReflector.findMethodRecursive(clazz, "onDestroy") ?: return false
        val rootField = KavaReflector.declaredFields(clazz).singleOrNull {
            !KavaReflector.isStatic(it) && it.type.name == MAIN_VIEW_CLASS
        } ?: run {
            HLog.e("$TAG 未找到 MainUI 的唯一 MainUIView 字段，标签分组未安装")
            return false
        }
        val hooks = arrayListOf<Any>()
        return runCatching {
            hooks += HookRegistry.get().hook(layout, object : HookCallback {
                override fun after(param: HookParam) {
                    if (param.hasThrowable || !clazz.isInstance(param.thisObject)) return
                    val original = param.result as? View ?: return
                    clearChangedAccount()
                    ensureHost(param.thisObject ?: return, original)
                    reload()
                }
            })
            hooks += HookRegistry.get().hook(resume, object : HookCallback {
                override fun after(param: HookParam) {
                    if (param.hasThrowable || !clazz.isInstance(param.thisObject)) return
                    clearChangedAccount()
                    // getLayoutView inflates a NEW root. Read the existing native root instead.
                    val root = KavaReflector.readField(rootField, param.thisObject ?: return) as? View
                    if (root != null) ensureHost(param.thisObject ?: return, root)
                    reload()
                }
            })
            hooks += HookRegistry.get().hook(destroy, object : HookCallback {
                override fun after(param: HookParam) {
                    if (!clazz.isInstance(param.thisObject)) return
                    hosts.remove(param.thisObject)?.get()?.let { removeHost(it) }
                    if (liveHosts().isEmpty()) synchronized(reloadLock) {
                        invalidateLoads()
                        filter = null; loadedIcons = emptyMap(); compiledFilters = emptyMap(); bitmaps.evictAll()
                    }
                }
            })
            hookedMainUi = clazz
            true
        }.getOrElse {
            hooks.forEach { hook -> HookRegistry.get().unhookHandle(hook) }
            HLog.e("$TAG 安装 MainUI 生命周期失败", it)
            false
        }
    }

    private fun ensureHost(owner: Any, root: View) {
        runCatching {
            val previous = hosts[owner]?.get()
            if (previous != null && previous.root === root &&
                previous.strip.parent === previous.fixedParent && findFixedParent(root) === previous.fixedParent) {
                previous.dirty = true
                return
            }
            if (previous != null) {
                hosts.remove(owner)
                removeHost(previous)
            }
            val host = attach(root) ?: return
            hosts[owner] = WeakReference(host)
            render(host)
        }.onFailure { HLog.e("$TAG 挂载顶栏失败", it) }
    }

    private fun attach(original: View): Host? {
        val root = original as? ViewGroup ?: run {
            HLog.e("$TAG MainUI.getLayoutView 返回的不是 ViewGroup: ${original.javaClass.name}")
            return null
        }
        val fixedParent = findFixedParent(root) ?: run {
            // getLayoutView() runs before MMActivityController adds the page to its
            // content layer. Wait for onResume, when the native bounce hierarchy exists.
            return null
        }
        val actionBarId = root.resources.getIdentifier(ACTION_BAR_ID_NAME, "id", "com.tencent.mm")
        if (actionBarId == 0 || fixedParent.findViewWithTag<View>(ROOT_TAG) != null) return null
        val strip = HorizontalScrollView(original.context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            visibility = View.GONE
            tag = ROOT_TAG
            id = View.generateViewId()
        }
        val row = LinearLayout(original.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        strip.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val stripParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        fixedParent.addView(strip, stripParams)
        strip.bringToFront()
        val host = Host(root, fixedParent, strip, row, actionBarId = actionBarId)
        strip.setTag(HOST_TAG_ID, host)
        host.attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) { observeGeometry(host) }
            override fun onViewDetachedFromWindow(view: View) {
                stopObservingGeometry(host)
                if (host.enabled) host.strip.visibility = View.INVISIBLE
            }
        }.also(root::addOnAttachStateChangeListener)
        return host
    }

    private fun liveHosts(): List<Host> {
        val current = arrayListOf<Host>()
        val entries = hosts.entries.iterator()
        while (entries.hasNext()) {
            val host = entries.next().value.get()
            if (host == null) entries.remove() else current.add(host)
        }
        return current
    }

    private fun removeHost(host: Host) {
        host.strip.setTag(HOST_TAG_ID, null)
        setHostEnabled(host, false)
        host.attachListener?.let(host.root::removeOnAttachStateChangeListener)
        (host.strip.parent as? ViewGroup)?.removeView(host.strip)
        host.content.removeAllViews()
        host.buttons.clear()
    }

    /** The controller's page-local content frame, outside any optional bounce wrapper. */
    private fun findFixedParent(root: View): FrameLayout? {
        val id = root.resources.getIdentifier(CONTENT_ID_NAME, "id", "com.tencent.mm")
        if (id == 0) return null
        var parent = root.parent
        while (parent is ViewGroup) {
            if (parent.id == id) return parent as? FrameLayout
            parent = parent.parent
        }
        return null
    }

    private fun findConversationList(root: ViewGroup): View? {
        for (index in 0 until root.childCount) {
            val child = root.getChildAt(index)
            val name = child.javaClass.name
            if (name == "com.tencent.mm.ui.conversation.ConversationListView" ||
                name == "com.tencent.mm.ui.conversation.recycler.ConversationRecyclerView") {
                if (child.visibility != View.GONE) return child
            }
        }
        return null
    }

    private fun setHostEnabled(host: Host, enabled: Boolean) {
        host.enabled = enabled
        host.dirty = true
        if (enabled) {
            // INVISIBLE participates in measurement but cannot flash over the status bar.
            host.strip.visibility = View.INVISIBLE
            observeGeometry(host)
        } else {
            stopObservingGeometry(host)
            restoreListGeometry(host)
            host.strip.visibility = View.GONE
        }
    }

    private fun observeGeometry(host: Host) {
        if (!host.enabled || !host.root.isAttachedToWindow) return
        val observer = host.root.viewTreeObserver
        if (host.observer === observer) return
        stopObservingGeometry(host)
        host.dirty = true
        host.observer = observer
        host.layoutListener = ViewTreeObserver.OnGlobalLayoutListener { host.dirty = true }
            .also(observer::addOnGlobalLayoutListener)
        host.drawListener = ViewTreeObserver.OnPreDrawListener {
            runCatching { updateGeometry(host) }.getOrElse {
                setHostEnabled(host, false)
                HLog.e("$TAG 更新标签栏坐标失败", it)
                true
            }
        }.also(observer::addOnPreDrawListener)
    }

    private fun stopObservingGeometry(host: Host) {
        host.observer?.takeIf { it.isAlive }?.let { observer ->
            host.layoutListener?.let(observer::removeOnGlobalLayoutListener)
            host.drawListener?.let(observer::removeOnPreDrawListener)
        }
        host.observer = null
        host.layoutListener = null
        host.drawListener = null
    }

    private fun updateGeometry(host: Host): Boolean {
        if (!host.enabled || host.strip.parent !== host.fixedParent) return true
        if (host.dirty) {
            host.dirty = false
            val list = findConversationList(host.root)
            if (host.list !== list) {
                restoreListGeometry(host)
                host.list = list
                host.baseTopMargin = null
                host.appliedTopMargin = null
            }
            if (host.actionBar?.isAttachedToWindow != true ||
                host.actionBar?.rootView !== host.root.rootView) {
                host.actionBar = host.root.rootView.findViewById(host.actionBarId)
            }
        }
        val actionBar = host.actionBar
        val list = host.list
        val stripHeight = host.strip.measuredHeight
        // 分类为空时原生列表高度会被压缩/重建，此时继续叠加 topMargin 会把
        // 列表整体推到屏幕中部，留下巨大空白。空列表只恢复原生间距。
        if (!host.root.isShown || actionBar == null || !actionBar.isShown ||
            actionBar.height <= 0 || host.fixedParent.height <= 0 ||
            list?.parent !== host.root || stripHeight <= 0) {
            host.strip.visibility = View.INVISIBLE
            return true
        }
        val listParams = list.layoutParams as? RelativeLayout.LayoutParams ?: run {
            host.strip.visibility = View.INVISIBLE
            return true
        }
        val current = listParams.topMargin
        // 8.0.81 ListView：顶部 TaskBarContainer（小程序「最近」页）是列表头部，正常被滚出视口
        // （child0.top=-2254）。切标签后列表数据缩短，ListView 会把滚动锚点临时挪到 -830 →
        // 露出任务栏 1–2 帧（vc2260 逐帧：TaskBarContainer@-830，36ms 后回 -2254）。
        // 切换窗口内发现锚点朝任务栏方向偏移时，preDraw 里先拉回并取消当帧绘制。
        if (list is ListView) {
            val first = list.getChildAt(0)
            if (first != null && first.javaClass.simpleName == "TaskBarContainer") {
                val top = first.top
                if (host.scrollAnchorTop == Int.MIN_VALUE) host.scrollAnchorTop = top
                val inSwitchWindow = android.os.SystemClock.uptimeMillis() <= tabSwitchFooterUntil
                if (inSwitchWindow && top > host.scrollAnchorTop + SCROLL_ANCHOR_TOLERANCE) {
                    list.setSelectionFromTop(0, host.scrollAnchorTop)
                    HLog.d("$TAG 几何: 滚动回锚 anchor=" + host.scrollAnchorTop + " top=" + top)
                    return false
                }
                // 不同标签的数据量不同，可达的 max scroll/top 也不同；非异常时让 anchor 跟上当前 top，
                // 避免 anchor 停留在不可达的旧值导致每次都判超差、setSelectionFromTop 被 clamp 死循环。
                host.scrollAnchorTop = top
            }
        } else if (list is ViewGroup && list.javaClass.name.contains("ConversationRecyclerView")) {
            val first = list.getChildAt(0)
            if (first != null && first.javaClass.simpleName == "TaskBarContainer") {
                val top = first.top
                if (host.scrollAnchorTop == Int.MIN_VALUE) host.scrollAnchorTop = top
                val inSwitchWindow = android.os.SystemClock.uptimeMillis() <= tabSwitchFooterUntil
                if (inSwitchWindow && top > host.scrollAnchorTop + SCROLL_ANCHOR_TOLERANCE) {
                    list.scrollBy(0, top - host.scrollAnchorTop)
                    HLog.d("$TAG 几何: RV 滚动回锚 anchor=" + host.scrollAnchorTop + " top=" + top)
                    return false
                }
                host.scrollAnchorTop = top
            }
        }
        val suppressGeometry = System.currentTimeMillis() < suppressGeometryUntil
        // 记录原生列表自身的 topMargin 作为 base，每次只在其上叠加标签栏高度；
        // 不把上一次叠加后的值当 base，避免空分类/切换分类时把列表越推越下。
        // 原生主动改了 margin（current != applied）时，把这个新值当作新的 base。
        var base = host.baseTopMargin
        if (!suppressGeometry &&
            (base == null || (host.appliedTopMargin != null && current != host.appliedTopMargin))
        ) {
            base = current
            host.baseTopMargin = base
        }
        val desired = (base ?: current) + stripHeight
        if (desired != current && suppressGeometry) {
            HLog.d("$TAG 几何调整被抑制: current=" + current + " desired=" + desired)
        } else if (desired != current) {
            listParams.topMargin = desired
            host.appliedTopMargin = desired
            list.layoutParams = listParams
            host.strip.visibility = View.INVISIBLE
            // Let the native list lay out its header before displaying the added strip.
            return false
        }
        host.appliedTopMargin = current
        actionBar.getLocationInWindow(host.titleLocation)
        host.fixedParent.getLocationInWindow(host.parentLocation)
        val visibleTop = host.titleLocation[1] + actionBar.height - host.parentLocation[1]
        val top = visibleTop + host.fixedParent.scrollY
        // Property translation follows the native pull-down without requesting another layout.
        if (host.strip.y != top.toFloat()) host.strip.y = top.toFloat()
        host.strip.visibility = if (visibleTop >= 0 && visibleTop + stripHeight <= host.fixedParent.height)
            View.VISIBLE else View.INVISIBLE
        return true
    }

    private fun restoreListGeometry(host: Host) {
        val list = host.list ?: return
        val params = list.layoutParams as? RelativeLayout.LayoutParams ?: return
        val base = host.baseTopMargin ?: return
        // Do not overwrite a native margin update that has not yet reached our next layout.
        if (params.topMargin == host.appliedTopMargin && params.topMargin != base) {
            params.topMargin = base
            list.layoutParams = params
        }
        host.baseTopMargin = null
        host.appliedTopMargin = null
    }

    // 调用方持有 reloadLock；后台队列和主线程待交付结果都只保留最新一份。
    private fun invalidateLoads() {
        revision.incrementAndGet()
        worker.queue.clear()
        pendingDelivery?.let(main::removeCallbacks)
        pendingDelivery = null
    }

    private fun reload() = synchronized(reloadLock) {
        val owner = context ?: return@synchronized
        invalidateLoads()
        val ticket = revision.get()
        val generation = lifecycle.get()
        worker.execute {
            if (ticket != revision.get()) return@execute
            runCatching {
                val nextAccount = ConversationTabsStore.accountKey()
                val next = ConversationTabsStore.load(owner.hostContext())
                val configSignature = "enabled=${next.enabled} tabs=${next.tabs.size} " +
                    "account=${nextAccount.take(8)} ready=$ready"
                if (configSignature != lastConfigLogSignature) {
                    lastConfigLogSignature = configSignature
                    HLog.d("$TAG 配置加载: $configSignature")
                }
                if (ticket != revision.get()) return@runCatching
                val filters = if (next.enabled) next.tabs.associate { it.id to ConversationTabFilter(it) } else emptyMap()
                val images = if (!next.enabled) emptyMap() else buildMap {
                    for (tab in next.tabs) {
                        if (ticket != revision.get()) return@runCatching
                        if (tab.display == ConversationTabDisplay.NAME || tab.iconPath.isBlank()) continue
                        val bitmap = bitmaps.get(tab.iconPath) ?: ConversationTabsIconStore.loadBitmap(tab.iconPath)
                        if (bitmap != null) {
                            synchronized(reloadLock) {
                                if (ticket != revision.get()) return@runCatching
                                bitmaps.put(tab.iconPath, bitmap)
                            }
                            put(tab.iconPath, bitmap)
                        }
                    }
                }
                synchronized(reloadLock) {
                    if (ticket != revision.get() || context !== owner) return@synchronized
                    val delivery = Runnable {
                        synchronized(reloadLock) {
                            if (ticket != revision.get() || context !== owner) return@synchronized
                            pendingDelivery = null
                            if (account != nextAccount) { selectedId = "all"; account = nextAccount }
                            val changed = config != next
                            config = next
                            loadedIcons = images
                            compiledFilters = filters
                            if (config.tabs.none { it.id == selectedId }) selectedId = config.tabs.first { it.kind == ConversationTabKind.ALL }.id
                            if (config.enabled && !ready) {
                                HLog.d("$TAG 请求安装标签查询")
                                DexInstallScheduler.schedule(ConversationTabsFeature.ID, "标签分组", DexInstallScheduler.Stage.BRIDGE) {
                                    if (context !== owner || lifecycle.get() != generation) return@schedule false
                                    HLog.i("$TAG 安装标签查询开始")
                                    val success = runCatching {
                                        ConversationGroupHomeProjection.installTabs(owner)
                                    }.onFailure {
                                        HLog.e("$TAG 安装标签查询异常: ${it.message}", it)
                                    }.getOrDefault(false)
                                    HLog.i("$TAG 安装标签查询结果=$success")
                                    if (success) main.post {
                                        synchronized(reloadLock) {
                                            if (context === owner && lifecycle.get() == generation) {
                                                ready = true
                                                publish(); liveHosts().forEach(::render); requestRefresh()
                                                scheduleHostAdapterRefresh()
                                            }
                                        }
                                    }
                                    success
                                }
                            }
                            publish()
                            liveHosts().forEach(::render)
                            if (changed) requestRefresh()
                            if (!config.enabled) bitmaps.evictAll()
                        }
                    }
                    pendingDelivery?.let(main::removeCallbacks)
                    pendingDelivery = delivery
                    main.post(delivery)
                }
            }.onFailure { HLog.e("$TAG 读取标签配置失败", it) }
        }
    }

    private fun publish() {
        filter = if (!ready || !config.enabled || account.isBlank() || liveHosts().isEmpty()) null else
            compiledFilters[selectedId]
        val signature = "selected=$selectedId ready=$ready enabled=${config.enabled} " +
            "hosts=${liveHosts().size} filter=${filter != null}"
        if (signature != lastPublishLogSignature) {
            lastPublishLogSignature = signature
            HLog.d("$TAG publish: $signature")
        }
    }

    private fun clearChangedAccount() {
        if (account == ConversationTabsStore.accountKey()) return
        filter = null
        selectedId = "all"
        config = ConversationTabsConfig()
        compiledFilters = emptyMap()
        loadedIcons = emptyMap()
        liveHosts().forEach {
            setHostEnabled(it, false)
            it.content.removeAllViews()
            it.buttons.clear()
        }
    }

    @Volatile
    private var suppressGeometryUntil = 0L
    @Volatile
    private var tabSwitchFooterUntil = 0L

    private fun select(id: String) {
        if (id == selectedId || config.tabs.none { it.id == id }) return
        val listViewHost = hasListViewHost()
        // 切换标签后微信会重建/刷新会话列表，期间重复应用 topMargin 会让首页整体
        // 下移再回弹（表现为"下拉小程序只拉一半又松开"）。RV 宿主短暂抑制几何调整。
        if (listViewHost) {
            // 8.0.81 ListView 宿主：重载会把 topMargin 归 0；400ms suppression 期间不重套会
            // 被标签条裁掉 0.4s，所以 ListView 不设 suppression，由 preDraw 立即重套。
            suppressGeometryUntil = 0L
            HLog.d("$TAG 标签切换: ListView 宿主不抑制几何调整 id=" + id)
        } else {
            suppressGeometryUntil = System.currentTimeMillis() + GEOMETRY_SUPPRESS_MS
            HLog.d("$TAG 标签切换: 抑制几何调整 " + GEOMETRY_SUPPRESS_MS + "ms id=" + id)
        }
        tabSwitchFooterUntil = android.os.SystemClock.uptimeMillis() + TAB_SWITCH_FOOTER_WINDOW_MS
        if (selectedId == "unread" && id != "unread") {
            liveHosts().forEach { host ->
                beginTemporaryAnimatorDisable(host.list ?: findConversationList(host.root))
            }
        }
        selectedId = id
        publish()
        liveHosts().forEach(::highlight)
        if (listViewHost) reloadListViewConversationList()
        requestRefresh()
        scheduleHostAdapterRefresh()
    }

    private val originalItemAnimators = WeakHashMap<View, Any?>()
    private val itemAnimatorRestoreTasks = WeakHashMap<View, Runnable>()

    private fun setItemAnimator(list: View?, animator: Any?) {
        list ?: return
        runCatching {
            var setter: java.lang.reflect.Method? = null
            var current: Class<*>? = list.javaClass
            while (current != null && setter == null) {
                setter = KavaReflector.declaredMethods(current)
                    .firstOrNull { it.name == "setItemAnimator" && it.parameterCount == 1 }
                current = current.superclass
            }
            KavaReflector.invoke(setter, list, animator)
        }.onFailure { HLog.e("$TAG setItemAnimator 失败", it) }
    }

    private fun getItemAnimator(list: View?): Any? {
        list ?: return null
        var current: Class<*>? = list.javaClass
        while (current != null) {
            val getter = KavaReflector.declaredMethods(current)
                .firstOrNull { it.name == "getItemAnimator" && it.parameterCount == 0 }
            if (getter != null) return KavaReflector.invoke(getter, list)
            current = current.superclass
        }
        return null
    }

    private fun beginTemporaryAnimatorDisable(list: View?) {
        list ?: return
        if (!originalItemAnimators.containsKey(list)) {
            originalItemAnimators[list] = getItemAnimator(list)
        }
        setItemAnimator(list, null)
        itemAnimatorRestoreTasks.remove(list)?.let { main.removeCallbacks(it) }
        val restore = Runnable {
            itemAnimatorRestoreTasks.remove(list)
            val original = originalItemAnimators.remove(list)
            setItemAnimator(list, original)
            HLog.d("$TAG 恢复列表动画 tab=$selectedId original=${original?.javaClass?.name}")
        }
        itemAnimatorRestoreTasks[list] = restore
        main.postDelayed(restore, 600L)
        HLog.d("$TAG 临时禁用列表动画 tab=$selectedId")
    }

    private fun refreshHostAdapters() {
        liveHosts().forEach { host ->
            val list = host.list ?: findConversationList(host.root)
            val adapter = list?.let { KavaReflector.invokeMethod(it, "getAdapter") }
            ConversationGroupHomeProjection.refreshFromAdapter(adapter)
            // 微光 dbfcc6b/ebc83cb：notify 之后、布局之前预调 checkEmptyFooter，避免
            // 旧 footer 高度让 ListView correctTooHigh / RV 锚点重设把首页顶回一帧。
            precheckEmptyFooterAfterTabSwitch(list)
        }
    }

    /**
     * 标签切换窗口内预调微信自己的空 footer 高度重算。
     * ListView: ConversationListView.h()=checkEmptyFooter（零参数、void）。
     * RecyclerView 宿主：优先选择零参数、void 的 m1()；旧版本若仍使用 o1()，
     * 只有在返回类型也是 void 时才调用，避免把 Play 版 o1()Z 的状态查询误当刷新方法。
     */
    private fun precheckEmptyFooterAfterTabSwitch(list: View?) {
        if (list == null) return
        if (android.os.SystemClock.uptimeMillis() > tabSwitchFooterUntil) return
        val className = list.javaClass.name
        runCatching {
            when {
                list is android.widget.ListView -> {
                    val method = findZeroArgVoidMethod(list.javaClass, "h")
                        ?: error("未找到 ConversationListView.h()V")
                    KavaReflector.invoke(method, list)
                    HLog.d("$TAG 预调 checkEmptyFooter: host=$className method=h")
                }
                className.contains("ConversationRecyclerView") -> {
                    val method = findZeroArgVoidMethod(list.javaClass, "m1", "o1")
                        ?: error("未找到 ConversationRecyclerView footer 刷新方法（m1/o1）")
                    KavaReflector.invoke(method, list)
                    HLog.d("$TAG 预调 checkEmptyFooter: host=$className method=${method.name}")
                }
                else -> HLog.d("$TAG 预调 checkEmptyFooter skip: host=$className")
            }
        }.onFailure { HLog.e("$TAG 预调 checkEmptyFooter 失败 host=$className", it) }
    }

    private fun findZeroArgVoidMethod(clazz: Class<*>, vararg names: String): java.lang.reflect.Method? {
        for (name in names) {
            val method = KavaReflector.findMethodRecursive(clazz, name)
            if (method != null && method.parameterCount == 0 && method.returnType == Void.TYPE) {
                return method
            }
        }
        return null
    }

    // ---------------------------------------------------------------------------------------------
    // 8.0.81 ListView 宿主（未灰度 RecyclerView）标签分组：n4 storage 定位 + event=5 重载，
    // 重载后 Hchat 原有 modern page/visible 投影（refreshers）就会恢复并按当前标签过滤。
    // ---------------------------------------------------------------------------------------------

    private fun hasListViewHost(): Boolean = liveHosts().any { host ->
        val list = host.list ?: findConversationList(host.root)
        list is ListView
    }

    /** 8.0.81 ListView 的 ConversationStorage 是 com.tencent.mm.storage.n4（父类 el5.a1 声明 b(ILel5/a1;Object;) 通知方法）。 */
    private fun listViewStorage(): Any? {
        listViewConversationStorage?.let { return it }
        val ctx = context ?: return null
        val resolved = runCatching { ConversationGroupStorageLocator.resolve(ctx) }.getOrNull()
        if (resolved != null) {
            listViewConversationStorage = resolved
            HLog.d("$TAG ListView 标签 storage 已定位: " + resolved.javaClass.name)
        }
        return resolved
    }

    private fun reloadListViewConversationList(): Boolean {
        val storage = listViewStorage() ?: run {
            HLog.e("$TAG ListView 标签刷新跳过: 未定位到 ConversationStorage")
            return false
        }
        var c: Class<*>? = storage.javaClass
        while (c != null && c != Any::class.java) {
            val method = KavaReflector.declaredMethods(c).firstOrNull { candidate ->
                candidate.parameterCount == 3 &&
                    candidate.parameterTypes[0] == Int::class.javaPrimitiveType &&
                    candidate.parameterTypes[1].isInstance(storage) &&
                    candidate.returnType == Void.TYPE
            }
            if (method != null) {
                return runCatching {
                    KavaReflector.invoke(method, storage, 5, storage, "")
                    HLog.d("$TAG ListView 标签刷新已通知 event=5 via " + c!!.name + "#" + method.name)
                    true
                }.getOrElse {
                    HLog.e("$TAG ListView 标签刷新失败", it)
                    false
                }
            }
            c = c.superclass
        }
        HLog.e("$TAG ListView 标签刷新方法未找到: " + storage.javaClass.name)
        return false
    }
    /** 供 requestRefresh 重试链复用：窗口内对所有宿主的 list 预调一次。 */
    private fun precheckEmptyFooterAfterTabSwitchForHosts() {
        if (android.os.SystemClock.uptimeMillis() > tabSwitchFooterUntil) return
        liveHosts().forEach { host ->
            precheckEmptyFooterAfterTabSwitch(host.list ?: findConversationList(host.root))
        }
    }

    private fun requestRefresh() {
        refreshChainTask?.let(main::removeCallbacks)
        refreshChainTask = null
        val generation = ++refreshGeneration
        scheduleRefresh(generation, 0)
    }

    private fun scheduleRefresh(generation: Long, retries: Int) {
        if (generation != refreshGeneration) return
        val task = Runnable {
            refreshChainTask = null
            if (generation != refreshGeneration) return@Runnable
            refresh.run()
            // 重试链每次 refresh 后也兜一次（refresh.run 只 post 投影任务，post 排在其后执行）。
            main.post { precheckEmptyFooterAfterTabSwitchForHosts() }
            if (retries < 5) scheduleRefresh(generation, retries + 1)
        }
        refreshChainTask = task
        main.postDelayed(task, if (retries == 0) 80L else 350L)
    }

    private fun scheduleHostAdapterRefresh() {
        hostAdapterRefreshTask?.let(main::removeCallbacks)
        val task = Runnable {
            hostAdapterRefreshTask = null
            refreshHostAdapters()
        }
        hostAdapterRefreshTask = task
        main.postDelayed(task, 120L)
    }

    private fun render(host: Host) {
        setHostEnabled(host, config.enabled && account.isNotBlank())
        host.content.removeAllViews()
        host.buttons.clear()
        if (!host.enabled) return
        val ctx = host.root.context
        val density = ctx.resources.displayMetrics.density
        fun dp(value: Int) = (value * density + .5f).toInt()
        val dark = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        host.strip.setBackgroundColor(if (dark) Color.rgb(25, 25, 25) else Color.rgb(247, 247, 247))
        config.tabs.forEach { tab ->
            val button = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                minimumWidth = dp(48); minimumHeight = dp(48)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                contentDescription = tab.name
                isFocusable = true
                setOnClickListener { select(tab.id) }
            }
            if (tab.display != ConversationTabDisplay.NAME) {
                val bitmap = loadedIcons[tab.iconPath]
                if (bitmap != null) {
                    button.addView(ImageView(ctx).apply {
                        setImageBitmap(bitmap); scaleType = ImageView.ScaleType.FIT_CENTER
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }, LinearLayout.LayoutParams(dp(22), dp(22)))
                } else {
                    button.addView(TextView(ctx).apply { text = tab.icon; textSize = 18f
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
                }
            }
            if (tab.display != ConversationTabDisplay.ICON) {
                button.addView(TextView(ctx).apply {
                    text = tab.name; textSize = 14f; setSingleLine()
                    if (tab.display == ConversationTabDisplay.BOTH) setPadding(dp(6), 0, 0, 0)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
            }
            host.content.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            host.buttons.add(tab.id to button)
        }
        highlight(host)
    }

    private fun highlight(host: Host) {
        val dark = host.root.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val density = host.root.resources.displayMetrics.density
        host.buttons.forEach { (id, button) ->
            val selected = id == selectedId
            button.isSelected = selected
            button.background = if (selected) GradientDrawable().apply {
                cornerRadius = 8 * density; setColor(if (dark) 0x3325BA73 else 0x1825BA73)
            } else null
            for (i in 0 until button.childCount) (button.getChildAt(i) as? TextView)?.let {
                it.setTextColor(if (selected) 0xFF07A45E.toInt() else if (dark) Color.LTGRAY else Color.DKGRAY)
                it.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            }
        }
    }

    fun destroy(owner: FeatureContext) {
        val generation = synchronized(reloadLock) {
            if (context !== owner) return
            ConversationTabsIconPicker.cancelAll()
            invalidateLoads()
            listener?.let { HchatStorage.preferences(owner.hostContext(), ConversationTabsStore.PREFS_NAME)
                .unregisterOnSharedPreferenceChangeListener(it) }
            listener = null; context = null; filter = null; ready = false; account = ""
            loadedIcons = emptyMap(); compiledFilters = emptyMap(); bitmaps.evictAll()
            hookedMainUi = null
            lifecycle.incrementAndGet()
        }
        main.post {
            synchronized(reloadLock) {
                if (lifecycle.get() != generation || context != null) return@synchronized
                main.removeCallbacks(refresh)
                liveHosts().forEach(::removeHost)
                hosts.clear()
                ConversationGroupHomeProjection.refresh()
            }
        }
    }
}
