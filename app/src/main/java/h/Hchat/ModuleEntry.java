package h.Hchat;

import android.app.Application;
import android.content.Context;
import android.os.Process;

import h.Hchat.crash.CrashReportRuntime;
import h.Hchat.dexkit.DexFinder;
import h.Hchat.hooks.api.media.WeChatImageApi;
import h.Hchat.hooks.core.FeatureRegistry;
import h.Hchat.hooks.core.FeatureContext;
import h.Hchat.hooks.core.DexInstallScheduler;
import h.Hchat.hooks.core.FeatureManager;
import h.Hchat.hooks.core.HookRegistry;
import h.Hchat.hooks.items.fakelocation.FakeLocationFeature;
import h.Hchat.hooks.items.custombottombar.CustomBottomBarFeature;
import h.Hchat.hooks.items.conversationtabs.ConversationTabsFeature;
import h.Hchat.hooks.items.hotupdate.DisableHotUpdateFeature;
import h.Hchat.hooks.items.miniprogrambaselib.FakeMiniProgramBaseLibFeature;
import h.Hchat.hooks.items.miniprogramsplashad.SkipGlobalMiniProgramSplashAdsFeature;
import h.Hchat.hooks.items.miniprogramvideoad.SkipMiniProgramVideoAdsFeature;
import h.Hchat.hooks.items.floatingshortcut.FloatingShortcutRuntime;
import h.Hchat.hooks.items.script.ScriptPluginRuntime;
import h.Hchat.hooks.items.script.agent.CodexWebGuard;
import h.Hchat.hooks.items.script.agent.ModuleResourceMenuFallback;
import h.Hchat.hooks.items.script.agent.ScriptPluginAgentLocalReverseTools;
import h.Hchat.hooks.items.tablet.WeChatTabletFeature;
import h.Hchat.loader.utils.NativeLibraryLoader;
import h.Hchat.preferences.ConfigStore;
import h.Hchat.preferences.TermsGate;
import h.Hchat.dexkit.DexBridgeHolder;
import h.Hchat.event.EventBus;
import h.Hchat.ui.UIRegistry;
import h.Hchat.utils.HLog;

import org.luckypray.dexkit.DexKitBridge;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import h.Hchat.hooks.core.HookCallback;
import h.Hchat.hooks.core.HookParam;
import h.Hchat.hooks.core.SafeMode;
import h.Hchat.hooks.items.conversationgroup.ConversationGroupClickBridge;

/**
 * 模块入口。
 *
 * 启动流程：
 * 1. handleLoadPackage → 过滤目标包 + 目标进程
 * 2. 小程序子进程安装必要的缓存 Hook 和显式声明的小程序脚本插件
 * 3. 主进程在 Tinker attach 后优先安装自定义底栏 Hook
 * 4. Application.onCreate 后异步初始化完整模块
 *
 * 进程过滤：普通功能只在微信主进程加载；:appbrand* 使用独立的轻量运行时。
 */
public class ModuleEntry {
    private static final String TAG = "[Hchat:Entry]";
    private static final String WECHAT_PKG = "com.tencent.mm";
    private static final Object DEXKIT_CREATE_LOCK = new Object();
    private static final Map<String, DexKitBridge> DEXKIT_BRIDGES = new ConcurrentHashMap<>();

    // 全局基础设施实例（模块生命周期内单例）
    private final EventBus eventBus = EventBus.get();
    private final UIRegistry uiRegistry = UIRegistry.get();

    private FeatureManager featureManager;
    private FeatureContext featureContext;

    /** legacy 与 libxposed 102 共用的初始化入口。 */
    public void bootstrap(HostEnv lpparam) throws Throwable {
        // 1. 包名过滤
        if (!isWeChatPackage(lpparam.packageName)) return;
        if (!Process.is64Bit()) {
            HLog.e(TAG + " 当前版本仅支持 ARM64 微信进程，跳过32位进程: " + lpparam.processName);
            return;
        }

        // 入口诊断：能走到这里说明 onPackageReady 已经拿到 classLoader；
        // 此时 Application 通常仍为 null（API 102 规范），由下面的 onCreate Hook 再取。
        HLog.e(TAG + " bootstrap 开始: package=" + lpparam.packageName
                + " process=" + lpparam.processName
                + " app=" + lpparam.app);

        // 一次性安全模式：本次启动只跳过主进程全部 Hook，标记随即删除，
        // 下一次启动自动恢复模块。
        if (isMainProcess(lpparam) && SafeMode.INSTANCE.consumeForPackage(lpparam.packageName)) {
            HLog.e(TAG + " 安全模式：本次启动跳过 Hchat，下次启动自动恢复");
            return;
        }

        // 热更新加载发生在 Tinker attach 阶段，必须早于普通功能初始化安装。
        installHotUpdateEarlyHook(lpparam);

        // 平板模式需要在微信所有进程保持一致，避免升级/降级后登录态校验看到不同设备形态。
        installTabletEarlyHook(lpparam);

        // 2. 子进程只安装明确需要的最小 Hook。
        if (!isMainProcess(lpparam)) {
            if (isAppBrandProcess(lpparam)) {
                installAppBrandProcessHook(lpparam);
            }
            return;
        }

        // 3. Mars CDN 管理器可能早于模块 API 初始化创建，先按稳定类名捕获实例。
        try {
            WeChatImageApi.installMarsCdnManagerHook(
                    lpparam.classLoader,
                    message -> HLog.e("[Hchat:WechatApi] " + message));
        } catch (Throwable e) {
            HLog.e(TAG + " Mars CDN 早期捕获失败: " + e.getMessage(), e);
        }

        // 底栏在 LauncherUI 首帧前创建，必须早于完整 DexKit 初始化安装 Hook。
        installCustomBottomBarEarlyHook(lpparam);

        // 4. Hook Application.onCreate，等 Application 完全初始化后再启动模块
        HookRegistry.get().hookMethod(
                Application.class,
                "onCreate",
                new Class<?>[0],
                new HookCallback() {
                    @Override
                    public void before(HookParam param) {
                        Application app = (Application) param.getThisObject();
                        if (TermsGate.INSTANCE.isAccepted(app)) {
                            CrashReportRuntime.prepare(app);
                        }
                    }

                    @Override
                    public void after(HookParam param) {
                        Application app = (Application) param.getThisObject();
                        if (TermsGate.INSTANCE.isAccepted(app)) {
                            CrashReportRuntime.install(app, ModuleEntry.this.getClass().getClassLoader());
                            // 标签栏先捕获首页根视图，不能等待后台 DexKit 初始化后再挂载。
                            try {
                                ConversationTabsFeature.installEarly(resolveHostClassLoader(app, lpparam));
                            } catch (Throwable e) {
                                HLog.e(TAG + " 标签分组早期安装失败", e);
                            }
                            try {
                                ClassLoader groupLoader = resolveHostClassLoader(app, lpparam);
                                ConversationGroupClickBridge.INSTANCE.installEarly(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installIntentRedirect(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installStartChattingHook(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installChattingRedirect(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installChattingFragmentRedirect(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installFragmentWatcher(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installChattingProxyHook(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installLauncherResumeHook(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installDispatchBackHook(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installNativeGroupBackHook(groupLoader);
                                ConversationGroupClickBridge.INSTANCE.installMMActivityBackHook(groupLoader);
                            } catch (Throwable e) {
                                HLog.e(TAG + " 聊天分组点击桥早期安装失败", e);
                            }
                            // 悬浮入口不依赖 DexKit，先注册生命周期，避免错过首个 Activity。
                            try {
                                FloatingShortcutRuntime.INSTANCE.install(app);
                            } catch (Throwable e) {
                                HLog.e(TAG + " 悬浮快捷菜单早期安装失败", e);
                            }
                        }
                        installCustomBottomBarEarly(app, resolveHostClassLoader(app, lpparam));
                        new Thread(() -> initModule(app, lpparam), "Hchat-Init").start();
                    }
                }
        );
    }

    // ============ 包名与进程判断 ============

    /**
     * 判断是否为目标微信包。
     * 支持 com.tencent.mm 以及以 com.tencent.mm 开头的分身包名。
     */
    private boolean isWeChatPackage(String packageName) {
        return packageName != null && packageName.startsWith(WECHAT_PKG);
    }

    /**
     * 判断是否为主进程。
     * 微信主进程的 processName 等于 packageName。
     */
    private boolean isMainProcess(HostEnv lpparam) {
        String process = lpparam.processName;
        return process == null || process.equals(lpparam.packageName);
    }

    private boolean isAppBrandProcess(HostEnv lpparam) {
        String process = lpparam.processName;
        String packageName = lpparam.packageName;
        return process != null && packageName != null && process.startsWith(packageName + ":appbrand");
    }

    private void installAppBrandProcessHook(HostEnv lpparam) {
        try {
            HookRegistry.get().hookMethodByName(
                    "com.tencent.tinker.loader.app.TinkerApplication",
                    lpparam.classLoader,
                    "onBaseContextAttached",
                    new Class<?>[]{Context.class, long.class, long.class},
                    new HookCallback() {
                        @Override
                        public void after(HookParam param) {
                            Context context = (Context) param.getArgs()[0];
                            ClassLoader loader = resolveTinkerClassLoader(param.getThisObject());
                            if (loader == null) {
                                loader = resolveHostClassLoader(context, lpparam);
                            }
                            installAppBrandProcessHook(context, loader, lpparam, false);
                        }
                    }
            );
        } catch (Throwable e) {
            HLog.e(TAG + " 小程序进程早期入口安装失败: " + e.getMessage(), e);
        }
        try {
            HookRegistry.get().hookMethod(
                    Application.class,
                    "onCreate",
                    new Class<?>[0],
                    new HookCallback() {
                        @Override
                        public void after(HookParam param) {
                            Application app = (Application) param.getThisObject();
                            ClassLoader loader = resolveHostClassLoader(app, lpparam);
                            installAppBrandProcessHook(app, loader, lpparam, true);
                        }
                    }
            );
        } catch (Throwable e) {
            HLog.e(TAG + " 小程序进程兜底入口安装失败: " + e.getMessage(), e);
        }
    }

    private void installAppBrandProcessHook(Context context,
                                            ClassLoader classLoader,
                                            HostEnv lpparam,
                                            boolean applicationReady) {
        if (!TermsGate.INSTANCE.isAccepted(context)) return;
        boolean failed = false;
        if (FakeMiniProgramBaseLibFeature.isEnabled(context)
                && !FakeMiniProgramBaseLibFeature.installAppBrandProcessHook(context, classLoader)) {
            failed = true;
        }
        if (SkipMiniProgramVideoAdsFeature.isEnabled(context)
                && !SkipMiniProgramVideoAdsFeature.install(context, classLoader)) {
            failed = true;
        }
        if (SkipGlobalMiniProgramSplashAdsFeature.isEnabled(context)) {
            SkipGlobalMiniProgramSplashAdsFeature.scheduleAppBrandProcessHook(context, classLoader);
        }
        if (FakeLocationFeature.isEnabled(context)
                && !FakeLocationFeature.installAppBrandProcessHook(context, classLoader)) {
            failed = true;
        }
        if (applicationReady) {
            ScriptPluginRuntime.installAppBrandProcess(
                    context,
                    classLoader,
                    lpparam.processName
            );
        }
        if (failed && applicationReady) {
            HLog.e(TAG + " 小程序进程Hook安装失败: " + lpparam.processName);
        }
    }

    // ============ 模块初始化 ============

    private void installHotUpdateEarlyHook(HostEnv lpparam) {
        try {
            HookRegistry.get().hookMethodByName(
                    "com.tencent.tinker.loader.app.TinkerApplication",
                    lpparam.classLoader,
                    "onBaseContextAttached",
                    new Class<?>[]{Context.class, long.class, long.class},
                    new HookCallback() {
                        @Override
                        public void before(HookParam param) {
                            installHotUpdateForAttach(lpparam, param, "before");
                        }

                        @Override
                        public void after(HookParam param) {
                            installHotUpdateForAttach(lpparam, param, "after");
                        }
                    }
            );
        } catch (Throwable e) {
            HLog.e(TAG + " 热更新早期入口安装失败: " + e.getMessage(), e);
        }
    }

    private void installHotUpdateForAttach(HostEnv lpparam,
                                           HookParam param,
                                           String stage) {
        try {
            Context context = (Context) param.getArgs()[0];
            if (!TermsGate.INSTANCE.isAccepted(context)) return;
            if (!DisableHotUpdateFeature.isEnabled(context)) return;
            if ("before".equals(stage)) {
                DisableHotUpdateFeature.installEarly(context, lpparam.classLoader);
                return;
            }
            new Thread(() -> {
                DexInstallScheduler.runDexKitTask(() -> {
                    try {
                        ClassLoader hostClassLoader = resolveTinkerClassLoader(param.getThisObject());
                        if (hostClassLoader == null) {
                            hostClassLoader = resolveHostClassLoader(context, lpparam);
                        }
                        NativeLibraryLoader nativeLibraryLoader = new NativeLibraryLoader();
                        nativeLibraryLoader.loadDexKit(context, ModuleEntry.this.getClass().getClassLoader());
                        DexKitBridge dexKit = createDexKitBridge(context, hostClassLoader, lpparam.appInfo.sourceDir);
                        DisableHotUpdateFeature.install(context, hostClassLoader, dexKit);
                    } catch (Throwable e) {
                        HLog.e(TAG + " 热更新后置安装失败: " + e.getMessage(), e);
                    }
                });
            }, "Hchat-HotUpdateHook").start();
        } catch (SecurityException e) {
            throw e;
        } catch (Throwable e) {
            HLog.e(TAG + " 热更新早期Hook失败(" + stage + "): " + e.getMessage(), e);
        }
    }

    private void installTabletEarlyHook(HostEnv lpparam) {
        try {
            HookRegistry.get().hookMethodByName(
                    "com.tencent.tinker.loader.app.TinkerApplication",
                    lpparam.classLoader,
                    "onBaseContextAttached",
                    new Class<?>[]{Context.class, long.class, long.class},
                    new HookCallback() {
                        @Override
                        public void before(HookParam param) {
                            installTabletHookForAttach(lpparam, param, "before");
                        }

                        @Override
                        public void after(HookParam param) {
                            installTabletHookForAttach(lpparam, param, "after");
                        }
                    }
            );
        } catch (Throwable e) {
            HLog.e(TAG + " 平板模式早期入口安装失败: " + e.getMessage(), e);
        }
    }

    private void installCustomBottomBarEarlyHook(HostEnv lpparam) {
        try {
            HookRegistry.get().hookMethodByName(
                    "com.tencent.tinker.loader.app.TinkerApplication",
                    lpparam.classLoader,
                    "onBaseContextAttached",
                    new Class<?>[]{Context.class, long.class, long.class},
                    new HookCallback() {
                        @Override
                        public void after(HookParam param) {
                            Context context = (Context) param.getArgs()[0];
                            ClassLoader classLoader = resolveTinkerClassLoader(param.getThisObject());
                            if (classLoader == null) {
                                classLoader = resolveHostClassLoader(context, lpparam);
                            }
                            installCustomBottomBarEarly(context, classLoader);
                        }
                    }
            );
        } catch (Throwable e) {
            HLog.e(TAG + " 自定义底栏早期入口安装失败: " + e.getMessage(), e);
        }
    }

    private void installCustomBottomBarEarly(Context context, ClassLoader classLoader) {
        try {
            if (!TermsGate.INSTANCE.isAccepted(context)) return;
            CustomBottomBarFeature.installEarly(context, classLoader);
        } catch (Throwable e) {
            HLog.e(TAG + " 自定义底栏早期Hook失败: " + e.getMessage(), e);
        }
    }

    private void installTabletHookForAttach(HostEnv lpparam,
                                            HookParam param,
                                            String stage) {
        try {
            Context context = (Context) param.getArgs()[0];
            if (!TermsGate.INSTANCE.isAccepted(context)) return;
            if (!WeChatTabletFeature.isEnabled(context)) return;
            ClassLoader resolvedClassLoader = resolveTinkerClassLoader(param.getThisObject());
            if (resolvedClassLoader == null) {
                resolvedClassLoader = resolveHostClassLoader(context, lpparam);
            }
            final ClassLoader hostClassLoader = resolvedClassLoader;
            // 缓存安装不使用 DexKit，避免主线程等待后台预热持有的串行门。
            if (WeChatTabletFeature.installCached(context, hostClassLoader)) return;
            DexInstallScheduler.runDexKitTask(() -> {
                if (WeChatTabletFeature.installCached(context, hostClassLoader)) return;
                if (!"after".equals(stage)) {
                    if (!DisableHotUpdateFeature.isEnabled(context)) return;
                    NativeLibraryLoader nativeLibraryLoader = new NativeLibraryLoader();
                    nativeLibraryLoader.loadDexKit(context, ModuleEntry.this.getClass().getClassLoader());
                    DexKitBridge dexKit = createDexKitBridge(context, lpparam.classLoader, lpparam.appInfo.sourceDir);
                    WeChatTabletFeature.install(context, lpparam.classLoader, dexKit);
                    return;
                }
                NativeLibraryLoader nativeLibraryLoader = new NativeLibraryLoader();
                nativeLibraryLoader.loadDexKit(context, ModuleEntry.this.getClass().getClassLoader());
                DexKitBridge dexKit = createDexKitBridge(context, hostClassLoader, lpparam.appInfo.sourceDir);
                WeChatTabletFeature.install(context, hostClassLoader, dexKit);
            });
        } catch (SecurityException e) {
            throw e;
        } catch (Throwable e) {
            HLog.e(TAG + " 平板模式早期Hook失败(" + stage + "): " + e.getMessage(), e);
        }
    }

    private ClassLoader resolveTinkerClassLoader(Object tinkerApplication) {
        try {
            java.lang.reflect.Method getClassLoader = tinkerApplication.getClass().getMethod("getClassLoader");
            getClassLoader.setAccessible(true);
            Object value = getClassLoader.invoke(tinkerApplication);
            return value instanceof ClassLoader ? (ClassLoader) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void initModule(Context hostContext, HostEnv lpparam) {
        try {
            boolean logEnabled = h.Hchat.preferences.HchatStorage.preferences(
                    hostContext, HLog.PREFS_NAME)
                    .getBoolean(HLog.KEY_ENABLED, HLog.defaultEnabled());
            HLog.setEnabled(logEnabled);
            try {
                HLog.setLogDirectory(new java.io.File(
                        h.Hchat.preferences.HchatStorage.storageDir(hostContext), "hchat-logs"));
            } catch (Throwable ignored) {
            }
            // 构建标记：日志里用它区分实机现在跑的是哪一版（排查「装了没生效」）。
            HLog.e(TAG + " 构建标记 build=" + h.Hchat.BuildConfig.VERSION_NAME
                    + " code=" + h.Hchat.BuildConfig.VERSION_CODE
                    + " diag=DBWRAP-2");
            // 1. 加载 Native 库（DexKit）
            NativeLibraryLoader nativeLibraryLoader = new NativeLibraryLoader();
            nativeLibraryLoader.loadDexKit(hostContext, getClass().getClassLoader());
            nativeLibraryLoader.loadSilkCodec(hostContext, getClass().getClassLoader());

            // 2. 创建模块自身 Context
            Context moduleContext = createModuleContext(hostContext);
            ConfigStore configStore = new ConfigStore(hostContext);

            ModuleResourceMenuFallback.INSTANCE.install(resolveHostClassLoader(hostContext, lpparam));

            DexInstallScheduler.runDexKitTask(() -> {
                // 3. 初始化 DexKit。优先使用 Tinker 之后的运行时 ClassLoader。
                String apkPath = lpparam.appInfo.sourceDir;
                ClassLoader hostClassLoader = resolveHostClassLoader(hostContext, lpparam);
                DexKitBridge dexKit = createDexKitBridge(hostContext, hostClassLoader, apkPath);
                DexFinder finder = new DexFinder(dexKit, hostClassLoader, hostContext);
                WeChatImageApi.installMarsCdnManagerHook(
                        finder.marsCdnManagerClass,
                        message -> HLog.e("[Hchat:WechatApi] " + message));

                // 4. 创建共享 DexKit 服务
                DexBridgeHolder dexBridgeHolder = new DexBridgeHolder(
                        dexKit, finder, hostClassLoader, apkPath);
                ScriptPluginAgentLocalReverseTools.install(dexBridgeHolder, hostContext);

                // 5. 创建统一上下文
                featureContext = new FeatureContext(
                        hostContext,
                        moduleContext != null ? moduleContext : hostContext,
                        hostClassLoader,
                        lpparam,
                        dexKit,
                        finder,
                        eventBus,
                        configStore,
                        dexBridgeHolder,
                        uiRegistry
                );

                // 6. 注册并安装所有功能模块
                featureManager = FeatureRegistry.createDefaultManager();
                featureManager.installAll(featureContext);

                // codex 网页版保活：微信进程重启后把上次开着的服务自动拉回来
                CodexWebGuard.INSTANCE.restore(hostContext);

                // 7. 防崩兜底：微信 8.0.76 消息描述文本方法对 null 调 isEmpty() 崩溃（收到特殊小程序电商卡片消息触发）
                installMsgDescTextFallback(finder);
            });

        } catch (Throwable e) {
            HLog.e(TAG + " 初始化失败: " + e, e);
        }
    }

    /**
     * 防崩兜底：微信 8.0.76 的 pt0.r.l(Context, boolean) 存在未初始化局部变量，
     * 收到特殊小程序电商卡片消息（type 44 + ecsInfo）时 String.isEmpty() 对 null 调用导致崩溃。
     * 这里 hook 该方法，手动调用原方法并捕获异常，崩溃时兜底返回空串。
     */
    private void installMsgDescTextFallback(DexFinder finder) {
        try {
            finder.resolveMsgDescTextApi();
            if (finder.msgDescTextMethods.isEmpty()) {
                HLog.e("[Hchat:WechatApi] 消息描述防崩兜底未定位到方法");
                return;
            }
            for (Method m : finder.msgDescTextMethods) {
                if (m == null) continue;
                try {
                    HookRegistry.get().hookForMigration(m, new HookCallback() {
                        @Override
                        public void before(HookParam param) {
                            try {
                                Method original = (Method) param.getExecutable();
                                param.setResult(original.invoke(param.getThisObject(), param.getArgs()));
                            } catch (Throwable t) {
                                param.setResult("");
                            }
                        }
                    });
                } catch (Throwable e) {
                    HLog.e("[Hchat:WechatApi] 消息描述防崩兜底安装失败: " + m, e);
                }
            }
        } catch (Throwable e) {
            HLog.e(TAG + " 消息描述防崩兜底安装失败: " + e.getMessage(), e);
        }
    }

    /**
     * 创建模块自身的 Context。
     * 通过 createPackageContext 获取模块自身的 Context，
     * 以便访问模块资源。
     */
    private Context createModuleContext(Context hostContext) {
        try {
            return hostContext.createPackageContext(
                    "h.Hchat",
                    Context.CONTEXT_IGNORE_SECURITY | Context.CONTEXT_INCLUDE_CODE
            );
        } catch (Throwable e) {
            return null;
        }
    }

    private ClassLoader resolveHostClassLoader(Context hostContext,
                                               HostEnv lpparam) {
        ClassLoader lpClassLoader = lpparam.classLoader;
        ClassLoader contextClassLoader = null;
        ClassLoader threadClassLoader = null;
        try {
            contextClassLoader = hostContext.getClassLoader();
        } catch (Throwable ignored) {}
        try {
            threadClassLoader = Thread.currentThread().getContextClassLoader();
        } catch (Throwable ignored) {}

        if (isTinkerClassLoader(contextClassLoader)) return contextClassLoader;
        if (isTinkerClassLoader(threadClassLoader)) return threadClassLoader;
        if (contextClassLoader != null) return contextClassLoader;
        if (threadClassLoader != null) return threadClassLoader;
        return lpClassLoader;
    }

    private DexKitBridge createDexKitBridge(Context context, ClassLoader classLoader, String apkPath) {
        synchronized (DEXKIT_CREATE_LOCK) {
            boolean tinker = isTinkerClassLoader(classLoader);
            String key = (apkPath != null ? apkPath : "") + (tinker ? "#runtime" : "");
            DexKitBridge cached = DEXKIT_BRIDGES.get(key);
            if (cached != null) return cached;
            DexKitBridge bridge = null;
            if (tinker) {
                // Tinker 热更新后运行时执行补丁 dex；必须把 base.apk 与补丁 dex 一起扫描，
                // 否则定位到的成员与运行时反射结果不一致。
                String runtimeArchive = buildRuntimeDexArchive(context, classLoader, apkPath);
                if (runtimeArchive != null) {
                    try {
                        bridge = DexKitBridge.createManaged(runtimeArchive, 30_000L);
                        HLog.d(TAG + " [DexKit] runtime bridge dexNum=" + bridge.getDexNum()
                                + " archive=" + runtimeArchive);
                    } catch (Throwable e) {
                        HLog.e(TAG + " [DexKit] runtime archive bridge 创建失败: " + e.getMessage(), e);
                        bridge = null;
                    }
                }
                if (bridge == null) {
                    try {
                        bridge = DexKitBridge.create(classLoader, false);
                        int dexNum = bridge != null ? bridge.getDexNum() : 0;
                        HLog.d(TAG + " [DexKit] fallback loader bridge dexNum=" + dexNum
                                + " loader=" + classLoader);
                        if (dexNum <= 0) {
                            try {
                                bridge.close();
                            } catch (Throwable ignored) {
                            }
                            bridge = null;
                        }
                    } catch (Throwable e) {
                        HLog.e(TAG + " [DexKit] runtime bridge 创建失败: " + e.getMessage(), e);
                        bridge = null;
                    }
                }
            }
            if (bridge == null) {
                // 仅缓存轻量入口；实际查询才加载，连续空闲 30 秒后释放 native 分析资源。
                bridge = DexKitBridge.createManaged(apkPath, 30_000L);
            }
            DEXKIT_BRIDGES.put(key, bridge);
            return bridge;
        }
    }

    /** 把 base.apk 与运行时补丁 dex 合并成临时 zip，供 DexKit 一次扫描。 */
    private String buildRuntimeDexArchive(Context context, ClassLoader classLoader, String apkPath) {
        try {
            java.util.List<File> dexFiles = collectRuntimeDexFiles(classLoader);
            if (dexFiles.isEmpty()) return null;
            String tag = runtimePatchTag(dexFiles) + "-" + runtimeContentStamp(dexFiles);
            File dir = new File(context.getCacheDir(), "hchat_dexkit_runtime");
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            File archive = new File(dir, "runtime-" + tag + ".zip");
            if (archive.isFile() && archive.length() > 0) return archive.getAbsolutePath();
            File temp = new File(dir, archive.getName() + ".tmp");
            if (temp.exists()) temp.delete();
            int count = 0;
            try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(
                    new java.io.BufferedOutputStream(new java.io.FileOutputStream(temp)))) {
                // 运行时补丁 dex 优先于 base：同名类被补丁替换，DexKit 需要看到补丁后的方法名。
                for (File dexFile : dexFiles) {
                    if (dexFile.getName().endsWith(".dex")) {
                        count += appendRawDex(dexFile, out, count);
                    } else {
                        count += appendDexFromZip(dexFile, out, count);
                    }
                }
                if (apkPath != null) count += appendDexFromZip(new File(apkPath), out, count);
            }
            if (count <= 0) {
                temp.delete();
                return null;
            }
            if (!temp.renameTo(archive)) {
                temp.delete();
                return null;
            }
            pruneRuntimeDexArchives(dir, archive);
            HLog.d(TAG + " [DexKit] merged runtime archive=" + archive.getName() + " dex=" + count);
            return archive.getAbsolutePath();
        } catch (Throwable e) {
            HLog.e(TAG + " [DexKit] 合并运行时 dex 失败: " + e.getMessage(), e);
            return null;
        }
    }

    /** 只保留当前补丁的合并包，避免热更新后旧缓存堆积。 */
    private void pruneRuntimeDexArchives(File dir, File keep) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.equals(keep)) continue;
            String name = file.getName();
            if (name.startsWith("runtime-") && (name.endsWith(".zip") || name.endsWith(".tmp"))) {
                try {
                    file.delete();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private java.util.List<File> collectRuntimeDexFiles(ClassLoader classLoader) {
        java.util.List<File> result = new java.util.ArrayList<>();
        if (classLoader == null) return result;
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"([^\"]+\\.(?:apk|dex))\"")
                .matcher(String.valueOf(classLoader));
        while (matcher.find()) {
            File file = new File(matcher.group(1));
            String dirPath = file.getParent();
            if (dirPath == null) continue;
            File dir = new File(dirPath);
            if (!dir.isDirectory()) continue;
            File[] children = dir.listFiles();
            if (children == null) continue;
            for (File child : children) {
                String name = child.getName();
                if (!child.isFile()) continue;
                if (!(name.endsWith(".apk") || name.endsWith(".dex"))) continue;
                if (!name.startsWith("tinker_class") && !name.startsWith("classes")) continue;
                if (seen.add(child.getAbsolutePath())) result.add(child);
            }
        }
        return result;
    }

    private String runtimeContentStamp(java.util.List<File> dexFiles) {
        try {
            long h = 17L;
            for (File f : dexFiles) {
                h = h * 31L + f.length();
                h = h * 31L + f.lastModified();
            }
            return Long.toHexString(h);
        } catch (Throwable t) {
            return "0";
        }
    }

    private String runtimePatchTag(java.util.List<File> dexFiles) {
        String raw = dexFiles.get(0).getParentFile() != null
                ? dexFiles.get(0).getParentFile().getAbsolutePath()
                : dexFiles.get(0).getAbsolutePath();
        return raw.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private int appendDexFromZip(File zipFile, java.util.zip.ZipOutputStream out, int startIndex)
            throws java.io.IOException {
        if (!zipFile.isFile()) return 0;
        int added = 0;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(zipFile)) {
            java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                java.util.zip.ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".dex") || entry.isDirectory()) continue;
                if (!name.startsWith("classes") && !name.matches(".*/classes[0-9]*\\.dex")) continue;
                try (java.io.InputStream input = zip.getInputStream(entry)) {
                    writeDexEntry(out, startIndex + added, input);
                    added++;
                }
            }
        }
        return added;
    }

    private int appendRawDex(File dexFile, java.util.zip.ZipOutputStream out, int startIndex)
            throws java.io.IOException {
        try (java.io.InputStream input = new java.io.FileInputStream(dexFile)) {
            writeDexEntry(out, startIndex, input);
            return 1;
        }
    }

    private void writeDexEntry(java.util.zip.ZipOutputStream out, int index, java.io.InputStream input)
            throws java.io.IOException {
        String name = index == 0 ? "classes.dex" : "classes" + (index + 1) + ".dex";
        out.putNextEntry(new java.util.zip.ZipEntry(name));
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = input.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        out.closeEntry();
    }

    private boolean isTinkerClassLoader(ClassLoader classLoader) {
        if (classLoader == null) return false;
        String text = String.valueOf(classLoader);
        return text.contains("/tinker/") || text.contains("DelegateLastClassLoader");
    }
}
