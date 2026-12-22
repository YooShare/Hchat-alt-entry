package h.Hchat.dexkit;

import android.os.Bundle;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.util.Pair;
import h.Hchat.utils.KavaReflector;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.matchers.MethodsMatcher;
import org.luckypray.dexkit.result.ClassData;
import org.luckypray.dexkit.result.FieldData;
import org.luckypray.dexkit.result.MethodData;
import org.luckypray.dexkit.result.UsingFieldData;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;


/**
 * DexFinder - 使用 DexKit 定位微信混淆后的类和方法
 * 适配微信 8.0.49 ~ 8.0.72+
 */
public class DexFinder {

    private static final String TAG = "[Hchat:DexFinder]";
    private static final String CACHE_COMPLETE = DexCacheSchema.COMPLETE;
    private static final String CACHE_KEY = DexCacheSchema.KEY;
    private static final String CACHE_SNAPSHOT_VERSION_KEY = DexCacheSchema.SNAPSHOT_VERSION_KEY;
    private static final String CACHE_SNAPSHOT_VERSION = DexCacheSchema.SNAPSHOT_VERSION;
    private static final String CACHE_MANIFEST = DexCacheSchema.MANIFEST;
    private static final String CACHE_CRITICAL_SCHEMA = DexCacheSchema.CRITICAL_SCHEMA;
    private static final String SNS_VIDEO_LOCATOR_VERSION_KEY = "sns.video.locator.version";
    private static final String SNS_VIDEO_LOCATOR_VERSION = "1";
    private static final String LOCATOR_WISH_COMPLETE = "locator.wish.complete";
    private static final String LOCATOR_PACKET_COMPLETE = "locator.packet.complete";
    private static final String LOCATOR_ECS_COMPLETE = "locator.ecs.complete";
    private static final String LOCATOR_MSG_DESC_COMPLETE = "locator.msg.desc.complete";
    private static final String LOCATOR_PROTOBUF_COMPLETE = "locator.protobuf.complete";
    private static final String RED_PACKET_UNION_LOCATOR_VERSION_KEY = "redpacket.union.locator.version";
    private static final String RED_PACKET_UNION_LOCATOR_VERSION = "1";
    private static final String NETWORK_QUEUE_LOCATOR_VERSION_KEY = "network.queue.locator.version";
    private static final String NETWORK_QUEUE_LOCATOR_VERSION = "4";
    private static final boolean VERBOSE = false;
    private final DexKitBridge dexKit;
    private final ClassLoader classLoader;

    public ClassLoader getClassLoader() { return classLoader; }
    private final SharedPreferences cachePrefs;
    private final DexCacheSerializer cacheSerializer;
    private final String runtimeCacheKey;
    private boolean resolvedAll;
    private boolean cacheLoadAttempted;
    private boolean cacheDescriptorInvalid;

    // AddMsg 处理类
    public List<Class<?>> addMsgClasses = new ArrayList<>();
    // 静默收红包
    public Class<?> receiveLuckyMoneyClass;
    public Class<?> receiveLuckyMoneyUnionClass;
    public Constructor<?> receiveCtor;
    public Constructor<?> unionReceiveCtor;
    // 静默拆红包
    public Class<?> openLuckyMoneyClass;
    public Class<?> openLuckyMoneyUnionClass;
    public Constructor<?> openCtor10;
    public Constructor<?> openCtor9;
    public Constructor<?> openCtor8;
    public Constructor<?> unionOpenCtor10;
    public Constructor<?> unionOpenCtor9;
    // 网络请求队列
    public Class<?> netQueueClass;
    public List<Class<?>> netQueueCandidateClasses = new ArrayList<>();
    public List<Class<?>> packetBaseClasses = new ArrayList<>();
    public List<Class<?>> packetQueueClasses = new ArrayList<>();
    public List<Class<?>> fakePacketClasses = new ArrayList<>();
    private Class<?> protobufBaseClass;
    public Class<?> protobufRawReqClass;
    public Class<?> protobufGenericRespClass;
    public Class<?> protobufConfigBuilderClass;
    public Class<?> protobufReqRespClass;
    public Class<?> protobufCallbackClass;
    public Class<?> protobufNewSendMsgReqClass;
    public Class<?> protobufOplogReqClass;
    public Class<?> protobufOnGYNetEndClass;
    public Class<?> protobufNetSceneBaseClass;
    public Method protobufStaticDispatchMethod;
    public List<Method> protobufSceneEndMethods = new ArrayList<>();
    // 祝福语
    public Class<?> wishWxHbClass;
    public Constructor<?> wishWxHbCtor;
    // 文本消息发送
    public Class<?> sendTextMsgClass;
    public Constructor<?> sendTextMsgCtorLong;
    public Constructor<?> sendTextMsgCtorObject;
    // 微信服务容器
    public Method serviceGetterMethod;
    // ECS 礼物静默处理
    public Class<?> ecsGiftTaskClass;
    public Class<?> ecsGiftServiceClass;
    public Class<?> ecsGiftMsgClass;
    public List<Method> getContactAddMethods = new ArrayList<>();
    public List<Method> getContactServiceGetters = new ArrayList<>();
    // 图片发送高层入口
    public Method sendImageMethod;
    public Class<?> sendImageAsyncParamsClass;
    public Class<?> sendImageCrossParamsClass;
    public Class<?> sendImageAppInfoClass;
    public Method sendImageAsyncSubmitMethod;
    public Class<?> imageCdnTaskClass;
    public Method imageCdnSubmitMethod;
    public Method imageCdnServiceGetterMethod;
    public Class<?> marsCdnManagerClass;
    public Class<?> marsCdnDownloadRequestClass;
    public Class<?> marsCdnDownloadCallbackClass;
    public Method marsCdnStartDownloadMethod;
    public Method imageBestPathMethod;
    public Method imageStorageGetterMethod;
    public Method imageTokenPathMethod;
    // 文件发送高层入口
    public Method sendFileMethod;
    public Method sendFileAttachDirMethod;
    public Method sendFileAttachPathMethod;
    // 微信消息描述文本方法（签名 (Context, boolean)→String；微信对该类方法内部对 null 调 isEmpty() 会崩，用于防崩兜底）
    // 跨版本通用：不依赖混淆类名/方法名，按签名定位（各版本这类方法极少，8.0.76 实测仅 3 个）
    public List<Method> msgDescTextMethods = new java.util.ArrayList<>();
    // XML/AppMsg 原始发送入口
    public Method sendXmlAppMsgMethod;
    public Method appMsgParseMethod;
    public Class<?> groupSolitairePluginClass;
    public Method groupSolitaireSendMethod;
    // 本地消息插入
    public Class<?> localMessageClass;
    public Constructor<?> localMessageCtor;
    public Method localSystemMessageMethod;
    public Method localMessageInsertMethod;
    public Method localMessageCreateTimeMethod;
    // 视频发送高层入口
    public Method sendVideoMethod;
    public Class<?> sendVideoTaskClass;
    public Method videoPathMethod;
    public Method videoPathOwnerGetterMethod;
    private Class<?> videoInfoClass;
    public Method videoInfoByFileNameMethod;
    // 转账领取/退回
    public Class<?> transferOperationClass;
    // 转账详情查询
    public Class<?> transferQueryClass;
    public Method transferQueryResponseMethod;
    // 通过好友申请
    public Class<?> verifyUserClass;
    // 发送联系人名片
    public Method contactCardXmlMethod;
    // 拍一拍系统消息模板解析
    public Method patDisplayTemplateMethod;
    public Class<?> patExtensionClass;
    public Method patCreatePairMethod;
    public Method patSuffixMethod;
    public Method patCanSendMethod;
    public Class<?> sendPatSceneClass;
    public Constructor<?> sendPatSceneCtor;
    // 语音消息发送
    public Method voiceStartRecordMethod;
    public Method voiceFullPathMethod;
    public Method voiceMessagePathMethod;
    private boolean voiceMessagePathLookupComplete;
    public Method voiceFinishRecordMethod;
    public Method voiceInfoQueryMethod;
    public Class<?> voiceUploadClass;
    public Constructor<?> voiceUploadCtor;
    public Constructor<?> voiceUploadCdnCtor;
    // 微信原生语音播放
    public Method voicePlaybackStartMethod;
    public Method voicePlaybackPauseMethod;
    public Method voicePlaybackResumeMethod;
    public Method voicePlaybackStopMethod;
    // 表情消息发送
    public Method emojiSendMethod;
    public Method emojiManagerSendMethod;
    public Method emojiGetByMd5Method;
    public Method emojiCreateInfoMethod;
    public Method emojiUpdateInfoMethod;
    public Method emojiAccPathMethod;
    public Method emojiCheckGifMethod;
    public Method emojiFilePathMethod;
    public Method emojiDecodeDataMethod;
    public Method emojiDecodeManagerGetterMethod;
    // 收藏消息
    public Class<?> favoriteItemClass;
    public Method favoriteItemConvertFromCursorMethod;
    public Class<?> favoriteServiceClass;
    public Method favoriteServiceResolverMethod;
    public Method favoriteStorageGetterMethod;
    public Method favoriteListMethod;
    public Method favoriteListNextMethod;
    public Method favoriteListCursorMethod;
    public Method favoriteGetMethod;
    public Method favoriteSendMethod;
    // 微信数据库/联系人 API
    public Class<?> mmKernelClass;
    public Class<?> coreStorageClass;
    public Method coreStorageGetter;
    public Class<?> configStorageClass;
    public Class<?> sqliteDbWrapperClass;
    public Method conversationDeleteMethod;
    public Method messageClearByTalkerMethod;
    public Method messageClearBatchMethod;
    // 微信原生消息免打扰
    public Method contactMuteStateMethod;
    public Method contactMuteEnableMethod;
    public Method contactMuteDisableMethod;
    public Method contactStorageGetterMethod;
    public Method contactStorageQueryMethod;
    public Method chatroomMuteServiceGetterMethod;
    public Method chatroomMuteBuildMethod;
    public Method chatroomMuteSubmitMethod;
    public Method groupMemberDisplayNameMethod;
    public Class<?> addChatroomMemberClass;
    public Constructor<?> addChatroomMemberCtor;
    public Class<?> inviteChatroomMemberClass;
    public Constructor<?> inviteChatroomMemberCtor;
    public Class<?> delChatroomMemberClass;
    public Constructor<?> delChatroomMemberCtor;
    public Class<?> revokeMsgClass;
    public Constructor<?> revokeMsgCtor;
    public Class<?> uploadDeviceStepClass;
    public Constructor<?> uploadDeviceStepCtor;
    public Class<?> addContactLabelClass;
    public Constructor<?> addContactLabelCtorString;
    public Constructor<?> addContactLabelCtorList;
    public Class<?> modifyContactLabelListClass;
    public Constructor<?> modifyContactLabelListCtor;
    public Class<?> snsUploadPackHelperClass;
    public Class<?> snsUploadManagerClass;
    public Method snsUploadManagerGetterMethod;
    public Method snsSetContentMethod;
    public Method snsSetSdkIdMethod;
    public Method snsSetSdkAppNameMethod;
    public Method snsAddImageMethod;
    public Method snsAddVideoMethod;
    public Method snsCommitMethod;
    public Method snsUploadCheckMethod;
    public Method snsShareAppMsgMethod;
    // 聊天页 API
    public Method chatPageStartMethod;
    public Method chatPageFragmentEnterMethod;
    public Method chatPageFragmentExitMethod;
    // 脚本发送按钮 hook
    public Method chatFooterSendClickMethod;

    private boolean receiveUnionLocatorResolved;
    private boolean openUnionLocatorResolved;
    private boolean networkQueueLocatorResolved;
    private boolean snsVideoLocatorResolved;
    private boolean wishLocatorResolved;
    private boolean packetCompatLocatorResolved;
    private boolean ecsGiftLocatorResolved;
    private boolean msgDescLocatorResolved;
    private boolean protobufLocatorResolved;
    private boolean sendTextMsgLocatorResolved;
    private final java.util.Set<String> staleCacheGroups = new java.util.HashSet<>();
    private final android.content.Context hostContext;

    public DexFinder(DexKitBridge dexKit, ClassLoader classLoader) {
        this(dexKit, classLoader, null);
    }

    public DexFinder(DexKitBridge dexKit, ClassLoader classLoader, Context hostContext) {
        this.dexKit = dexKit;
        this.classLoader = classLoader;
        this.hostContext = hostContext;
        this.cachePrefs = hostContext != null
                ? DexCachePreferences.open(hostContext)
                : null;
        this.runtimeCacheKey = DexRuntimeKey.build(hostContext, classLoader);
        this.cacheSerializer = new DexCacheSerializer(
                cachePrefs, classLoader, () -> cacheDescriptorInvalid = true);
    }

    public synchronized void resolveAll() {
        if (resolvedAll) {
            DexFinderLog.detail(VERBOSE, "resolveAll 已完成，跳过重复解析");
            return;
        }
        receiveUnionLocatorResolved = false;
        openUnionLocatorResolved = false;
        networkQueueLocatorResolved = false;
        if (loadCacheAtomically()) {
            boolean repaired = false;
            if (staleCacheGroups.remove("favorite")) {
                h.Hchat.utils.HLog.i(TAG + " 收藏缓存版本变化，仅补解析收藏 API");
                resolveFavoriteItemApi();
                resolveFavoriteListApi();
                resolveFavoriteSendApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("msgDesc")) {
                h.Hchat.utils.HLog.i(TAG + " 消息描述缓存版本变化，仅补解析消息描述 API");
                resolveMsgDescTextApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("wish")) {
                h.Hchat.utils.HLog.i(TAG + " 祝福语缓存版本变化，仅补解析祝福语 API");
                resolveWishWxHb();
                repaired = true;
            }
            if (staleCacheGroups.remove("protobuf")) {
                h.Hchat.utils.HLog.i(TAG + " Protobuf 缓存版本变化，仅补解析 Protobuf API");
                resolveProtobufPacketApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("sendText")) {
                h.Hchat.utils.HLog.i(TAG + " 文本发送缓存版本变化，仅补解析文本发送 API");
                resolveSendTextMsg();
                repaired = true;
            }
            if (staleCacheGroups.remove("voice")) {
                h.Hchat.utils.HLog.i(TAG + " 语音缓存版本变化，仅补解析语音 API");
                resolveSendVoiceApi();
                resolveVoicePlaybackApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("image")) {
                h.Hchat.utils.HLog.i(TAG + " 图片缓存版本变化，仅补解析图片 CDN/最佳路径 API");
                resolveImageCdnDownloadApi();
                resolveImageBestPathApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("sns")) {
                h.Hchat.utils.HLog.i(TAG + " SNS 缓存版本变化，仅补解析 SNS 上传 API");
                resolveSnsUploadApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("getContact")) {
                h.Hchat.utils.HLog.i(TAG + " 通讯录缓存版本变化，仅补解析通讯录服务 API");
                resolveGetContactServiceApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("chatPage")) {
                h.Hchat.utils.HLog.i(TAG + " 聊天页缓存版本变化，仅补解析聊天页 API");
                resolveChatPageApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("revoke")) {
                h.Hchat.utils.HLog.i(TAG + " 撤回缓存版本变化，仅补解析撤回消息 API");
                resolveRevokeMsgApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("video")) {
                h.Hchat.utils.HLog.i(TAG + " 视频缓存版本变化，仅补解析视频路径/信息 API");
                resolveVideoPathApi();
                resolveVideoInfoApi();
                repaired = true;
            }
            if (staleCacheGroups.remove("sendVideo")) {
                h.Hchat.utils.HLog.i(TAG + " 视频发送缓存版本变化，仅补解析视频发送 API");
                resolveSendVideoTaskApi();
                repaired = true;
            }
            if (sqliteDbWrapperClass == null) {
                // 旧快照可能把「解析失败」也缓存了，这里补一次，避免消息变更监听永久失效。
                h.Hchat.utils.HLog.e(TAG + " 缓存缺少 sqliteWrapper，补解析一次");
                resolveDatabaseApiInternal();
                repaired = true;
            }
            if (addMsgClasses == null || addMsgClasses.isEmpty()) {
                // 旧快照可能把空 AddMsg 列表缓存下来；补一次，避免礼物/屏蔽消息永久失效。
                h.Hchat.utils.HLog.e(TAG + " 缓存缺少 AddMsg 类，补解析一次");
                resolveAddMsgClasses();
                repaired = true;
            } else if (!DexFinderCacheValidator.addMsgClassesValid(this)) {
                // 旧快照可能只保留了同名碰撞类；按 AddMsg 字段形状补解析，
                // 不再把渠道特有的 storage.x7 当作成功判据。
                h.Hchat.utils.HLog.e(TAG + " 缓存 AddMsg 类字段形状失配，补解析一次");
                addMsgClasses.clear();
                resolveAddMsgClasses();
                repaired = true;
            }
            if (emojiSendMethod == null || !DexFinderPredicates.isEmojiSendMethod(emojiSendMethod)) {
                // 8.0.80 的 emoji 锚点曾经变化，旧快照可能缓存了 null 或错误方法。
                h.Hchat.utils.HLog.e(TAG + " 缓存 emojiSendMethod 缺失或形状不匹配，补解析一次");
                resolveSendEmojiApi(true);
                repaired = true;
            }
            if (!DexFinderPredicates.isSendFileAppMsgMethod(sendFileMethod) ||
                    sendFileAttachDirMethod == null || sendFileAttachPathMethod == null) {
                // 旧快照可能缓存了 null/错误文件发送入口，导致点歌/语音/文件发送失败。
                h.Hchat.utils.HLog.e(TAG + " 缓存文件发送 API 缺失或形状不匹配，补解析一次");
                resolveSendFileApi(true);
                repaired = true;
            }
            if (!DexFinderPredicates.isSendXmlAppMsgMethod(sendXmlAppMsgMethod) || appMsgParseMethod == null ||
                    !DexFinderPredicates.isAppMsgParseMethod(appMsgParseMethod, sendXmlAppMsgMethod.getParameterTypes()[0])) {
                // AppMsgLogic XML 发送入口缓存过期会导致点歌卡片/名片/XML 消息失败。
                h.Hchat.utils.HLog.e(TAG + " 缓存 XML/AppMsg 发送 API 缺失或形状不匹配，补解析一次");
                resolveSendXmlApi(true);
                repaired = true;
            }
            if (!isPrivateConversationMuteApiReady()) {
                h.Hchat.utils.HLog.e(TAG + " 原生免打扰 API 未就绪，补解析一次");
                resolveConversationMuteApi(true);
                repaired = true;
            }
            if (!receiveUnionLocatorResolved || !openUnionLocatorResolved) {
                // 旧快照可能把 Union 红包请求类也缓存成 null；而 8.0.80 的普通
                // receivewxhb/openwxhb 字符串已没有代码引用，只能走 Union 请求类。
                h.Hchat.utils.HLog.e(TAG + " 缓存缺少红包Union类，补解析一次");
                if (!receiveUnionLocatorResolved) resolveReceiveLuckyMoneyUnion();
                if (!openUnionLocatorResolved) resolveOpenLuckyMoneyUnion();
                h.Hchat.utils.HLog.e(TAG + " 红包Union补解析结果: receive="
                        + (receiveLuckyMoneyUnionClass != null)
                        + " open=" + (openLuckyMoneyUnionClass != null));
                repaired = true;
            }
            if (netQueueClass == null || !networkQueueLocatorResolved) {
                // 同理：网络队列缓存为空会导致主动发包（红包/转账/脚本）永久失效。
                h.Hchat.utils.HLog.e(TAG + " 缓存缺少网络队列，补解析一次");
                resolveNetworkQueue();
                repaired = true;
            }
            if (ecsGiftTaskClass == null || ecsGiftServiceClass == null || ecsGiftMsgClass == null) {
                // 旧快照可能把 ecsGiftLocatorResolved=true 和三个 null 一起缓存，
                // 导致自动抢礼物永久跳过。
                h.Hchat.utils.HLog.e(TAG + " 缓存缺少 ECS 礼物类，补解析一次");
                ecsGiftLocatorResolved = false;
                resolveEcsGiftApi();
                repaired = true;
            }
            if (!isSendTextLocatorCacheCurrent()) {
                resolveSendTextMsg();
                repaired = true;
            }
            if (groupMemberDisplayNameMethod == null) {
                // 6.6.69 之前的快照可能缓存了 null；补一次已知兜底，避免成员昵称反复刷未解析日志。
                h.Hchat.utils.HLog.e(TAG + " 缓存缺少群成员昵称方法，补解析一次");
                resolveGroupMemberDisplayName();
                repaired = true;
            }
            if (repaired) {
                // 修复后仍不完整时禁止写回；下一次启动会整份重新解析。
                if (DexFinderCacheValidator.criticalValid(this, isSendTextRequestApiValid(), networkQueueLocatorResolved, receiveUnionLocatorResolved, openUnionLocatorResolved)) {
                    resolvedAll = true;
                    saveCache();
                }
            }
            if (DexFinderCacheValidator.criticalValid(this, isSendTextRequestApiValid(), networkQueueLocatorResolved, receiveUnionLocatorResolved, openUnionLocatorResolved)) {
                DexFinderLog.detail(VERBOSE, "命中缓存: " + DexRuntimeKey.shortKey(runtimeCacheKey));
                resolvedAll = true;
                return;
            }
            List<String> issues = DexFinderCacheValidator.criticalIssues(this, isSendTextRequestApiValid(), networkQueueLocatorResolved, receiveUnionLocatorResolved, openUnionLocatorResolved);
            h.Hchat.utils.HLog.e(TAG + " 缓存关键项校验失败，整份作废并全量重解析: " + issues);
            cachePrefs.edit().clear().commit();
            resetCriticalForReparse();
        }
        cacheDescriptorInvalid = false;
        resolveAddMsgClasses();
        resolveReceiveLuckyMoney();
        resolveOpenLuckyMoney();
        resolveNetworkQueue();
        resolveServiceManagerApi();
        resolveSendTextMsg();
        resolveGetContactServiceApi();
        resolveSendImageApi();
        resolveImageCdnDownloadApi();
        resolveSendFileApi();
        resolveSendXmlApi();
        resolveGroupSolitaireApi();
        resolveLocalMessageApi();
        resolveSendVideoTaskApi();
        resolveVideoPathApi();
        resolveVideoInfoApi();
        resolveSendVoiceApi();
        resolveSendEmojiApi();
        resolveFavoriteApi();
        resolveTransferOperationApi();
        resolveTransferQueryApi();
        resolveVerifyUserApi();
        resolveContactCardApi();
        resolvePatMessageApi();
        resolveDatabaseApi();
        resolveConversationDeleteApi();
        resolveMessageClearApi();
        resolveConversationMuteApi();
        resolveGroupMemberDisplayName();
        resolveAddChatroomMemberApi();
        resolveInviteChatroomMemberApi();
        resolveDelChatroomMemberApi();
        resolveRevokeMsgApi();
        resolveUploadDeviceStepApi();
        resolveContactLabelNetworkApi();
        resolveSnsUploadApi();
        resolveChatPageApi();
        resolveScriptSendHookApi();
        resolveWishWxHb();
        resolvePacketCompatClasses();
        resolveProtobufPacketApi();
        resolveEcsGiftApi();
        DexFinderLog.logMissingCritical(this);
        resolvedAll = true;
        saveCache();
        DexFinderLog.detail(VERBOSE, "解析完成并缓存: " + DexRuntimeKey.shortKey(runtimeCacheKey));
    }

    private void applyOptionalCacheVersionsIfNeeded() {
        DexCacheGroups.applyInvalidation(this, cachePrefs, staleCacheGroups);
    }

    /** 缓存作废后清掉全部 locator 字段，避免非关键旧值让全量解析短路。 */
    /** 缓存作废后清掉关键字段，确保接下来的全量解析不会因旧值短路。 */
    private void resetCriticalForReparse() {
        DexFinderCacheSupport.clearLocatorFields(this);
        sqliteDbWrapperClass = null;
        if (addMsgClasses != null) addMsgClasses.clear();
        emojiSendMethod = null;
        sendFileMethod = null;
        sendFileAttachDirMethod = null;
        sendFileAttachPathMethod = null;
        sendXmlAppMsgMethod = null;
        appMsgParseMethod = null;
        sendTextMsgClass = null;
        sendTextMsgCtorLong = null;
        sendTextMsgCtorObject = null;
        sendImageMethod = null;
        sendVideoMethod = null;
        serviceGetterMethod = null;
        netQueueClass = null;
        networkQueueLocatorResolved = false;
        ecsGiftTaskClass = null;
        ecsGiftServiceClass = null;
        ecsGiftMsgClass = null;
        ecsGiftLocatorResolved = false;
        contactMuteStateMethod = null;
        contactMuteEnableMethod = null;
        contactMuteDisableMethod = null;
        chatroomMuteServiceGetterMethod = null;
        chatroomMuteBuildMethod = null;
        chatroomMuteSubmitMethod = null;
        groupMemberDisplayNameMethod = null;
        receiveLuckyMoneyUnionClass = null;
        openLuckyMoneyUnionClass = null;
        unionReceiveCtor = null;
        unionOpenCtor10 = null;
        unionOpenCtor9 = null;
        receiveUnionLocatorResolved = false;
        openUnionLocatorResolved = false;
    }

    public synchronized boolean isResolvedAll() {
        return resolvedAll;
    }

    // ============ AddMsg ============
    private void resolveAddMsgClasses() {
        try {
            // 策略1: 搜索 "dkAddMsg" (OR 搜索，不同时要求两个字符串)
            List<MethodData> methods1 = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("dkAddMsg"));
            DexFinderCandidates.collectMethodOwnerClass(classLoader, methods1, addMsgClasses);
            addMsgClasses.removeIf(clazz -> !AddMsgLocatorSupport.isOwnerClass(clazz));

            // 策略2: 搜索 "processAddMsg"
            if (addMsgClasses.isEmpty()) {
                List<MethodData> methods2 = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("processAddMsg"));
                DexFinderCandidates.collectMethodOwnerClass(classLoader, methods2, addMsgClasses);
                addMsgClasses.removeIf(clazz -> !AddMsgLocatorSupport.isOwnerClass(clazz));
            }

            // 保留原国内版候选，但 Play 版同名类不能仅凭存在就登记。
            Class<?> knownStorage = KavaReflector.loadClass("com.tencent.mm.storage.x7", classLoader);
            if (AddMsgLocatorSupport.isOwnerClass(knownStorage) && !addMsgClasses.contains(knownStorage)) {
                addMsgClasses.add(knownStorage);
            }

            if (addMsgClasses.isEmpty()) {
                h.Hchat.utils.HLog.e(TAG + " AddMsg类仍未找到");
            } else {
                h.Hchat.utils.HLog.i(TAG + " AddMsg类: " + cacheSerializer.joinClassNames(addMsgClasses));
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveAddMsg 失败: " + e.getMessage(), e);
        }
    }

    // ============ 收红包 ============
    private void resolveReceiveLuckyMoney() {
        try {
            // 策略1: 用真实的 CGI URL 字符串定位
            List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("cgi-bin/mmpay-bin/receivewxhb"));
            for (ClassData cd : classes) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    Constructor<?> ctor = DexFinderCtors.findFirstByArgCounts(cl, 7, 10, 8);
                    if (ctor != null) {
                        receiveLuckyMoneyClass = cl;
                        receiveCtor = ctor;
                        break;
                    }
                } catch (Throwable ignored) {}
            }

            // 策略2: 回退到旧锚点
            if (receiveLuckyMoneyClass == null) {
                List<ClassData> classes2 = dexKit.findClass(
                        DexFinderMatchers.classUsingStrings("receivehongbao"));
                for (ClassData cd : classes2) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                        Constructor<?> ctor = DexFinderCtors.findByArgCount(cl, 7);
                        if (ctor != null) {
                            receiveLuckyMoneyClass = cl;
                            receiveCtor = ctor;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }

            resolveReceiveLuckyMoneyUnion();

            DexFinderLog.detail(VERBOSE, "收红包类: " +
                    (receiveLuckyMoneyClass != null ? receiveLuckyMoneyClass.getName() : "null")
                    + " Union=" + (receiveLuckyMoneyUnionClass != null
                    ? receiveLuckyMoneyUnionClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveReceive 失败: " + e.getMessage(), e);
        }
    }

    private boolean resolveReceiveLuckyMoneyUnion() {
        receiveLuckyMoneyUnionClass = null;
        unionReceiveCtor = null;
        receiveUnionLocatorResolved = false;
        try {
            List<ClassData> classes = dexKit.findClass(DexFinderMatchers.classUsingStrings(
                    "MicroMsg.NetSceneReceiveLuckyMoneyUnion", "union_source"));
            for (ClassData cd : classes) {
                try {
                    Class<?> clazz = KavaReflector.loadClass(cd.getName(), classLoader);
                    Constructor<?> ctor = DexFinderCtors.findByArgCount(clazz, 6);
                    if (ctor == null) continue;
                    receiveLuckyMoneyUnionClass = clazz;
                    unionReceiveCtor = ctor;
                    break;
                } catch (Throwable ignored) {}
            }
            receiveUnionLocatorResolved = receiveLuckyMoneyUnionClass != null
                    && unionReceiveCtor != null;
            DexFinderLog.detail(VERBOSE, "Union收红包类: " + (receiveLuckyMoneyUnionClass != null
                    ? receiveLuckyMoneyUnionClass.getName() : "null")
                    + " ctor6=" + (unionReceiveCtor != null));
            return receiveUnionLocatorResolved;
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveReceiveUnion 失败: " + e.getMessage(), e);
            return false;
        }
    }

    // ============ 拆红包 ============
    private void resolveOpenLuckyMoney() {
        try {
            // 策略1: 用真实的 CGI URL 字符串定位
            List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("cgi-bin/mmpay-bin/openwxhb"));
            for (ClassData cd : classes) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    Constructor<?> c10 = DexFinderCtors.findByArgCount(cl, 10);
                    Constructor<?> c9 = DexFinderCtors.findByArgCount(cl, 9);
                    Constructor<?> c8 = DexFinderCtors.findByArgCount(cl, 8);
                    if (c10 != null || c9 != null || c8 != null) {
                        openLuckyMoneyClass = cl;
                        openCtor10 = c10;
                        openCtor9 = c9;
                        openCtor8 = c8;
                        break;
                    }
                } catch (Throwable ignored) {}
            }

            // 策略2: 回退到旧锚点
            if (openLuckyMoneyClass == null) {
                List<ClassData> classes2 = dexKit.findClass(
                        DexFinderMatchers.classUsingStrings("open lucky"));
                for (ClassData cd : classes2) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                        Constructor<?> c10 = DexFinderCtors.findByArgCount(cl, 10);
                        Constructor<?> c9 = DexFinderCtors.findByArgCount(cl, 9);
                        Constructor<?> c8 = DexFinderCtors.findByArgCount(cl, 8);
                        if (c10 != null || c9 != null || c8 != null) {
                            openLuckyMoneyClass = cl;
                            openCtor10 = c10;
                            openCtor9 = c9;
                            openCtor8 = c8;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }

            resolveOpenLuckyMoneyUnion();

            DexFinderLog.detail(VERBOSE, "拆红包类: " +
                    (openLuckyMoneyClass != null ? openLuckyMoneyClass.getName() : "null")
                    + " Union=" + (openLuckyMoneyUnionClass != null
                    ? openLuckyMoneyUnionClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveOpen 失败: " + e.getMessage(), e);
        }
    }

    private boolean resolveOpenLuckyMoneyUnion() {
        openLuckyMoneyUnionClass = null;
        unionOpenCtor10 = null;
        unionOpenCtor9 = null;
        openUnionLocatorResolved = false;
        try {
            List<ClassData> classes = dexKit.findClass(DexFinderMatchers.classUsingStrings(
                    "MicroMsg.NetSceneOpenLuckyMoneyUnion", "union_source"));
            for (ClassData cd : classes) {
                try {
                    Class<?> clazz = KavaReflector.loadClass(cd.getName(), classLoader);
                    Constructor<?> ctor10 = DexFinderCtors.findByArgCount(clazz, 10);
                    Constructor<?> ctor9 = DexFinderCtors.findByArgCount(clazz, 9);
                    if (ctor10 == null && ctor9 == null) continue;
                    openLuckyMoneyUnionClass = clazz;
                    unionOpenCtor10 = ctor10;
                    unionOpenCtor9 = ctor9;
                    break;
                } catch (Throwable ignored) {}
            }
            openUnionLocatorResolved = openLuckyMoneyUnionClass != null
                    && (unionOpenCtor10 != null || unionOpenCtor9 != null);
            DexFinderLog.detail(VERBOSE, "Union拆红包类: " + (openLuckyMoneyUnionClass != null
                    ? openLuckyMoneyUnionClass.getName() : "null")
                    + " ctor10=" + (unionOpenCtor10 != null)
                    + " ctor9=" + (unionOpenCtor9 != null));
            return openUnionLocatorResolved;
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveOpenUnion 失败: " + e.getMessage(), e);
            return false;
        }
    }

    // ============ 网络队列 ============
    private void resolveNetworkQueue() {
        netQueueClass = null;
        netQueueCandidateClasses.clear();
        networkQueueLocatorResolved = false;
        try {
            DexFinderQueue.collectKnown(netQueueCandidateClasses, classLoader);

            // 已知队列类（8.0.80 的 modelbase.s1）命中后直接结束，
            // 不再跑 15 个 DexKit 锚点查询。
            for (Class<?> candidate : netQueueCandidateClasses) {
                if (DexFinderQueue.isVerifiedQueueClassCandidate(candidate, receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass)) {
                    netQueueClass = candidate;
                    h.Hchat.utils.HLog.d(TAG + " 网络队列候选命中: " + candidate.getName());
                    networkQueueLocatorResolved = DexFinderQueue.logResolution(netQueueClass, netQueueCandidateClasses.size(), receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass, VERBOSE);
                    return;
                }
            }

            // 先按真实红包请求类型筛选，避免 doSceneImp 的普通业务类抢到首位。
            DexFinderQueue.collectByAnchors(dexKit, classLoader, netQueueCandidateClasses);
            for (Class<?> candidate : netQueueCandidateClasses) {
                if (DexFinderQueue.isVerifiedQueueClassCandidate(candidate, receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass)) {
                    netQueueClass = candidate;
                    h.Hchat.utils.HLog.d(TAG + " 网络队列候选命中: " + candidate.getName());
                    networkQueueLocatorResolved = DexFinderQueue.logResolution(netQueueClass, netQueueCandidateClasses.size(), receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass, VERBOSE);
                    return;
                }
            }

            // 策略1: 搜索 doSceneImp 字符串，找到包含 dispatch 方法的类
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("doSceneImp"));
            if (netQueueClass == null) {
                for (MethodData m : methods) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(m.getClassName(), classLoader);
                        addNetQueueCandidate(cl);
                        if (DexFinderQueue.isQueueClassCandidate(cl, receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass)) {
                            netQueueClass = cl;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }

            // 策略2: 如果没找到直接发包方法，继续收集候选，后面再统一筛选。
            if (netQueueClass == null) {
                for (MethodData m : methods) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(m.getClassName(), classLoader);
                        addNetQueueCandidate(cl);
                    } catch (Throwable ignored) {}
                }
            }

            if (netQueueClass == null || !DexFinderQueue.isQueueClassCandidate(netQueueClass, receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass)) {
                Class<?> sendClass = DexFinderQueue.findFirstLikelyQueueClass(netQueueCandidateClasses, receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass);
                if (sendClass != null) netQueueClass = sendClass;
            }
            if (netQueueClass == null) {
                // 8.0.80 兜底1：按常见方法名 + 形状找队列类。
                for (Class<?> candidate : netQueueCandidateClasses) {
                    if (DexFinderQueue.hasQueueLikeDispatchMethod(candidate)) {
                        netQueueClass = candidate;
                        h.Hchat.utils.HLog.e(TAG + " 网络队列兜底1命中: " + candidate.getName());
                        break;
                    }
                }
            }
            if (netQueueClass == null) {
                // 8.0.80 兜底2：方法名已被混淆，改为只看签名形状
                // (任意非基本类型请求, int) -> boolean/int，且类里此类方法数量唯一或最多。
                Class<?> best = null;
                int bestScore = 0;
                for (Class<?> candidate : netQueueCandidateClasses) {
                    int score = DexFinderQueue.countQueueShapedMethods(candidate);
                    if (score > bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                }
                if (best != null) {
                    netQueueClass = best;
                    h.Hchat.utils.HLog.e(TAG + " 网络队列兜底2命中: " + best.getName()
                            + " 形状方法数=" + bestScore);
                }
            }

            networkQueueLocatorResolved = DexFinderQueue.logResolution(netQueueClass, netQueueCandidateClasses.size(), receiveLuckyMoneyClass, receiveLuckyMoneyUnionClass, openLuckyMoneyClass, openLuckyMoneyUnionClass, VERBOSE);
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveQueue 失败: " + e.getMessage(), e);
        }
    }

    // ============ 祝福语 ============
    private void resolveWishWxHb() {
        if (wishLocatorResolved) return;
        if (wishWxHbClass != null) {
            wishLocatorResolved = true;
            return;
        }
        try {
            String[][] anchors = {
                    {"/cgi-bin/mmpay-bin/wishwxhb"},
                    {"wishwxhb"},
                    {"NetSceneWishWxHb"}
            };
            for (String[] anchor : anchors) {
                List<ClassData> classes = dexKit.findClass(DexFinderMatchers.classUsingStrings(anchor));
                for (ClassData cd : classes) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                        Constructor<?> ctor = DexFinderCtors.findByArgCount(cl, 4);
                        if (ctor != null) {
                            wishWxHbClass = cl;
                            wishWxHbCtor = ctor;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
                if (wishWxHbClass != null) break;
            }
            DexFinderLog.detail(VERBOSE, "祝福语类: " +
                    (wishWxHbClass != null ? wishWxHbClass.getName() : "null"));
            wishLocatorResolved = true;
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveWish 失败: " + e.getMessage(), e);
        }
    }

    // ============ 文本消息发送 ============
    public void resolveServiceManagerApi() {
        boolean loaded = ensureSnapshotLoaded();
        if (loaded && DexFinderPredicates.isServiceGetterMethod(serviceGetterMethod)) return;
        try {
            if (DexFinderPredicates.isServiceGetterMethod(serviceGetterMethod)) return;
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("calling getService(...)"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isServiceGetterMethod(method)) continue;
                    KavaReflector.accessible(method);
                    serviceGetterMethod = method;
                    break;
                } catch (Throwable ignored) {}
            }
            DexFinderLog.detail(VERBOSE, "服务容器方法: " + DexFinderLog.methodName(serviceGetterMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveServiceManagerApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveSendTextMsg() {
        boolean snapshotLoaded = ensureSnapshotLoaded();
        if (snapshotLoaded && isSendTextLocatorCacheCurrent()) {
            sendTextMsgLocatorResolved = true;
            return;
        }
        if (snapshotLoaded) sendTextMsgLocatorResolved = false;
        if (sendTextMsgLocatorResolved && isSendTextRequestApiValid()) return;
        sendTextMsgLocatorResolved = false;
        try {
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/newsendmsg"},
                            {"MicroMsg.NetSceneSendMsg"},
                            {"NetSceneSendMsg"},
                            {"newsendmsg"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/newsendmsg"},
                            {"MicroMsg.NetSceneSendMsg"},
                            {"NetSceneSendMsg"}
                    });

            for (Class<?> cl : candidates) {
                Constructor<?> longCtor = findSendTextConstructor(cl, long.class);
                Constructor<?> objectCtor = findSendTextConstructor(cl, Object.class);
                if (longCtor != null || objectCtor != null) {
                    sendTextMsgClass = cl;
                    sendTextMsgCtorLong = longCtor;
                    sendTextMsgCtorObject = objectCtor;
                    sendTextMsgLocatorResolved = isSendTextRequestApiValid();
                    break;
                }
            }

            DexFinderLog.detail(VERBOSE, "文本发送类: "
                    + (sendTextMsgClass != null ? sendTextMsgClass.getName() : "null")
                    + " longCtor=" + (sendTextMsgCtorLong != null)
                    + " objectCtor=" + (sendTextMsgCtorObject != null));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendText 失败: " + e.getMessage(), e);
        }
    }

    private Constructor<?> findSendTextConstructor(Class<?> owner, Class<?> sourceArgsType) {
        return SendTextLocatorSupport.findSendTextConstructor(owner, sourceArgsType);
    }

    private boolean isSendTextLocatorCacheCurrent() {
        return SendTextLocatorSupport.isCacheCurrent(cachePrefs, isSendTextRequestApiValid());
    }

    private boolean isSendTextRequestApiValid() {
        return SendTextLocatorSupport.isRequestApiValid(sendTextMsgClass, sendTextMsgCtorLong, sendTextMsgCtorObject);
    }

    private void restoreSendTextLocatorCacheState() {
        sendTextMsgLocatorResolved = isSendTextLocatorCacheCurrent();
    }

    private void saveSendTextLocatorCache(SharedPreferences.Editor editor) {
        SendTextLocatorSupport.saveCache(editor, sendTextMsgLocatorResolved, isSendTextRequestApiValid());
    }

    public void resolveGetContactServiceApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (getContactAddMethods.isEmpty()) {
                collectGetContactAddMethods("dkverify add Contact");
                collectGetContactAddMethods("[addContact] has consume");
            }
            if (getContactServiceGetters.isEmpty()) {
                collectGetContactServiceGetters();
            }
            DexFinderLog.detail(VERBOSE, "联系人资料服务方法: " + getContactAddMethods.size());
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveGetContactServiceApi 失败: " + e.getMessage(), e);
        }
    }

    private void collectGetContactAddMethods(String anchor) {
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(anchor));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isGetContactAddMethod(method)) continue;
                    KavaReflector.accessible(method);
                    if (!getContactAddMethods.contains(method)) {
                        getContactAddMethods.add(method);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private void collectGetContactServiceGetters() {
        for (Method addMethod : getContactAddMethods) {
            if (addMethod == null) continue;
            collectServiceGettersForType(addMethod.getDeclaringClass());
            for (Class<?> itf : addMethod.getDeclaringClass().getInterfaces()) {
                collectServiceGettersForType(itf);
            }
        }
    }

    private void collectServiceGettersForType(Class<?> serviceType) {
        if (serviceType == null || serviceType == Object.class) return;
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.paramCount(0);
            mm.returnType(serviceType);
            fm.matcher(mm);
            List<MethodData> methods = dexKit.findMethod(fm);
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isGetContactServiceGetter(method, serviceType)) continue;
                    KavaReflector.accessible(method);
                    if (!getContactServiceGetters.contains(method)) {
                        getContactServiceGetters.add(method);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    // ============ 图片消息发送 ============
    public void resolveSendImageApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isSendImageAppInfoMethod(sendImageMethod, sendImageAsyncParamsClass)) {
                resolveSendImageAsyncAppInfoApi();
                resolveImageBestPathApi();
                return;
            }

            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("sendImg: args error"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isSendImageAppInfoMethod(method, sendImageAsyncParamsClass)) continue;
                    KavaReflector.accessible(method);
                    sendImageMethod = method;
                    break;
                } catch (Throwable ignored) {}
            }
            if (sendImageMethod == null) {
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isSendImageMethod(method)) continue;
                        KavaReflector.accessible(method);
                        sendImageMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            DexFinderLog.detail(VERBOSE, "图片发送方法: " + DexFinderLog.methodName(sendImageMethod));
            resolveSendImageAsyncAppInfoApi();
            resolveImageBestPathApi();
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendImageApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveImageCdnDownloadApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            resolveMarsCdnDownloadApi();
            if (isImageCdnTaskClass(imageCdnTaskClass)
                    && DexFinderPredicates.isPreferredImageCdnSubmitMethod(imageCdnSubmitMethod, imageCdnTaskClass)
                    && DexFinderPredicates.isImageCdnServiceGetterMethod(imageCdnServiceGetterMethod, imageCdnSubmitMethod)) {
                return;
            }
            imageCdnSubmitMethod = null;
            imageCdnServiceGetterMethod = null;

            if (!isImageCdnTaskClass(imageCdnTaskClass)) {
                List<ClassData> classes = dexKit.findClass(DexFinderMatchers.classUsingStrings(
                        "field_fullpath",
                        "field_fileId",
                        "field_aesKey",
                        "field_fileType"));
                for (ClassData classData : classes) {
                    try {
                        Class<?> clazz = classData.getInstance(classLoader);
                        if (!isImageCdnTaskClass(clazz)) continue;
                        imageCdnTaskClass = clazz;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (!isImageCdnTaskClass(imageCdnTaskClass)) {
                List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(
                        "field_fullpath",
                        "field_fileId",
                        "field_fileType"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        Class<?> ret = method.getReturnType();
                        if (isImageCdnTaskClass(ret)) {
                            imageCdnTaskClass = ret;
                            break;
                        }
                        for (Class<?> param : method.getParameterTypes()) {
                            if (!isImageCdnTaskClass(param)) continue;
                            imageCdnTaskClass = param;
                            break;
                        }
                        if (imageCdnTaskClass != null) break;
                    } catch (Throwable ignored) {}
                }
            }

            if (imageCdnTaskClass != null) {
                FindMethod fm = new FindMethod();
                MethodMatcher mm = new MethodMatcher();
                mm.paramCount(2);
                fm.matcher(mm);
                List<MethodData> methods = dexKit.findMethod(fm);
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isPreferredImageCdnSubmitMethod(method, imageCdnTaskClass)) continue;
                        KavaReflector.accessible(method);
                        imageCdnSubmitMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (imageCdnTaskClass != null && imageCdnSubmitMethod == null) {
                FindMethod fm = new FindMethod();
                MethodMatcher mm = new MethodMatcher();
                mm.paramCount(1);
                fm.matcher(mm);
                List<MethodData> methods = dexKit.findMethod(fm);
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isImageCdnSubmitMethod(method, imageCdnTaskClass)) continue;
                        KavaReflector.accessible(method);
                        imageCdnSubmitMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (imageCdnSubmitMethod == null) {
                List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(
                        "field_fileId",
                        "field_aesKey",
                        "field_fullpath"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isImageCdnSubmitMethod(method, imageCdnTaskClass)) continue;
                        KavaReflector.accessible(method);
                        imageCdnSubmitMethod = method;
                        imageCdnTaskClass = method.getParameterTypes()[0];
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (imageCdnSubmitMethod != null) {
                Class<?> owner = imageCdnSubmitMethod.getDeclaringClass();
                FindMethod fm = new FindMethod();
                MethodMatcher mm = new MethodMatcher();
                mm.paramCount(0);
                fm.matcher(mm);
                List<MethodData> methods = dexKit.findMethod(fm);
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!KavaReflector.isStatic(method)) continue;
                        if (method.getReturnType() != owner) continue;
                        KavaReflector.accessible(method);
                        imageCdnServiceGetterMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            DexFinderLog.detail(VERBOSE, "图片CDN下载API: task=" + DexFinderLog.className(imageCdnTaskClass)
                    + " submit=" + DexFinderLog.methodName(imageCdnSubmitMethod)
                    + " getter=" + DexFinderLog.methodName(imageCdnServiceGetterMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveImageCdnDownloadApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolveMarsCdnDownloadApi() {
        try {
            if (isMarsCdnReady()) return;
            try {
                marsCdnManagerClass = classLoader.loadClass("com.tencent.mars.cdn.CdnManager");
            } catch (Throwable ignored) {}
            try {
                marsCdnDownloadRequestClass = classLoader.loadClass("com.tencent.mars.cdn.CdnManager$C2CDownloadRequest");
            } catch (Throwable ignored) {}
            if (marsCdnDownloadRequestClass == null) {
                try {
                    marsCdnDownloadRequestClass = classLoader.loadClass("com.tencent.mars.cdn.CdnLogic$C2CDownloadRequest");
                } catch (Throwable ignored) {}
            }
            if (marsCdnDownloadRequestClass == null) {
                List<ClassData> classes = dexKit.findClass(DexFinderMatchers.classUsingStrings("must set marscdnBizType,apptype"));
                for (ClassData classData : classes) {
                    try {
                        Class<?> clazz = classData.getInstance(classLoader);
                        if (isMarsCdnRequestClass(clazz)) {
                            marsCdnDownloadRequestClass = clazz;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }
            if (marsCdnDownloadCallbackClass == null) {
                try {
                    marsCdnDownloadCallbackClass = classLoader.loadClass("com.tencent.mars.cdn.CdnManager$DownloadCallback");
                } catch (Throwable ignored) {}
            }
            if (marsCdnDownloadCallbackClass == null) {
                try {
                    marsCdnDownloadCallbackClass = classLoader.loadClass("com.tencent.mars.cdn.CdnLogic$DownloadCallback");
                } catch (Throwable ignored) {}
            }
            if (marsCdnDownloadCallbackClass == null) {
                List<ClassData> classes = dexKit.findClass(DexFinderMatchers.classUsingStrings("aeskey must be 32 bytes"));
                for (ClassData classData : classes) {
                    try {
                        Class<?> clazz = classData.getInstance(classLoader);
                        if (isMarsCdnCallbackClass(clazz)) {
                            marsCdnDownloadCallbackClass = clazz;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }
            if (marsCdnManagerClass != null && marsCdnDownloadRequestClass != null && marsCdnDownloadCallbackClass != null) {
                marsCdnStartDownloadMethod = findMarsStartDownloadMethod(
                        marsCdnManagerClass,
                        marsCdnDownloadRequestClass,
                        marsCdnDownloadCallbackClass);
            }
            if (marsCdnManagerClass != null && marsCdnStartDownloadMethod == null) {
                for (Method method : marsCdnManagerClass.getDeclaredMethods()) {
                    if (!"startC2CDownload".equals(method.getName())) continue;
                    Class<?>[] params = method.getParameterTypes();
                    if (params.length != 2) continue;
                    KavaReflector.accessible(method);
                    marsCdnStartDownloadMethod = method;
                    marsCdnDownloadRequestClass = params[0];
                    marsCdnDownloadCallbackClass = params[1];
                    break;
                }
            }
            DexFinderLog.detail(VERBOSE, "Mars CDN下载API: manager=" + DexFinderLog.className(marsCdnManagerClass)
                    + " request=" + DexFinderLog.className(marsCdnDownloadRequestClass)
                    + " callback=" + DexFinderLog.className(marsCdnDownloadCallbackClass)
                    + " start=" + DexFinderLog.methodName(marsCdnStartDownloadMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveMarsCdnDownloadApi 失败: " + e.getMessage(), e);
        }
    }

    private boolean isMarsCdnRequestClass(Class<?> clazz) {
        if (clazz == null) return false;
        if (clazz.getName().contains("C2CDownloadRequest")) return true;
        return KavaReflector.findMethod(clazz, "setFileid", String.class) != null
                && KavaReflector.findMethod(clazz, "setAeskey", String.class) != null
                && KavaReflector.findMethod(clazz, "setSavePath2", String.class) != null
                && KavaReflector.findMethod(clazz, "setFileType", int.class) != null;
    }

    private boolean isMarsCdnCallbackClass(Class<?> clazz) {
        if (clazz == null) return false;
        String name = clazz.getName();
        return name.contains("DownloadCallback") || name.contains("CdnCallback");
    }

    private boolean sameOrAssignable(Class<?> a, Class<?> b) {
        return a == b || a.isAssignableFrom(b) || b.isAssignableFrom(a);
    }

    private Method findMarsStartDownloadMethod(Class<?> managerClass, Class<?> requestClass, Class<?> callbackClass) {
        if (managerClass == null || requestClass == null || callbackClass == null) return null;
        for (Method method : managerClass.getDeclaredMethods()) {
            if (!"startC2CDownload".equals(method.getName())) continue;
            Class<?>[] params = method.getParameterTypes();
            if (params.length != 2) continue;
            if (!sameOrAssignable(params[0], requestClass)) continue;
            if (!sameOrAssignable(params[1], callbackClass)) continue;
            KavaReflector.accessible(method);
            return method;
        }
        return null;
    }

    private void resolveImageBestPathApi() {
        try {
            if (!DexFinderPredicates.isImageBestPathMethod(imageBestPathMethod)) {
                imageBestPathMethod = null;
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("[getBigPicPath] msg is null."));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isImageBestPathMethod(method)) continue;
                        KavaReflector.accessible(method);
                        imageBestPathMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            Class<?> storageClass = imageBestPathMethod != null
                    ? imageBestPathMethod.getDeclaringClass() : null;
            if (!DexFinderPredicates.isImageStorageGetter(imageStorageGetterMethod, storageClass)) {
                imageStorageGetterMethod = findImageStorageGetter(storageClass);
            }
            if (!DexFinderPredicates.isImageTokenPathMethod(imageTokenPathMethod)) {
                imageTokenPathMethod = null;
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings(
                                "THUMBNAIL://",
                                "THUMBNAIL_DIRPATH://",
                                "read img buf failed: "));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isImageTokenPathMethod(method)) continue;
                        imageTokenPathMethod = KavaReflector.accessible(method);
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            DexFinderLog.detail(VERBOSE, "图片原图路径API: path=" + DexFinderLog.methodName(imageBestPathMethod)
                    + " storage=" + DexFinderLog.methodName(imageStorageGetterMethod)
                    + " token=" + DexFinderLog.methodName(imageTokenPathMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveImageBestPathApi 失败: " + e.getMessage(), e);
        }
    }

    private Method findImageStorageGetter(Class<?> storageClass) {
        if (storageClass == null) return null;
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.paramCount(0);
            mm.returnType(storageClass.getName());
            fm.matcher(mm);
            for (MethodData methodData : dexKit.findMethod(fm)) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isImageStorageGetter(method, storageClass)) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void resolveSendImageAsyncAppInfoApi() {
        try {
            if (isSendImageAsyncAppInfoApiReady()) return;
            resolveSendImageAsyncParamClasses();
            if (sendImageAppInfoClass == null) {
                sendImageAppInfoClass = findSendImageAppInfoClass();
            }
            if (!DexFinderPredicates.isSendImageAsyncSubmitMethod(sendImageAsyncSubmitMethod, sendImageAsyncParamsClass)) {
                sendImageAsyncSubmitMethod = findSendImageAsyncSubmitMethod();
            }
            DexFinderLog.detail(VERBOSE, "图片新版appid链路: params=" + DexFinderLog.className(sendImageAsyncParamsClass)
                    + " cross=" + DexFinderLog.className(sendImageCrossParamsClass)
                    + " appinfo=" + DexFinderLog.className(sendImageAppInfoClass)
                    + " submit=" + DexFinderLog.methodName(sendImageAsyncSubmitMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendImageAsyncAppInfoApi 失败: " + e.getMessage(), e);
        }
    }

    private boolean isSendImageAsyncAppInfoApiReady() {
        return sendImageAsyncParamsClass != null
                && sendImageCrossParamsClass != null
                && sendImageAppInfoClass != null
                && DexFinderPredicates.isSendImageAsyncSubmitMethod(sendImageAsyncSubmitMethod, sendImageAsyncParamsClass);
    }

    private void resolveSendImageAsyncParamClasses() {
        if (sendImageAsyncParamsClass != null && sendImageCrossParamsClass != null) return;
        try {
            List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("msg_raw_img_send", "crossParams", "imgPath", "fromUsername", "toUsername"));
            for (ClassData classData : classes) {
                try {
                    Class<?> clazz = KavaReflector.loadClass(classData.getName(), classLoader);
                    Constructor<?> ctor = findSendImageAsyncParamsCtor(clazz);
                    if (ctor == null) continue;
                    sendImageAsyncParamsClass = clazz;
                    sendImageCrossParamsClass = ctor.getParameterTypes()[4];
                    break;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private Class<?> findSendImageAppInfoClass() {
        Class<?> fromCrossParams = findSendImageAppInfoClassFromCrossParams();
        if (fromCrossParams != null) return fromCrossParams;
        try {
            List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("appid", "mediatagname", "messageext", "messageaction", "appinfo"));
            for (ClassData classData : classes) {
                try {
                    Class<?> clazz = KavaReflector.loadClass(classData.getName(), classLoader);
                    if (isSendImageAppInfoClass(clazz)) return clazz;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Method findSendImageAsyncSubmitMethod() {
        if (sendImageAsyncParamsClass == null) return null;
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.paramTypes(sendImageAsyncParamsClass.getName());
            fm.matcher(mm);
            List<MethodData> methods = dexKit.findMethod(fm);
            Method fallback = null;
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isSendImageAsyncSubmitMethod(method, sendImageAsyncParamsClass)) continue;
                    KavaReflector.accessible(method);
                    if (DexFinderPredicates.isKotlinFlowReturn(method)) return method;
                    if (fallback == null) fallback = method;
                } catch (Throwable ignored) {}
            }
            return fallback;
        } catch (Throwable ignored) {}
        return null;
    }

    public void resolveSendFileApi() {
        resolveSendFileApi(false);
    }

    public void resolveSendFileApi(boolean force) {
        if (!force && ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isSendFileAppMsgMethod(sendFileMethod)) {
                if (sendFileAttachDirMethod == null || sendFileAttachPathMethod == null) {
                    resolveSendFileAttachHelpers(sendFileMethod.getDeclaringClass());
                }
                return;
            }

            List<Class<?>> candidates = new ArrayList<>();
            collectAppMsgLogicCandidates(candidates, 20,
                    new String[][]{
                            {"summerbig content url:"},
                            {"MicroMsg.AppMsgLogic"},
                            {"/cgi-bin/micromsg-bin/uploadappattach"}
                    });

            for (Class<?> clazz : candidates) {
                Method method = findSendFileAppMsgMethod(clazz);
                if (method == null) continue;
                KavaReflector.accessible(method);
                sendFileMethod = method;
                resolveSendFileAttachHelpers(clazz);
                break;
            }
            if (sendFileMethod == null) {
                // 8.0.80: com.tencent.mm.pluginsdk.model.app.k0#F(WXMediaMessage,String,String,String,int,String)
                Class<?> known = KavaReflector.loadClass(
                        "com.tencent.mm.pluginsdk.model.app.k0", classLoader);
                if (known != null) {
                    Method method = findSendFileAppMsgMethod(known);
                    if (method != null) {
                        KavaReflector.accessible(method);
                        sendFileMethod = method;
                        resolveSendFileAttachHelpers(known);
                    }
                }
            }
            if (sendFileMethod != null && (sendFileAttachDirMethod == null || sendFileAttachPathMethod == null)) {
                resolveSendFileAttachHelpers(sendFileMethod.getDeclaringClass());
            }

            DexFinderLog.detail(VERBOSE, "文件发送方法: " + DexFinderLog.methodName(sendFileMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendFileApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveSendXmlApi() {
        resolveSendXmlApi(false);
    }

    public void resolveSendXmlApi(boolean force) {
        if (!force && ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isSendXmlAppMsgMethod(sendXmlAppMsgMethod)) {
                resolveAppMsgParseMethod(sendXmlAppMsgMethod.getParameterTypes()[0]);
                return;
            }

            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("summerbig sendAppMsg attachFilePath"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isSendXmlAppMsgMethod(method)) continue;
                    KavaReflector.accessible(method);
                    sendXmlAppMsgMethod = method;
                    resolveAppMsgParseMethod(method.getParameterTypes()[0]);
                    break;
                } catch (Throwable ignored) {}
            }
            if (sendXmlAppMsgMethod == null) {
                // 8.0.80 已无 "summerbig sendAppMsg attachFilePath" 锚点；
                // com.tencent.mm.pluginsdk.model.app.k0#M/N 是静态 Pair 返回的发送入口。
                Class<?> known = KavaReflector.loadClass(
                        "com.tencent.mm.pluginsdk.model.app.k0", classLoader);
                if (known != null) {
                    for (Method method : KavaReflector.declaredMethods(known)) {
                        if (!DexFinderPredicates.isSendXmlAppMsgMethod(method)) continue;
                        KavaReflector.accessible(method);
                        sendXmlAppMsgMethod = method;
                        resolveAppMsgParseMethod(method.getParameterTypes()[0]);
                        break;
                    }
                }
            }

            DexFinderLog.detail(VERBOSE, "XML发送方法: " + DexFinderLog.methodName(sendXmlAppMsgMethod)
                    + " parse=" + DexFinderLog.methodName(appMsgParseMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendXmlApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveMsgDescTextApi() {
        if (ensureSnapshotLoaded() && msgDescLocatorResolved) return;
        try {
            if (msgDescLocatorResolved) return;
            if (!msgDescTextMethods.isEmpty()) {
                msgDescLocatorResolved = true;
                saveCache();
                return;
            }
            // 跨版本通用：微信消息描述文本方法名稳定为 "l"（各版本 xN0.q/r.l），用 "string" 字符串缩小范围后按签名过滤
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStringsAndName("l", "string"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isMsgDescTextMethod(method)) continue;
                    KavaReflector.accessible(method);
                    msgDescTextMethods.add(method);
                } catch (Throwable ignored) {}
            }
            if (!msgDescTextMethods.isEmpty()) {
                DexFinderLog.detail(VERBOSE, "消息描述文本兜底方法: " + msgDescTextMethods.size() + " 个");
            }
            msgDescLocatorResolved = true;
            saveCache();
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveMsgDescTextApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolveAppMsgParseMethod(Class<?> appMsgClass) {
        if (appMsgClass == null) return;
        if (DexFinderPredicates.isAppMsgParseMethod(appMsgParseMethod, appMsgClass)) return;
        try {
            for (Method method : KavaReflector.declaredMethods(appMsgClass)) {
                if (!DexFinderPredicates.isAppMsgParseMethod(method, appMsgClass)) continue;
                KavaReflector.accessible(method);
                appMsgParseMethod = method;
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    private void resolveSendFileAttachHelpers(Class<?> clazz) {
        if (clazz == null) return;
        try {
            if (sendFileAttachDirMethod == null) {
                for (Method method : KavaReflector.declaredMethods(clazz)) {
                    if (!DexFinderPredicates.isStaticNoArgStringMethod(method)) continue;
                    KavaReflector.accessible(method);
                    if (looksLikeAttachDir(method)) {
                        sendFileAttachDirMethod = method;
                        break;
                    }
                }
            }
            if (sendFileAttachPathMethod == null) {
                for (Method method : KavaReflector.declaredMethods(clazz)) {
                    if (!DexFinderPredicates.isSendFileAttachPathMethod(method)) continue;
                    KavaReflector.accessible(method);
                    sendFileAttachPathMethod = method;
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private boolean looksLikeAttachDir(Method method) {
        try {
            Object value = KavaReflector.invoke(method, null);
            if (!(value instanceof String)) return false;
            String path = ((String) value).toLowerCase();
            return path.contains("attachment") || path.contains("appattach") || path.contains("app_attach");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public void resolveSendVideoApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (sendVideoMethod != null) return;

            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("send vedio args error"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isSendVideoMethod(method)) continue;
                    KavaReflector.accessible(method);
                    sendVideoMethod = method;
                    break;
                } catch (Throwable ignored) {}
            }
            if (sendVideoMethod == null) {
                // 8.0.80 已无 "send vedio args error" 锚点；lt5.d5#Wj 是视频发送入口。
                Class<?> known = KavaReflector.loadClass("lt5.d5", classLoader);
                if (known != null) {
                    for (Method method : KavaReflector.declaredMethods(known)) {
                        if (!"Wj".equals(method.getName()) || !DexFinderPredicates.isSendVideoMethod(method)) continue;
                        sendVideoMethod = KavaReflector.accessible(method);
                        break;
                    }
                }
            }

            DexFinderLog.detail(VERBOSE, "视频发送方法: " + DexFinderLog.methodName(sendVideoMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendVideoApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveSendVideoTaskApi() {
        if (ensureSnapshotLoaded() && sendVideoTaskClass != null) return;
        try {
            if (sendVideoTaskClass != null) return;
            sendVideoTaskClass = DexFinderCandidates.findByStrings(dexKit, classLoader, 
                    "MicroMsg.MsgRetransmitUI",
                    "CopyVideoTask ori[%s] status[%d] new[%s]");
            DexFinderLog.detail(VERBOSE, "视频静默Task: "
                    + (sendVideoTaskClass != null ? sendVideoTaskClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendVideoTaskApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveVideoPathApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (!DexFinderPredicates.isVideoPathMethod(videoPathMethod)) {
                videoPathMethod = null;
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings(
                                "MicroMsg.C2CVideoPathFeatureService",
                                "success restore file, from ",
                                ".mp4"));
                if (methods.isEmpty()) {
                    methods = dexKit.findMethod(
                            DexFinderMatchers.methodUsingStrings(
                                    "MicroMsg.VideoInfoStorage",
                                    "success restore file, from ",
                                    ".mp4"));
                }
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isVideoPathMethod(method)) continue;
                        videoPathMethod = KavaReflector.accessible(method);
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            Class<?> owner = videoPathMethod != null ? videoPathMethod.getDeclaringClass() : null;
            if (videoPathMethod != null && !KavaReflector.isStatic(videoPathMethod)) {
                if (!DexFinderPredicates.isVideoPathOwnerGetter(videoPathOwnerGetterMethod, owner)) {
                    videoPathOwnerGetterMethod = findVideoPathOwnerGetter(owner);
                }
            } else {
                videoPathOwnerGetterMethod = null;
            }
            DexFinderLog.detail(VERBOSE, "视频消息路径API: path=" + DexFinderLog.methodName(videoPathMethod)
                    + " owner=" + DexFinderLog.methodName(videoPathOwnerGetterMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveVideoPathApi 失败: " + e.getMessage(), e);
        }
    }

    private Method findVideoPathOwnerGetter(Class<?> owner) {
        if (owner == null) return null;
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.paramCount(0);
            mm.returnType(owner.getName());
            fm.matcher(mm);
            for (MethodData methodData : dexKit.findMethod(fm)) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isVideoPathOwnerGetter(method, owner)) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public void resolveVideoInfoApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isVideoInfoByFileNameMethod(videoInfoByFileNameMethod, videoInfoClass)) return;
            videoInfoByFileNameMethod = null;

            videoInfoClass = DexFinderCandidates.findByStrings(dexKit, classLoader, "VideoInfo{fileName='");
            if (videoInfoClass == null) return;

            FindMethod find = new FindMethod();
            MethodMatcher matcher = new MethodMatcher();
            matcher.paramTypes(String.class);
            matcher.returnType(videoInfoClass.getName());
            find.matcher(matcher);

            List<Method> candidates = new ArrayList<>();
            for (MethodData data : dexKit.findMethod(find)) {
                try {
                    Method method = data.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isVideoInfoByFileNameMethod(method, videoInfoClass)) continue;
                    if (!DexFinderPredicates.samePackage(method.getDeclaringClass(), videoInfoClass)) continue;
                    Method accessible = KavaReflector.accessible(method);
                    if (!candidates.contains(accessible)) candidates.add(accessible);
                } catch (Throwable ignored) {}
            }
            if (candidates.size() == 1) {
                videoInfoByFileNameMethod = candidates.get(0);
            }
            DexFinderLog.detail(VERBOSE, "视频信息查询API: " + DexFinderLog.methodName(videoInfoByFileNameMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveVideoInfoApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveSendVoiceApi() {
        boolean loaded = ensureSnapshotLoaded();
        if (loaded
                && voiceStartRecordMethod != null
                && voiceFullPathMethod != null
                && voiceFinishRecordMethod != null
                && voiceUploadClass != null) return;
        try {
            if (voiceStartRecordMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("startRecord insert voicestg success"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isVoiceStartRecordMethod(method)) continue;
                        KavaReflector.accessible(method);
                        voiceStartRecordMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (voiceFullPathMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("getAmrFullPath cost:"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isVoiceFullPathMethod(method)) continue;
                        KavaReflector.accessible(method);
                        voiceFullPathMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (voiceMessagePathMethod == null && !voiceMessagePathLookupComplete) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("[f11]getVoiceFullPath, businessType: "));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isVoiceMessagePathMethod(method)) continue;
                        voiceMessagePathMethod = KavaReflector.accessible(method);
                        break;
                    } catch (Throwable ignored) {}
                }
                voiceMessagePathLookupComplete = methods.isEmpty() || voiceMessagePathMethod != null;
            }

            if (voiceFinishRecordMethod == null && voiceStartRecordMethod != null) {
                Class<?> owner = voiceStartRecordMethod.getDeclaringClass();
                for (Method method : KavaReflector.declaredMethods(owner)) {
                    if (!DexFinderPredicates.isVoiceFinishRecordMethod(method)) continue;
                    KavaReflector.accessible(method);
                    voiceFinishRecordMethod = method;
                    break;
                }
            }

            if (voiceInfoQueryMethod == null) {
                voiceInfoQueryMethod = findVoiceInfoQueryMethod();
            }

            if (voiceUploadClass == null || (voiceUploadCtor == null && voiceUploadCdnCtor == null)) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("/cgi-bin/micromsg-bin/uploadvoice"));
                for (MethodData methodData : methods) {
                    try {
                        Class<?> clazz = KavaReflector.loadClass(methodData.getClassName(), classLoader);
                        Constructor<?> ctor = DexFinderCtors.findByExactTypes(clazz, String.class, int.class);
                        Constructor<?> cdnCtor = DexFinderCtors.findByExactTypes(clazz, String.class, boolean.class);
                        if (ctor == null && cdnCtor == null) continue;
                        voiceUploadClass = clazz;
                        voiceUploadCtor = ctor;
                        voiceUploadCdnCtor = cdnCtor;
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            if (voiceUploadClass != null && voiceUploadCdnCtor == null) {
                voiceUploadCdnCtor = DexFinderCtors.findByExactTypes(voiceUploadClass, String.class, boolean.class);
            }

            resolveVoicePlaybackApi();

            DexFinderLog.detail(VERBOSE, "语音发送API: start=" + DexFinderLog.methodName(voiceStartRecordMethod)
                    + " path=" + DexFinderLog.methodName(voiceFullPathMethod)
                    + " messagePath=" + DexFinderLog.methodName(voiceMessagePathMethod)
                    + " finish=" + DexFinderLog.methodName(voiceFinishRecordMethod)
                    + " info=" + DexFinderLog.methodName(voiceInfoQueryMethod)
                    + " upload=" + (voiceUploadClass != null ? voiceUploadClass.getName() : "null")
                    + " cdnCtor=" + (voiceUploadCdnCtor != null));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendVoiceApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolveVoicePlaybackApi() {
        if (!DexFinderPredicates.isVoicePlaybackStartMethod(voicePlaybackStartMethod)) {
            voicePlaybackStartMethod = findVoicePlaybackMethod(
                    null,
                    "start file name:[%s] speakerOn:[%b], isFullPath: %s, type: %s, userType: %s",
                    boolean.class,
                    String.class, boolean.class, boolean.class, int.class);
        }
        Class<?> owner = voicePlaybackStartMethod != null
                ? voicePlaybackStartMethod.getDeclaringClass()
                : null;
        if (owner == null) {
            voicePlaybackPauseMethod = null;
            voicePlaybackResumeMethod = null;
            voicePlaybackStopMethod = null;
            return;
        }
        if (!DexFinderPredicates.isExactInstanceMethod(voicePlaybackPauseMethod, owner, boolean.class, boolean.class)) {
            voicePlaybackPauseMethod = findVoicePlaybackMethod(
                    owner, "pause ret:%s", boolean.class, boolean.class);
        }
        if (!DexFinderPredicates.isExactInstanceMethod(voicePlaybackResumeMethod, owner, boolean.class)) {
            voicePlaybackResumeMethod = findVoicePlaybackMethod(
                    owner, "resumePlaying set mute false", boolean.class);
        }
        if (!DexFinderPredicates.isExactInstanceMethod(voicePlaybackStopMethod, owner, void.class, boolean.class)) {
            voicePlaybackStopMethod = findVoicePlaybackMethod(
                    owner, "stop player failed cause player is null %s", void.class, boolean.class);
        }
        DexFinderLog.detail(VERBOSE, "语音播放API: start=" + DexFinderLog.methodName(voicePlaybackStartMethod)
                + " pause=" + DexFinderLog.methodName(voicePlaybackPauseMethod)
                + " resume=" + DexFinderLog.methodName(voicePlaybackResumeMethod)
                + " stop=" + DexFinderLog.methodName(voicePlaybackStopMethod));
    }

    private Method findVoicePlaybackMethod(Class<?> owner,
                                           String anchor,
                                           Class<?> returnType,
                                           Class<?>... parameterTypes) {
        try {
            for (MethodData data : dexKit.findMethod(DexFinderMatchers.methodUsingStrings(anchor))) {
                try {
                    Method method = data.getMethodInstance(classLoader);
                    Class<?> expectedOwner = owner != null ? owner : method.getDeclaringClass();
                    if (!DexFinderPredicates.isExactInstanceMethod(method, expectedOwner, returnType, parameterTypes)) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Method findVoiceInfoQueryMethod() {
        List<Method> wrappers = new ArrayList<>();
        try {
            FindMethod find = new FindMethod();
            MethodMatcher matcher = new MethodMatcher();
            matcher.paramTypes(String.class);
            matcher.addUsingString("voiceinfo WHERE FileName= ?", StringMatchType.Contains, false);
            find.matcher(matcher);
            for (MethodData data : dexKit.findMethod(find)) {
                Method storageMethod;
                try {
                    storageMethod = data.getMethodInstance(classLoader);
                } catch (Throwable ignored) {
                    continue;
                }
                if (!DexFinderPredicates.isVoiceInfoStorageQueryMethod(storageMethod)) continue;
                for (MethodData callerData : data.getCallers()) {
                    try {
                        Method caller = callerData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isVoiceInfoQueryMethod(caller, storageMethod.getReturnType())) continue;
                        KavaReflector.accessible(caller);
                        if (!wrappers.contains(caller)) wrappers.add(caller);
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
        return wrappers.size() == 1 ? wrappers.get(0) : null;
    }

    public void resolveSendEmojiApi() {
        resolveSendEmojiApi(false);
    }

    public void resolveSendEmojiApi(boolean force) {
        // 命中旧快照时默认跳过；缓存修复必须用 force=true 真正重跑。
        if (!force && ensureSnapshotLoaded()) return;
        try {
            if (emojiSendMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("NetSceneUploadEmoji: msgId = %s, md5 %s, len %s"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isEmojiSendMethod(method)) continue;
                        KavaReflector.accessible(method);
                        emojiSendMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiSendMethod == null) {
                // 8.0.80 的发送入口在 com.tencent.mm.feature.emoji.b0，
                // 字符串查询失效时直接按方法形状兜底。
                Class<?> emojiSender = KavaReflector.loadClass(
                        "com.tencent.mm.feature.emoji.b0", classLoader);
                if (emojiSender != null) {
                    for (Method method : KavaReflector.declaredMethods(emojiSender)) {
                        if (!DexFinderPredicates.isEmojiSendMethod(method)) continue;
                        emojiSendMethod = KavaReflector.accessible(method);
                        break;
                    }
                }
            }

            if (emojiManagerSendMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("sendEmoji: context is null",
                                "sendEmoji: emoji not found, imgPath %s"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isEmojiManagerSendMethod(method)) continue;
                        KavaReflector.accessible(method);
                        emojiManagerSendMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiGetByMd5Method == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("getEmojiByMd5"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!isEmojiGetByMd5Method(method)) continue;
                        KavaReflector.accessible(method);
                        emojiGetByMd5Method = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiCreateInfoMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("createEmojiInfo"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isEmojiCreateInfoMethod(method)) continue;
                        KavaReflector.accessible(method);
                        emojiCreateInfoMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiUpdateInfoMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("updateEmojiInfo"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isEmojiUpdateInfoMethod(method)) continue;
                        KavaReflector.accessible(method);
                        emojiUpdateInfoMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiAccPathMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("getAccPath"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isNoArgStringMethod(method)) continue;
                        KavaReflector.accessible(method);
                        emojiAccPathMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiCheckGifMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("checkGifFile"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isStringBooleanMethod(method)) continue;
                        KavaReflector.accessible(method);
                        emojiCheckGifMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiFilePathMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("[cpan] get icon path failed. productid and md5 are null."));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isEmojiFilePathMethod(method)) continue;
                        KavaReflector.accessible(method);
                        emojiFilePathMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (emojiDecodeDataMethod == null || emojiDecodeManagerGetterMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings(
                                "MicroMsg.emoji.EmojiFileEncryptMgr",
                                "decode emoji file failed. path is no exist :%s "));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isEmojiDecodeDataMethod(method)) continue;
                        Method getter = DexFinderPredicates.findEmojiDecodeManagerGetter(method.getDeclaringClass());
                        if (getter == null) continue;
                        emojiDecodeDataMethod = KavaReflector.accessible(method);
                        emojiDecodeManagerGetterMethod = KavaReflector.accessible(getter);
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            h.Hchat.utils.HLog.i(TAG + " 表情发送方法: " + DexFinderLog.methodName(emojiSendMethod));
            DexFinderLog.detail(VERBOSE, "表情发送API: send=" + DexFinderLog.methodName(emojiSendMethod)
                    + " managerSend=" + DexFinderLog.methodName(emojiManagerSendMethod)
                    + " getByMd5=" + DexFinderLog.methodName(emojiGetByMd5Method)
                    + " create=" + DexFinderLog.methodName(emojiCreateInfoMethod)
                    + " accPath=" + DexFinderLog.methodName(emojiAccPathMethod)
                    + " decode=" + DexFinderLog.methodName(emojiDecodeDataMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendEmojiApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveFavoriteApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            resolveFavoriteItemApi();
            resolveFavoriteListApi();
            resolveFavoriteSendApi();
            DexFinderLog.detail(VERBOSE, "收藏API: item="
                    + (favoriteItemClass != null ? favoriteItemClass.getName() : "null")
                    + " convert=" + DexFinderLog.methodName(favoriteItemConvertFromCursorMethod)
                    + " list=" + DexFinderLog.methodName(favoriteListMethod)
                    + " send=" + DexFinderLog.methodName(favoriteSendMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveFavoriteApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolveFavoriteListApi() {
        try {
            if (favoriteServiceClass != null
                    && DexFinderPredicates.isFavoriteServiceResolverMethod(favoriteServiceResolverMethod)
                    && DexFinderPredicates.isFavoriteStorageGetterMethod(favoriteStorageGetterMethod)
                    && DexFinderPredicates.isFavoriteListMethod(favoriteListMethod)
                    && DexFinderPredicates.isFavoriteListNextMethod(favoriteListNextMethod)
                    && DexFinderPredicates.isFavoriteListCursorMethod(favoriteListCursorMethod)
                    && DexFinderPredicates.isFavoriteGetMethod(favoriteItemClass, favoriteGetMethod)) return;

            favoriteServiceClass = null;
            favoriteServiceResolverMethod = null;
            favoriteStorageGetterMethod = null;
            favoriteListMethod = null;
            favoriteListNextMethod = null;
            favoriteListCursorMethod = null;
            favoriteGetMethod = null;
            Method cursor = findFavoriteListCursorMethod();
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings(
                            "getItemList error, getFavItemInfoStorage null.",
                            "MicroMsg.Fav.FavApiLogic"));
            for (MethodData methodData : methods) {
                Method resolver = null;
                Method getter = null;
                Method list = null;
                Method next = null;
                Class<?> service = null;
                for (MethodData invokeData : methodData.getInvokes()) {
                    Method invoked;
                    try {
                        invoked = invokeData.getMethodInstance(classLoader);
                    } catch (Throwable ignored) {
                        continue;
                    }
                    if (DexFinderPredicates.isFavoriteServiceResolverMethod(invoked)) resolver = invoked;
                    if (DexFinderPredicates.isFavoriteListMethod(invoked)) list = invoked;
                    if (DexFinderPredicates.isFavoriteListNextMethod(invoked)) next = invoked;
                }
                if (list != null) {
                    for (MethodData invokeData : methodData.getInvokes()) {
                        Method invoked;
                        try {
                            invoked = invokeData.getMethodInstance(classLoader);
                        } catch (Throwable ignored) {
                            continue;
                        }
                        if (!DexFinderPredicates.isFavoriteStorageGetterMethod(invoked)) continue;
                        if (invoked.getReturnType() != list.getDeclaringClass()) continue;
                        getter = invoked;
                        service = invoked.getDeclaringClass();
                        break;
                    }
                }
                if (resolver == null || getter == null || list == null || next == null
                        || cursor == null || service == null) continue;
                KavaReflector.accessible(resolver);
                KavaReflector.accessible(getter);
                KavaReflector.accessible(list);
                KavaReflector.accessible(next);
                favoriteServiceClass = service;
                favoriteServiceResolverMethod = resolver;
                favoriteStorageGetterMethod = getter;
                favoriteListMethod = list;
                favoriteListNextMethod = next;
                favoriteListCursorMethod = cursor;
                favoriteGetMethod = findFavoriteGetMethod(list.getDeclaringClass());
                if (favoriteGetMethod == null) continue;
                KavaReflector.accessible(favoriteGetMethod);
                return;
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveFavoriteListApi 失败: " + e.getMessage(), e);
        }
    }

    private Method findFavoriteListCursorMethod() {
        List<MethodData> methods = dexKit.findMethod(
                DexFinderMatchers.methodUsingStrings("tryStartBatchGet..."));
        for (MethodData methodData : methods) {
            try {
                Method method = methodData.getMethodInstance(classLoader);
                if (!DexFinderPredicates.isFavoriteListCursorMethod(method)) continue;
                KavaReflector.accessible(method);
                return method;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private Class<?> findSendImageAppInfoClassFromCrossParams() {
        if (sendImageCrossParamsClass == null) return null;
        List<Class<?>> indexedCandidates = new ArrayList<>();
        for (Field field : KavaReflector.declaredFields(sendImageCrossParamsClass)) {
            Class<?> type = field.getType();
            if (type == null
                    || type.isPrimitive()
                    || type == String.class
                    || type == Object.class
                    || type.getName().startsWith("java.")) {
                continue;
            }
            if (hasDirectImageAppInfoFields(type)) return type;
            if (isSendImageAppInfoClass(type)) indexedCandidates.add(type);
        }
        return indexedCandidates.isEmpty() ? null : indexedCandidates.get(0);
    }

    private Method findFavoriteGetMethod(Class<?> storageClass) {
        if (storageClass == null || favoriteItemClass == null) return null;
        for (Method method : KavaReflector.declaredMethods(storageClass)) {
            if (!DexFinderPredicates.isFavoriteGetMethod(favoriteItemClass, method)) continue;
            return method;
        }
        return null;
    }

    private void resolveFavoriteItemApi() {
        try {
            if (DexFinderPredicates.isFavoriteItemClass(favoriteItemClass)) {
                favoriteItemConvertFromCursorMethod = DexFinderPredicates.findFavoriteItemConvertFromCursorMethod(favoriteItemClass);
                if (favoriteItemConvertFromCursorMethod != null) return;
            }

            favoriteItemClass = null;
            favoriteItemConvertFromCursorMethod = null;

            List<ClassData> classes = dexKit.findClass(DexFinderMatchers.classUsingStrings("FavItemInfo"));
            for (ClassData classData : classes) {
                Class<?> clazz = KavaReflector.loadClass(classData.getName(), classLoader);
                if (!DexFinderPredicates.isFavoriteItemClass(clazz)) continue;
                favoriteItemClass = clazz;
                favoriteItemConvertFromCursorMethod = DexFinderPredicates.findFavoriteItemConvertFromCursorMethod(clazz);
                if (favoriteItemConvertFromCursorMethod != null) return;
            }

            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("sendFavMsg: processing favId=%d, favType=%d, dataListSize=%d"));
            for (MethodData methodData : methods) {
                Class<?> clazz = favoriteItemClassFromUsingFields(methodData);
                if (!DexFinderPredicates.isFavoriteItemClass(clazz)) continue;
                favoriteItemClass = clazz;
                favoriteItemConvertFromCursorMethod = DexFinderPredicates.findFavoriteItemConvertFromCursorMethod(clazz);
                if (favoriteItemConvertFromCursorMethod != null) return;
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveFavoriteItemApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolveFavoriteSendApi() {
        try {
            Method cached = findFavoriteSendDispatchMethod(favoriteSendMethod);
            if (cached != null) {
                favoriteSendMethod = cached;
                return;
            }

            favoriteSendMethod = null;
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings(
                            "want to send fav msg, but context is null",
                            "want to send fav msg, but info is null"));
            for (MethodData methodData : methods) {
                Method anchor = methodData.getMethodInstance(classLoader);
                Method dispatch = findFavoriteSendDispatchMethod(anchor);
                if (dispatch == null) continue;
                favoriteSendMethod = dispatch;
                return;
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveFavoriteSendApi 失败: " + e.getMessage(), e);
        }
    }

    private Method findFavoriteSendDispatchMethod(Method anchor) {
        if (anchor == null) return null;
        if (DexFinderPredicates.isFavoriteSendMethod(favoriteItemClass, anchor)) return KavaReflector.accessible(anchor);
        for (Method method : KavaReflector.declaredMethods(anchor.getDeclaringClass())) {
            if (!DexFinderPredicates.isFavoriteSendMethod(favoriteItemClass, method)) continue;
            return KavaReflector.accessible(method);
        }
        return null;
    }

    private Class<?> favoriteItemClassFromUsingFields(MethodData methodData) {
        if (methodData == null) return null;
        try {
            for (UsingFieldData usingFieldData : methodData.getUsingFields()) {
                FieldData fieldData = usingFieldData.getField();
                if (fieldData == null) continue;
                if (!"field_favProto".equals(fieldData.getFieldName())) continue;
                Class<?> clazz = KavaReflector.loadClass(fieldData.getClassName(), classLoader);
                if (DexFinderPredicates.isFavoriteItemClass(clazz)) return clazz;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public void resolveTransferOperationApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (isTransferOperationClass(transferOperationClass)) return;

            try {
                Class<?> direct = KavaReflector.loadClass(
                        "com.tencent.mm.plugin.remittance.model.n0", classLoader);
                if (isTransferOperationClass(direct)) {
                    transferOperationClass = direct;
                    DexFinderLog.detail(VERBOSE, "转账操作类: " + transferOperationClass.getName());
                    return;
                }
            } catch (Throwable ignored) {}

            List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("Micromsg.NetSceneTenpayRemittanceConfirm",
                            "recv_account_type"));
            for (ClassData cd : classes) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (!isTransferOperationClass(cl)) continue;
                    transferOperationClass = cl;
                    break;
                } catch (Throwable ignored) {}
            }

            if (transferOperationClass == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("/cgi-bin/mmpay-bin/transferoperation"));
                for (MethodData methodData : methods) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(methodData.getClassName(), classLoader);
                        if (!isTransferOperationClass(cl)) continue;
                        transferOperationClass = cl;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            DexFinderLog.detail(VERBOSE, "转账操作类: "
                    + (transferOperationClass != null ? transferOperationClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveTransferOperationApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveTransferQueryApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isTransferQueryClass(transferQueryClass)
                    && DexFinderPredicates.isTransferQueryResponseMethod(transferQueryResponseMethod, transferQueryClass)) return;

            List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("Micromsg.NetSceneTenpayRemittanceQuery",
                            "recv_account_info", "recv_channel"));
            for (ClassData cd : classes) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    Method response = DexFinderPredicates.findTransferQueryResponseMethod(cl);
                    if (!DexFinderPredicates.isTransferQueryClass(cl) || response == null) continue;
                    transferQueryClass = cl;
                    transferQueryResponseMethod = response;
                    break;
                } catch (Throwable ignored) {}
            }
            DexFinderLog.detail(VERBOSE, "转账查询类: "
                    + (transferQueryClass != null ? transferQueryClass.getName() : "null")
                    + " response=" + DexFinderLog.methodName(transferQueryResponseMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveTransferQueryApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveVerifyUserApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isVerifyUserClass(verifyUserClass)) return;

            List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("/cgi-bin/micromsg-bin/verifyuser",
                            "MicroMsg.NetSceneVerifyUser.dkverify"));
            for (ClassData cd : classes) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (!DexFinderPredicates.isVerifyUserClass(cl)) continue;
                    verifyUserClass = cl;
                    break;
                } catch (Throwable ignored) {}
            }

            if (verifyUserClass == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("/cgi-bin/micromsg-bin/verifyuser"));
                for (MethodData methodData : methods) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(methodData.getClassName(), classLoader);
                        if (!DexFinderPredicates.isVerifyUserClass(cl)) continue;
                        verifyUserClass = cl;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            DexFinderLog.detail(VERBOSE, "好友申请验证类: "
                    + (verifyUserClass != null ? verifyUserClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveVerifyUserApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveContactCardApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isContactCardXmlMethod(contactCardXmlMethod)) return;

            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("MicroMsg.SendContactCardHelper", "getBizNameCardString"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isContactCardXmlMethod(method)) continue;
                    contactCardXmlMethod = KavaReflector.accessible(method);
                    break;
                } catch (Throwable ignored) {}
            }

            if (contactCardXmlMethod == null) {
                methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings("bigheadimgurl", "smallheadimgurl"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isContactCardXmlMethod(method)) continue;
                        contactCardXmlMethod = KavaReflector.accessible(method);
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            DexFinderLog.detail(VERBOSE, "名片XML方法: " + DexFinderLog.methodName(contactCardXmlMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveContactCardApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolvePatMessageApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (!DexFinderPredicates.isPatDisplayTemplateMethod(patDisplayTemplateMethod)) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("MicroMsg.PluginPatMsg",
                                "parseDisplayTemplate realtime templateStr:%s"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isPatDisplayTemplateMethod(method)) continue;
                        KavaReflector.accessible(method);
                        patDisplayTemplateMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            resolvePatSendApi();
            DexFinderLog.detail(VERBOSE, "拍一拍API: template=" + DexFinderLog.methodName(patDisplayTemplateMethod)
                    + " extension=" + (patExtensionClass != null ? patExtensionClass.getName() : "null")
                    + " create=" + DexFinderLog.methodName(patCreatePairMethod)
                    + " suffix=" + DexFinderLog.methodName(patSuffixMethod)
                    + " scene=" + (sendPatSceneClass != null ? sendPatSceneClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolvePatMessageApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolvePatSendApi() {
        if (sendPatSceneCtor == null) {
            sendPatSceneCtor = findSendPatSceneCtor(sendPatSceneClass);
        }
        if (DexFinderPredicates.isPatCreatePairMethod(patCreatePairMethod)
                && DexFinderPredicates.isPatSuffixMethod(patSuffixMethod)
                && sendPatSceneCtor != null) {
            return;
        }
        resolvePatExtensionApi();
        resolveSendPatSceneApi();
    }

    private void resolvePatExtensionApi() {
        try {
            if (DexFinderPredicates.isPatCreatePairMethod(patCreatePairMethod)
                    && DexFinderPredicates.isPatSuffixMethod(patSuffixMethod)
                    && patExtensionClass != null) {
                return;
            }
            if (!DexFinderPredicates.isPatCreatePairMethod(patCreatePairMethod)) {
                patCreatePairMethod = findPatCreatePairMethodByStrings(
                        "MicroMsg.PatMsgExtension", "insert pat msg %d %s %s");
                if (patCreatePairMethod == null) {
                    patCreatePairMethod = findPatCreatePairMethodByStrings("insert pat msg %d %s %s");
                }
            }
            if (!DexFinderPredicates.isPatSuffixMethod(patSuffixMethod)) {
                patSuffixMethod = findPatSuffixMethodByStrings(
                        "MicroMsg.PatMsgExtension", "pattedUser %s, suffix %s");
                if (patSuffixMethod == null) {
                    patSuffixMethod = findPatSuffixMethodByStrings("pattedUser %s, suffix %s");
                }
            }
            if (!DexFinderPredicates.isPatCanSendMethod(patCanSendMethod)) {
                patCanSendMethod = findPatCanSendMethodByStrings(
                        "MicroMsg.PatMsgExtension", "cannot pat, talker %s");
                if (patCanSendMethod == null) {
                    patCanSendMethod = findPatCanSendMethodByStrings("cannot pat, talker %s");
                }
            }
            if (patCreatePairMethod != null && patSuffixMethod != null
                    && patCreatePairMethod.getDeclaringClass() == patSuffixMethod.getDeclaringClass()) {
                patExtensionClass = patCreatePairMethod.getDeclaringClass();
                if (!DexFinderPredicates.isPatCanSendMethod(patCanSendMethod)) {
                    patCanSendMethod = findPatCanSendMethod(patExtensionClass);
                }
                return;
            }
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"MicroMsg.PatMsgExtension", "insert pat msg %d %s %s"},
                            {"MicroMsg.PatMsgExtension", "pattedUser %s, suffix %s"},
                            {"insert pat msg %d %s %s"},
                            {"pattedUser %s, suffix %s"}
                    });
            for (Class<?> candidate : candidates) {
                Method createMethod = findPatCreatePairMethod(candidate);
                Method suffixMethod = findPatSuffixMethod(candidate);
                if (createMethod == null || suffixMethod == null) continue;
                patExtensionClass = candidate;
                patCreatePairMethod = createMethod;
                patSuffixMethod = suffixMethod;
                patCanSendMethod = findPatCanSendMethod(candidate);
                break;
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolvePatExtensionApi 失败: " + e.getMessage(), e);
        }
    }

    private Method findPatCreatePairMethodByStrings(String... strings) {
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(strings));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isPatCreatePairMethod(method)) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Method findPatSuffixMethodByStrings(String... strings) {
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(strings));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isPatSuffixMethod(method)) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Method findPatCanSendMethodByStrings(String... strings) {
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(strings));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isPatCanSendMethod(method)) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void resolveSendPatSceneApi() {
        try {
            if (sendPatSceneCtor == null) {
                sendPatSceneCtor = findSendPatSceneCtor(sendPatSceneClass);
            }
            if (sendPatSceneCtor != null) return;
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/sendpat"},
                            {"MicroMsg.NetSceneSendPat"},
                            {"sendpat"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/sendpat"},
                            {"MicroMsg.NetSceneSendPat"}
                    });
            for (Class<?> candidate : candidates) {
                if (!isSendPatSceneClass(candidate)) continue;
                sendPatSceneClass = candidate;
                sendPatSceneCtor = findSendPatSceneCtor(candidate);
                break;
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSendPatSceneApi 失败: " + e.getMessage(), e);
        }
    }

    // ============ 数据库/联系人公共 API ============
    public void resolveDatabaseApi() {
        // 缓存里 sqliteWrapper 为空时不能当作"已解析"，否则永不再解析（8.0.80 实测踩过）。
        if (ensureSnapshotLoaded() && sqliteDbWrapperClass != null) {
            h.Hchat.utils.HLog.d(TAG + " 命中缓存快照，跳过解析: sqlite="
                    + sqliteDbWrapperClass.getName());
            return;
        }
        resolveDatabaseApiInternal();
    }

    private void resolveDatabaseApiInternal() {
        try {
            if (coreStorageGetter != null && sqliteDbWrapperClass != null && configStorageClass != null) return;

            mmKernelClass = DexFinderCandidates.findByStrings(dexKit, classLoader, 
                    "MicroMsg.MMKernel",
                    "Kernel not null, has initialized.");

            List<MethodData> storageMethods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("mCoreStorage not initialized!"));
            for (MethodData methodData : storageMethods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (method.getParameterTypes().length != 0) continue;
                    if (method.getReturnType() == void.class) continue;
                    KavaReflector.accessible(method);
                    coreStorageGetter = method;
                    coreStorageClass = method.getReturnType();
                    break;
                } catch (Throwable ignored) {}
            }

            if (coreStorageClass == null) {
                coreStorageClass = DexFinderCandidates.findByStrings(dexKit, classLoader, 
                        "MMKernel.CoreStorage",
                        "CheckData path[%s] blocksize:%s blockcount:%s availcount:%s");
            }

            configStorageClass = DexFinderCandidates.findByStrings(dexKit, classLoader, 
                    "MicroMsg.ConfigStorage",
                    "shouldProcessEvent db is close :%s");

            sqliteDbWrapperClass = DexFinderCandidates.findByStrings(dexKit, classLoader, 
                    "MicroMsg.SqliteDB",
                    "sql is null ");
            if (sqliteDbWrapperClass == null) {
                // 双锚点未命中时退回单锚点，再用变更方法签名筛选，避免新版微信把两条日志拆到不同类。
                sqliteDbWrapperClass = findSqliteWrapperBySingleAnchor();
            }
            h.Hchat.utils.HLog.i(TAG + " 数据库API解析: sqlite="
                    + (sqliteDbWrapperClass != null ? sqliteDbWrapperClass.getName() : "null"));

            DexFinderLog.detail(VERBOSE, "数据库API: kernel="
                    + (mmKernelClass != null ? mmKernelClass.getName() : "null")
                    + " storageGetter=" + (coreStorageGetter != null ? coreStorageGetter.getName() : "null")
                    + " coreStorage=" + (coreStorageClass != null ? coreStorageClass.getName() : "null")
                    + " config=" + (configStorageClass != null ? configStorageClass.getName() : "null")
                    + " sqlite=" + (sqliteDbWrapperClass != null ? sqliteDbWrapperClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveDatabaseApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveConversationDeleteApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isConversationDeleteMethod(conversationDeleteMethod)) return;
            conversationDeleteMethod = null;

            List<Method> candidates = new ArrayList<>();
            FindMethod find = new FindMethod();
            MethodMatcher matcher = new MethodMatcher();
            matcher.usingEqStrings("delChatContact username:%s  stack:%s");
            find.matcher(matcher);
            for (MethodData methodData : dexKit.findMethod(find)) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isConversationDeleteMethod(method) || candidates.contains(method)) continue;
                    KavaReflector.accessible(method);
                    candidates.add(method);
                } catch (Throwable ignored) {}
            }
            if (candidates.size() == 1) {
                conversationDeleteMethod = candidates.get(0);
                DexFinderLog.detail(VERBOSE, "原生会话删除API: " + DexFinderLog.methodName(conversationDeleteMethod));
            } else {
                h.Hchat.utils.HLog.e(TAG + " 原生会话删除API定位失败: candidates="
                        + candidates.size() + " key=" + DexRuntimeKey.shortKey(runtimeCacheKey));
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveConversationDeleteApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveMessageClearApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (DexFinderPredicates.isMessageClearByTalkerMethod(messageClearByTalkerMethod, messageClearBatchMethod)) {
                return;
            }
            messageClearByTalkerMethod = null;
            messageClearBatchMethod = null;

            List<Method> batchCandidates = new ArrayList<>();
            FindMethod find = new FindMethod();
            MethodMatcher matcher = new MethodMatcher();
            matcher.usingEqStrings(
                    "MicroMsg.MsgInfoStorageLogic",
                    "summerdel deleteMsgByTalker[%s] stack[%s]",
                    "summerdel deleteMsgByTalker is null or empty",
                    "AsyncDeleteMessageStage1");
            find.matcher(matcher);
            for (MethodData methodData : dexKit.findMethod(find)) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isMessageClearBatchMethod(method) || batchCandidates.contains(method)) continue;
                    KavaReflector.accessible(method);
                    batchCandidates.add(method);
                } catch (Throwable ignored) {}
            }
            Method batch = batchCandidates.size() == 1 ? batchCandidates.get(0) : null;
            if (batch != null) {
                Class<?> callbackType = batch.getParameterTypes()[1];
                List<Method> singleCandidates = new ArrayList<>();
                for (Method method : KavaReflector.declaredMethods(batch.getDeclaringClass())) {
                    if (!DexFinderPredicates.isMessageClearByTalkerMethod(method, batch)) continue;
                    if (method.getParameterTypes()[1] != callbackType) continue;
                    KavaReflector.accessible(method);
                    singleCandidates.add(method);
                }
                if (singleCandidates.size() == 1) {
                    messageClearBatchMethod = batch;
                    messageClearByTalkerMethod = singleCandidates.get(0);
                    DexFinderLog.detail(VERBOSE, "原生消息清理API: single=" + DexFinderLog.methodName(messageClearByTalkerMethod)
                            + " batch=" + DexFinderLog.methodName(messageClearBatchMethod));
                    return;
                }
                h.Hchat.utils.HLog.e(TAG + " 原生单会话消息清理API定位失败: candidates="
                        + singleCandidates.size() + " key=" + DexRuntimeKey.shortKey(runtimeCacheKey));
            }
            h.Hchat.utils.HLog.e(TAG + " 原生批量消息清理API定位失败: candidates="
                    + batchCandidates.size() + " key=" + DexRuntimeKey.shortKey(runtimeCacheKey));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveMessageClearApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveConversationMuteApi() {
        resolveConversationMuteApi(false);
    }

    public void resolveConversationMuteApi(boolean force) {
        // 命中旧快照时默认跳过；缓存修复必须用 force=true 真正重跑。
        if (!force && ensureSnapshotLoaded()) return;
        try {
            if (!DexFinderPredicates.isServiceGetterMethod(serviceGetterMethod)) {
                resolveServiceManagerApi();
            }
            if (!DexFinderPredicates.isContactMuteMethod(contactMuteEnableMethod)) {
                contactMuteEnableMethod = findUniqueMethodUsingString(
                        "setMute contact invalid username: %s, contactId: %s");
            }
            if (!DexFinderPredicates.isContactMuteMethod(contactMuteDisableMethod)) {
                contactMuteDisableMethod = findUniqueMethodUsingString(
                        "unSetMute contact invalid username: %s, contactId: %s");
            }
            if (!DexFinderPredicates.isContactMuteStateMethod(contactMuteStateMethod, contactMuteEnableMethod)) {
                contactMuteStateMethod = findContactMuteStateMethod();
            }
            if (!isContactStorageLookupApiReady()) {
                resolveContactStorageLookupApi();
            }
            if (!isChatroomMuteApiReady()) {
                resolveChatroomMuteApi();
            }
            DexFinderLog.detail(VERBOSE, "原生免打扰API: state=" + DexFinderLog.methodName(contactMuteStateMethod)
                    + " enable=" + DexFinderLog.methodName(contactMuteEnableMethod)
                    + " disable=" + DexFinderLog.methodName(contactMuteDisableMethod)
                    + " contactStorageGetter=" + DexFinderLog.methodName(contactStorageGetterMethod)
                    + " contactStorageQuery=" + DexFinderLog.methodName(contactStorageQueryMethod)
                    + " roomGetter=" + DexFinderLog.methodName(chatroomMuteServiceGetterMethod)
                    + " roomBuild=" + DexFinderLog.methodName(chatroomMuteBuildMethod)
                    + " roomSubmit=" + DexFinderLog.methodName(chatroomMuteSubmitMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveConversationMuteApi 失败: " + e.getMessage(), e);
        }
    }

    public boolean isPrivateConversationMuteApiReady() {
        // 设置免打扰只需要 enable/disable 两个静态方法；联系人由
        // WeChatConversationApi 通过 ContactApi 传入，不再强依赖
        // contactStorage 查询和状态方法。8.0.80 的 s0 方法体已经不再
        // 通过旧的 contactStorage getter/query 组合，强依赖会永久未就绪。
        return DexFinderPredicates.isContactMuteMethod(contactMuteEnableMethod)
                && DexFinderPredicates.isContactMuteMethod(contactMuteDisableMethod);
    }

    private Method findUniqueMethodUsingString(String anchor) {
        List<Method> candidates = new ArrayList<>();
        for (MethodData data : dexKit.findMethod(DexFinderMatchers.methodUsingStrings(anchor))) {
            try {
                Method method = data.getMethodInstance(classLoader);
                if (candidates.contains(method)) continue;
                if (!DexFinderPredicates.isContactMuteMethod(method)) continue;
                KavaReflector.accessible(method);
                candidates.add(method);
            } catch (Throwable ignored) {}
        }
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    private Method findContactMuteStateMethod() {
        Method mute = contactMuteEnableMethod;
        if (!DexFinderPredicates.isContactMuteMethod(mute)) return null;
        List<Method> candidates = new ArrayList<>();
        for (MethodData entry : dexKit.findMethod(DexFinderMatchers.methodUsingStrings("room_notify_new_msg"))) {
            if (!"com.tencent.mm.ui.SingleChatInfoUI".equals(entry.getClassName())) continue;
            for (MethodData invokeData : entry.getInvokes()) {
                try {
                    Method method = invokeData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isContactMuteStateMethod(method, mute) || candidates.contains(method)) continue;
                    KavaReflector.accessible(method);
                    candidates.add(method);
                } catch (Throwable ignored) {}
            }
        }
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    private void resolveContactStorageLookupApi() {
        contactStorageGetterMethod = null;
        contactStorageQueryMethod = null;
        Method mute = contactMuteEnableMethod;
        if (!DexFinderPredicates.isContactMuteMethod(mute)) return;

        Class<?> contactType = mute.getParameterTypes()[0];
        List<Method> invokes = new ArrayList<>();
        for (MethodData data : dexKit.findMethod(
                DexFinderMatchers.methodUsingStrings("setMute contact invalid username: %s, contactId: %s"))) {
            try {
                Method candidate = data.getMethodInstance(classLoader);
                if (!mute.equals(candidate)) continue;
                for (MethodData invokeData : data.getInvokes()) {
                    Method invoked = invokeData.getMethodInstance(classLoader);
                    if (!invokes.contains(invoked)) invokes.add(invoked);
                }
            } catch (Throwable ignored) {}
        }

        List<Method[]> pairs = new ArrayList<>();
        for (Method query : invokes) {
            if (!DexFinderPredicates.isContactStorageQueryMethod(query, contactType)) continue;
            for (Method getter : invokes) {
                if (!DexFinderPredicates.isContactStorageGetterMethod(getter, query)) continue;
                pairs.add(new Method[]{getter, query});
            }
        }
        if (pairs.size() == 1) {
            contactStorageGetterMethod = KavaReflector.accessible(pairs.get(0)[0]);
            contactStorageQueryMethod = KavaReflector.accessible(pairs.get(0)[1]);
            return;
        }
        h.Hchat.utils.HLog.e(TAG + " 原生联系人查询API定位失败: pairs="
                + pairs.size() + " invokes=" + invokes.size()
                + " key=" + DexRuntimeKey.shortKey(runtimeCacheKey));
    }

    private boolean isContactStorageLookupApiReady() {
        if (!DexFinderPredicates.isContactMuteMethod(contactMuteEnableMethod)) return false;
        Class<?> contactType = contactMuteEnableMethod.getParameterTypes()[0];
        return DexFinderPredicates.isContactStorageQueryMethod(contactStorageQueryMethod, contactType)
                && DexFinderPredicates.isContactStorageGetterMethod(contactStorageGetterMethod, contactStorageQueryMethod);
    }

    private void resolveChatroomMuteApi() {
        chatroomMuteServiceGetterMethod = null;
        chatroomMuteBuildMethod = null;
        chatroomMuteSubmitMethod = null;

        List<MethodData> entries = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(
                "ChatroomMuteRefine OpModChatRoomNotify roomId = %s, notifyMsg = %d, defaultNeedPushFlag=%d"));
        if (entries.isEmpty()) {
            entries = dexKit.findMethod(DexFinderMatchers.methodUsingStrings("room_notify_new_msg"));
        }
        for (MethodData entry : entries) {
            List<Method> invokes = new ArrayList<>();
            for (MethodData invokeData : entry.getInvokes()) {
                try {
                    Method invoked = invokeData.getMethodInstance(classLoader);
                    if (!invokes.contains(invoked)) invokes.add(invoked);
                } catch (Throwable ignored) {}
            }
            for (Method build : invokes) {
                if (!DexFinderPredicates.isChatroomMuteBuildMethod(build)) continue;
                Method getter = null;
                Method submit = null;
                for (Method invoked : invokes) {
                    if (DexFinderPredicates.isChatroomMuteServiceGetterMethod(invoked, build)) getter = invoked;
                    if (DexFinderPredicates.isChatroomMuteSubmitMethod(invoked, build)) submit = invoked;
                }
                if (getter == null || submit == null) continue;
                KavaReflector.accessible(getter);
                KavaReflector.accessible(build);
                KavaReflector.accessible(submit);
                chatroomMuteServiceGetterMethod = getter;
                chatroomMuteBuildMethod = build;
                chatroomMuteSubmitMethod = submit;
                return;
            }
        }
        h.Hchat.utils.HLog.e(TAG + " 原生群聊免打扰API定位失败: entries="
                + entries.size() + " key=" + DexRuntimeKey.shortKey(runtimeCacheKey));
    }

    private boolean isChatroomMuteApiReady() {
        return DexFinderPredicates.isChatroomMuteBuildMethod(chatroomMuteBuildMethod)
                && DexFinderPredicates.isChatroomMuteServiceGetterMethod(
                        chatroomMuteServiceGetterMethod, chatroomMuteBuildMethod)
                && DexFinderPredicates.isChatroomMuteSubmitMethod(chatroomMuteSubmitMethod, chatroomMuteBuildMethod);
    }

    public void resolveLocalMessageApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (hasLocalMessageApi() && localMessageCreateTimeMethod != null) return;
            int candidateCount = resolveLocalMessageApiBySignature();
            DexFinderLog.detail(VERBOSE, "本地消息API: insert=" + DexFinderLog.methodName(localMessageInsertMethod)
                    + " system=" + DexFinderLog.methodName(localSystemMessageMethod)
                    + " createTime=" + DexFinderLog.methodName(localMessageCreateTimeMethod)
                    + " msg=" + (localMessageClass != null ? localMessageClass.getName() : "null")
                    + " ctor=" + (localMessageCtor != null ? localMessageCtor.getParameterTypes().length : -1));
            if (!hasLocalMessageApi()) {
                h.Hchat.utils.HLog.e(TAG + " 本地消息API未找到: candidates=" + candidateCount
                        + " key=" + DexRuntimeKey.shortKey(runtimeCacheKey));
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveLocalMessageApi 失败: " + e.getMessage(), e);
        }
    }

    private int resolveLocalMessageApiBySignature() {
        int count = 0;
        resolveLocalSystemMessageMethod();
        try {
            if (localMessageInsertMethod != null && localMessageCreateTimeMethod == null) {
                localMessageCreateTimeMethod = findLocalMessageCreateTimeMethod(localMessageInsertMethod.getDeclaringClass());
            }
            if (localMessageCreateTimeMethod == null) {
                // 8.0.80 系统消息插入走 MsgInfoStorageLogic 的静态时间辅助方法：
                // w41.ba#o(String, long) -> long，参数/返回值均为毫秒/秒换算入口。
                localMessageCreateTimeMethod = findKnownMessageCreateTimeMethod();
            }
            if (localMessageInsertMethod != null && localMessageCreateTimeMethod != null) {
                return count;
            }
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.name("x");
            mm.returnType(long.class);
            mm.paramCount(1);
            fm.matcher(mm);
            List<MethodData> methods = dexKit.findMethod(fm);
            count = methods != null ? methods.size() : 0;
            if (methods == null) return 0;
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isLocalMessageInsertMethod(method)) continue;
                    setLocalMessageApi(method);
                    break;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return count;
    }

    private void resolveLocalSystemMessageMethod() {
        if (localSystemMessageMethod != null) return;
        try {
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings(
                            "will insert sysmsg from:",
                            "content null, cannot to insert sysmsg!",
                            "failed to insert sysmsg",
                            "sysmsg inserted"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isLocalSystemMessageMethod(method)) continue;
                    localSystemMessageMethod = KavaReflector.accessible(method);
                    break;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveLocalSystemMessageMethod 失败: " + e.getMessage(), e);
        }
    }

    private void setLocalMessageApi(Method method) {
        KavaReflector.accessible(method);
        localMessageInsertMethod = method;
        localMessageClass = method.getParameterTypes()[0];
        localMessageCtor = DexFinderCtors.findLocalMessageConstructor(localMessageClass);
        localMessageCreateTimeMethod = findLocalMessageCreateTimeMethod(method.getDeclaringClass());
    }

    public void resolveGroupMemberDisplayName() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (groupMemberDisplayNameMethod != null) return;
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("ChatroomDisplayNameCache"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (method.getReturnType() != String.class) continue;
                    Class<?>[] params = method.getParameterTypes();
                    if (params.length != 2 || params[0] != String.class || params[1] != String.class) {
                        continue;
                    }
                    KavaReflector.accessible(method);
                    groupMemberDisplayNameMethod = method;
                    break;
                } catch (Throwable ignored) {}
            }
            DexFinderLog.detail(VERBOSE, "群成员昵称方法: "
                    + (groupMemberDisplayNameMethod != null
                    ? groupMemberDisplayNameMethod.getDeclaringClass().getName()
                    + "#" + groupMemberDisplayNameMethod.getName()
                    : "null"));
            if (groupMemberDisplayNameMethod == null) {
                groupMemberDisplayNameMethod = findKnownGroupMemberDisplayNameMethod();
                if (groupMemberDisplayNameMethod != null) {
                    DexFinderLog.detail(VERBOSE, "群成员昵称方法已知兜底: "
                            + groupMemberDisplayNameMethod.getDeclaringClass().getName()
                            + "#" + groupMemberDisplayNameMethod.getName());
                }
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveGroupMemberDisplayName 失败: " + e.getMessage(), e);
        }
    }

    private Method findKnownGroupMemberDisplayNameMethod() {
        try {
            Class<?> clazz = KavaReflector.loadClass("w41.v1", classLoader);
            if (clazz == null) return null;
            for (Method method : KavaReflector.declaredMethods(clazz)) {
                if (!"m".equals(method.getName())) continue;
                if (method.getReturnType() != String.class) continue;
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 2 && params[0] == String.class && params[1] == String.class) {
                    return KavaReflector.accessible(method);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public Method ensureGroupMemberDisplayNameMethod() {
        if (groupMemberDisplayNameMethod == null) {
            groupMemberDisplayNameMethod = findKnownGroupMemberDisplayNameMethod();
        }
        return groupMemberDisplayNameMethod;
    }

    public void resolveInviteChatroomMemberApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (inviteChatroomMemberCtor == null) {
                inviteChatroomMemberCtor = findInviteChatroomMemberCtor(inviteChatroomMemberClass);
            }
            if (inviteChatroomMemberCtor != null) return;
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/invitechatroommember"},
                            {"MicroMsg.NetSceneInviteChatRoomMember"},
                            {"invitechatroommember"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/invitechatroommember"},
                            {"MicroMsg.NetSceneInviteChatRoomMember"}
                    });
            for (Class<?> candidate : candidates) {
                Constructor<?> ctor = findInviteChatroomMemberCtor(candidate);
                if (ctor == null) continue;
                inviteChatroomMemberClass = candidate;
                inviteChatroomMemberCtor = ctor;
                break;
            }
            DexFinderLog.detail(VERBOSE, "邀请群成员API: "
                    + (inviteChatroomMemberClass != null ? inviteChatroomMemberClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveInviteChatroomMemberApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveAddChatroomMemberApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (addChatroomMemberCtor == null) {
                addChatroomMemberCtor = findAddChatroomMemberCtor(addChatroomMemberClass);
            }
            if (addChatroomMemberCtor != null) return;
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/addchatroommember"},
                            {"MicroMsg.NetSceneAddChatRoomMember"},
                            {"addchatroommember"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/addchatroommember"},
                            {"MicroMsg.NetSceneAddChatRoomMember"}
                    });
            for (Class<?> candidate : candidates) {
                Constructor<?> ctor = findAddChatroomMemberCtor(candidate);
                if (ctor == null) continue;
                addChatroomMemberClass = candidate;
                addChatroomMemberCtor = ctor;
                break;
            }
            DexFinderLog.detail(VERBOSE, "添加群成员API: "
                    + (addChatroomMemberClass != null ? addChatroomMemberClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveAddChatroomMemberApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveDelChatroomMemberApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (delChatroomMemberCtor == null) {
                delChatroomMemberCtor = findDelChatroomMemberCtor(delChatroomMemberClass);
            }
            if (delChatroomMemberCtor != null) return;
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/delchatroommember"},
                            {"delchatroommember"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/delchatroommember"}
                    });
            for (Class<?> candidate : candidates) {
                Constructor<?> ctor = findDelChatroomMemberCtor(candidate);
                if (ctor == null) continue;
                delChatroomMemberClass = candidate;
                delChatroomMemberCtor = ctor;
                break;
            }
            DexFinderLog.detail(VERBOSE, "移除群成员API: "
                    + (delChatroomMemberClass != null ? delChatroomMemberClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveDelChatroomMemberApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveRevokeMsgApi() {
        ensureSnapshotLoaded();
        try {
            if (localMessageClass == null) {
                localMessageClass = detectLocalMessageClass();
            }
            if (revokeMsgCtor == null) {
                revokeMsgCtor = findRevokeMsgCtor(revokeMsgClass);
            }
            if (revokeMsgCtor != null) return;
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/revokemsg", "MicroMsg.NetSceneRevokeMsg"},
                            {"NetSceneRevokeMsg"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/micromsg-bin/revokemsg", "MicroMsg.NetSceneRevokeMsg"},
                            {"NetSceneRevokeMsg"}
                    });
            for (Class<?> candidate : candidates) {
                Constructor<?> ctor = findRevokeMsgCtorRelaxed(candidate);
                if (ctor == null) continue;
                revokeMsgClass = candidate;
                revokeMsgCtor = KavaReflector.accessible(ctor);
                if (localMessageClass == null) {
                    localMessageClass = ctor.getParameterTypes()[0];
                }
                break;
            }
            if (revokeMsgCtor != null) {
                h.Hchat.utils.HLog.i(TAG + " 撤回消息API: " + revokeMsgClass.getName()
                        + " local=" + localMessageClass.getName());
            } else {
                h.Hchat.utils.HLog.e(TAG + " 撤回消息API未解析: candidates=" + candidates.size()
                        + " revokeClass=" + (revokeMsgClass != null ? revokeMsgClass.getName() : "null")
                        + " local=" + (localMessageClass != null ? localMessageClass.getName() : "null"));
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveRevokeMsgApi 失败: " + e.getMessage(), e);
        }
    }

    /** 缓存可能缺失本地消息类；从其它已解析入口或消息存储类里反推。 */
    private Class<?> detectLocalMessageClass() {
        try {
            if (localMessageInsertMethod != null && localMessageInsertMethod.getParameterTypes().length > 0) {
                Class<?> candidate = localMessageInsertMethod.getParameterTypes()[0];
                if (isLocalMessageClass(candidate)) return candidate;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private boolean isLocalMessageClass(Class<?> clazz) {
        return clazz != null && clazz.getName().startsWith("com.tencent.mm.storage.");
    }

    /** 不依赖 localMessageClass 的撤回构造函数识别，并可从参数反推本地消息类。 */
    private Constructor<?> findRevokeMsgCtorRelaxed(Class<?> clazz) {
        if (clazz == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(clazz)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != 3) continue;
            if (params[1] != String.class || params[2] != String.class) continue;
            if (params[0].isPrimitive()) continue;
            if (localMessageClass != null) {
                if (params[0].isAssignableFrom(localMessageClass)
                        || localMessageClass.isAssignableFrom(params[0])) {
                    return ctor;
                }
                continue;
            }
            if (isLocalMessageClass(params[0])) return ctor;
        }
        return null;
    }

    public void resolveUploadDeviceStepApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (uploadDeviceStepCtor == null) {
                uploadDeviceStepCtor = findUploadDeviceStepCtor(uploadDeviceStepClass);
            }
            if (uploadDeviceStepCtor != null) return;
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/mmoc-bin/hardware/uploaddevicestep", "MicroMsg.Sport.NetSceneUploadDeviceStep"},
                            {"NetSceneUploadDeviceStep"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"/cgi-bin/mmoc-bin/hardware/uploaddevicestep", "MicroMsg.Sport.NetSceneUploadDeviceStep"},
                            {"NetSceneUploadDeviceStep"}
                    });
            for (Class<?> candidate : candidates) {
                Constructor<?> ctor = findUploadDeviceStepCtor(candidate);
                if (ctor == null) continue;
                uploadDeviceStepClass = candidate;
                uploadDeviceStepCtor = ctor;
                break;
            }
            DexFinderLog.detail(VERBOSE, "上传步数API: "
                    + (uploadDeviceStepClass != null ? uploadDeviceStepClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveUploadDeviceStepApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveContactLabelNetworkApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (addContactLabelCtorString == null) {
                addContactLabelCtorString = DexFinderCtors.findByExactTypes(addContactLabelClass, String.class);
            }
            if (addContactLabelCtorList == null) {
                addContactLabelCtorList = DexFinderCtors.findByExactTypes(addContactLabelClass, List.class);
            }
            if (modifyContactLabelListCtor == null) {
                modifyContactLabelListCtor = DexFinderCtors.findByExactTypes(modifyContactLabelListClass, java.util.LinkedList.class);
            }
            if (addContactLabelCtorString == null || addContactLabelCtorList == null) {
                List<Class<?>> candidates = new ArrayList<>();
                DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"/cgi-bin/micromsg-bin/addcontactlabel", "MicroMsg.Label.NetSceneAddContactLabel"},
                                {"NetSceneAddContactLabel"},
                                {"addcontactlabel"}
                        });
                DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"/cgi-bin/micromsg-bin/addcontactlabel", "MicroMsg.Label.NetSceneAddContactLabel"},
                                {"NetSceneAddContactLabel"}
                        });
                for (Class<?> candidate : candidates) {
                    Constructor<?> stringCtor = DexFinderCtors.findByExactTypes(candidate, String.class);
                    Constructor<?> listCtor = DexFinderCtors.findByExactTypes(candidate, List.class);
                    if (stringCtor == null && listCtor == null) continue;
                    addContactLabelClass = candidate;
                    if (stringCtor != null) addContactLabelCtorString = stringCtor;
                    if (listCtor != null) addContactLabelCtorList = listCtor;
                    break;
                }
            }
            if (modifyContactLabelListCtor == null) {
                List<Class<?>> candidates = new ArrayList<>();
                DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"/cgi-bin/micromsg-bin/modifycontactlabellist", "MicroMsg.Label.NetSceneModifyContactLabelList"},
                                {"NetSceneModifyContactLabelList"},
                                {"modifycontactlabellist"}
                        });
                DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"/cgi-bin/micromsg-bin/modifycontactlabellist", "MicroMsg.Label.NetSceneModifyContactLabelList"},
                                {"NetSceneModifyContactLabelList"}
                        });
                for (Class<?> candidate : candidates) {
                    Constructor<?> ctor = DexFinderCtors.findByExactTypes(candidate, java.util.LinkedList.class);
                    if (ctor == null) continue;
                    modifyContactLabelListClass = candidate;
                    modifyContactLabelListCtor = ctor;
                    break;
                }
            }
            DexFinderLog.detail(VERBOSE, "联系人标签网络API: add="
                    + (addContactLabelClass != null ? addContactLabelClass.getName() : "null")
                    + " modify="
                    + (modifyContactLabelListClass != null ? modifyContactLabelListClass.getName() : "null"));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveContactLabelNetworkApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveSnsUploadApi() {
        boolean snapshotLoaded = ensureSnapshotLoaded();
        if (snsVideoLocatorResolved
                && !isSnsAddVideoMethod(snsUploadPackHelperClass, snsAddVideoMethod)) {
            snsVideoLocatorResolved = false;
        }
        if (snapshotLoaded && snsVideoLocatorResolved) return;
        try {
            if (snsVideoLocatorResolved && hasSnsUploadApi()
                    && snsAddVideoMethod != null && snsShareAppMsgMethod != null) {
                return;
            }

            if (!isSnsUploadPackHelperClass(snsUploadPackHelperClass)) {
                List<Class<?>> candidates = new ArrayList<>();
                DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"MicroMsg.UploadPackHelper", "setContentDes"},
                                {"addImageMediaObjByPath", "setUploadList"},
                                {"setSdkId", "setSdkAppName"}
                        });
                DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"MicroMsg.UploadPackHelper", "setContentDes"},
                                {"addImageMediaObjByPath", "setUploadList"},
                                {"setSdkId", "setSdkAppName"}
                        });
                for (Class<?> candidate : candidates) {
                    if (!isSnsUploadPackHelperClass(candidate)) continue;
                    snsUploadPackHelperClass = candidate;
                    break;
                }
            }

            if (!isSnsUploadManagerClass(snsUploadManagerClass)) {
                List<Class<?>> candidates = new ArrayList<>();
                DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"MicroMsg.UploadManager", "checkPostInUI"},
                                {"checkTLE snsinfo localId it time limit"},
                                {"getSnsUploadManager"}
                        });
                DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                        new String[][]{
                                {"MicroMsg.UploadManager", "checkPostInUI"},
                                {"checkTLE snsinfo localId it time limit"},
                                {"getSnsUploadManager"}
                        });
                for (Class<?> candidate : candidates) {
                    if (!isSnsUploadManagerClass(candidate)) continue;
                    snsUploadManagerClass = candidate;
                    break;
                }
            }

            resolveSnsUploadMethods();

            DexFinderLog.detail(VERBOSE, "朋友圈发布API: helper="
                    + (snsUploadPackHelperClass != null ? snsUploadPackHelperClass.getName() : "null")
                    + " manager="
                    + (snsUploadManagerClass != null ? snsUploadManagerClass.getName() : "null")
                    + " getter=" + DexFinderLog.methodName(snsUploadManagerGetterMethod)
                    + " content=" + DexFinderLog.methodName(snsSetContentMethod)
                    + " addImage=" + DexFinderLog.methodName(snsAddImageMethod)
                    + " addVideo=" + DexFinderLog.methodName(snsAddVideoMethod)
                    + " commit=" + DexFinderLog.methodName(snsCommitMethod)
                    + " shareAppMsg=" + DexFinderLog.methodName(snsShareAppMsgMethod)
                    + " check=" + DexFinderLog.methodName(snsUploadCheckMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveSnsUploadApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolveSnsUploadMethods() {
        if (snsVideoLocatorResolved
                && !isSnsAddVideoMethod(snsUploadPackHelperClass, snsAddVideoMethod)) {
            snsVideoLocatorResolved = false;
        }
        if (snsUploadPackHelperClass != null) {
            if (snsSetContentMethod == null) {
                snsSetContentMethod = findSnsHelperChainMethod("setContentDes");
            }
            if (snsSetSdkIdMethod == null) {
                snsSetSdkIdMethod = findSnsHelperChainMethod("setSdkId");
            }
            if (snsSetSdkAppNameMethod == null) {
                snsSetSdkAppNameMethod = findSnsHelperChainMethod("setSdkAppName");
            }
            if (snsAddImageMethod == null) {
                snsAddImageMethod = findSnsAddImageMethod(snsUploadPackHelperClass);
            }
            if (!snsVideoLocatorResolved) {
                Method found = findSnsAddVideoMethod(snsUploadPackHelperClass);
                if (found != null) {
                    snsAddVideoMethod = found;
                    if (resolvedAll && cachePrefs != null && runtimeCacheKey.length() > 0
                            && DexCacheIdentity.sameRuntime(runtimeCacheKey,
                                    cachePrefs.getString(CACHE_KEY, ""))) {
                        SharedPreferences.Editor videoLocatorEditor = cachePrefs.edit();
                        cacheSerializer.putMethod(videoLocatorEditor, "snsAddVideoMethod", found);
                        videoLocatorEditor.putString(
                                SNS_VIDEO_LOCATOR_VERSION_KEY, SNS_VIDEO_LOCATOR_VERSION);
                        if (!videoLocatorEditor.commit()) {
                            DexFinderLog.detail(VERBOSE, "朋友圈视频定位缓存写入失败");
                        }
                    }
                }
            }
            if (snsCommitMethod == null) {
                snsCommitMethod = findSnsCommitMethod(snsUploadPackHelperClass);
            }
        }
        if (snsUploadManagerClass != null) {
            if (snsUploadManagerGetterMethod == null) {
                snsUploadManagerGetterMethod = findSnsUploadManagerGetter(snsUploadManagerClass);
            }
            if (snsShareAppMsgMethod == null) {
                snsShareAppMsgMethod = findSnsShareAppMsgMethod(snsUploadManagerClass);
            }
            if (snsUploadCheckMethod == null) {
                snsUploadCheckMethod = findSnsUploadCheckMethod(snsUploadManagerClass);
            }
        }
    }

    public void resolveChatPageApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (chatPageStartMethod != null
                    && chatPageFragmentEnterMethod != null
                    && chatPageFragmentExitMethod != null) return;

            if (chatPageStartMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("try startChatting, ishow:%b userName:%s needAnim:%b"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isChatPageStartMethod(method)) continue;
                        KavaReflector.accessible(method);
                        chatPageStartMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (chatPageFragmentEnterMethod == null) {
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("onEnterBegin", "Chat_User"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isNoArgVoidMethod(method)) continue;
                        KavaReflector.accessible(method);
                        chatPageFragmentEnterMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            if (chatPageFragmentExitMethod == null && chatPageFragmentEnterMethod != null) {
                Class<?> fragmentClass = chatPageFragmentEnterMethod.getDeclaringClass();
                List<MethodData> methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStrings("onExitBegin"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isNoArgVoidMethod(method)
                                || method.getDeclaringClass() != fragmentClass) continue;
                        KavaReflector.accessible(method);
                        chatPageFragmentExitMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }

            DexFinderLog.detail(VERBOSE, "聊天页API: start="
                    + DexFinderLog.methodName(chatPageStartMethod)
                    + " fragmentEnter=" + DexFinderLog.methodName(chatPageFragmentEnterMethod)
                    + " fragmentExit=" + DexFinderLog.methodName(chatPageFragmentExitMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveChatPageApi 失败: " + e.getMessage(), e);
        }
    }

    public void resolveScriptSendHookApi() {
        // 快照里可能存着「上次没找到」的 null，命中缓存也要确认目标非空才跳过。
        if (ensureSnapshotLoaded() && chatFooterSendClickMethod != null) return;
        try {
            if (chatFooterSendClickMethod != null) return;
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStringsAndName("onClick",
                            "MicroMsg.ChatFooter",
                            "send msg onClick",
                            "paste clip board to send"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isChatFooterSendClickMethod(method)) continue;
                    KavaReflector.accessible(method);
                    chatFooterSendClickMethod = method;
                    break;
                } catch (Throwable ignored) {}
            }
            if (chatFooterSendClickMethod == null) {
                methods = dexKit.findMethod(
                        DexFinderMatchers.methodUsingStringsAndName("onClick", "send msg onClick"));
                for (MethodData methodData : methods) {
                    try {
                        Method method = methodData.getMethodInstance(classLoader);
                        if (!DexFinderPredicates.isChatFooterSendClickMethod(method)) continue;
                        KavaReflector.accessible(method);
                        chatFooterSendClickMethod = method;
                        break;
                    } catch (Throwable ignored) {}
                }
            }
            DexFinderLog.detail(VERBOSE, "脚本发送按钮API: click=" + DexFinderLog.methodName(chatFooterSendClickMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveScriptSendHookApi 失败: " + e.getMessage(), e);
        }
    }

    // ============ DexKit 结果缓存 ============
    private synchronized boolean ensureSnapshotLoaded() {
        if (resolvedAll) return true;
        if (!staleCacheGroups.isEmpty()) return false;
        if (cacheLoadAttempted) return false;
        if (!loadCacheAtomically()) return false;
        if (!staleCacheGroups.isEmpty()) {
            // 可选分组失效时，loadCache 已清空对应 locator 字段；不能把剩余字段
            // 当成完整快照标记 resolvedAll，否则后续 resolveAll 会跳过补解析。
            h.Hchat.utils.HLog.i(TAG + " 快照存在失效分组，交回 resolveAll 补解析: " + staleCacheGroups);
            return false;
        }
        // 不能在这里直接把快照标记为完成：旧快照可能缺少关键/可选 locator，
        // 必须先走与 resolveAll 同级的完整性检查；否则后续 resolveAll 会永久跳过修复。
        List<String> repairIssues = DexFinderCacheValidator.repairIssues(this, isPrivateConversationMuteApiReady(), isSendTextLocatorCacheCurrent(), receiveUnionLocatorResolved, openUnionLocatorResolved, networkQueueLocatorResolved);
        List<String> criticalIssues = DexFinderCacheValidator.criticalIssues(this, isSendTextRequestApiValid(), networkQueueLocatorResolved, receiveUnionLocatorResolved, openUnionLocatorResolved);
        if (!repairIssues.isEmpty() || !criticalIssues.isEmpty()) {
            h.Hchat.utils.HLog.e(TAG + " 快照加载后不完整，丢弃并等待全量解析: repair="
                    + repairIssues + " critical=" + criticalIssues);
            cachePrefs.edit().clear().commit();
            resetCriticalForReparse();
            return false;
        }
        resolvedAll = true;
        return true;
    }

    /**
     * 把缓存先加载到独立实例，校验/赋值完成后再整体复制到当前实例。
     * 避免读取中途失败时把当前 locator 留在半初始化状态。
     */
    private boolean loadCacheAtomically() {
        cacheLoadAttempted = true;
        DexFinder staging = new DexFinder(dexKit, classLoader, hostContext);
        if (!staging.loadCache()) return false;
        List<Field> cacheFields = new ArrayList<>();
        java.util.Map<Field, Object> backup = new java.util.LinkedHashMap<>();
        try {
            for (Field field : DexFinder.class.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (java.lang.reflect.Modifier.isStatic(modifiers)
                        || java.lang.reflect.Modifier.isFinal(modifiers)) continue;
                String name = field.getName();
                if ("resolvedAll".equals(name) || "cacheLoadAttempted".equals(name)) continue;
                Class<?> type = field.getType();
                boolean cacheField = type == Method.class
                        || type == Constructor.class
                        || type == Class.class
                        || List.class.isAssignableFrom(type)
                        || type == boolean.class;
                if (!cacheField) continue;
                field.setAccessible(true);
                backup.put(field, field.get(this));
                cacheFields.add(field);
            }
            for (Field field : cacheFields) {
                field.set(this, field.get(staging));
            }
            // 分组失效状态在 staging 上计算，必须一起提交，否则 resolveAll 不会补解析。
            staleCacheGroups.clear();
            staleCacheGroups.addAll(staging.staleCacheGroups);
            return true;
        } catch (Throwable e) {
            for (java.util.Map.Entry<Field, Object> entry : backup.entrySet()) {
                try {
                    entry.getKey().set(this, entry.getValue());
                } catch (Throwable ignored) {
                }
            }
            h.Hchat.utils.HLog.wRateLimited(
                    "dex.commitCache", TAG + " 提交缓存快照失败: " + e.getMessage(), e);
            return false;
        }
    }

    private boolean loadCache() {
        cacheLoadAttempted = true;
        if (cachePrefs == null || runtimeCacheKey.length() == 0) return false;
        try {
            String savedKey = cachePrefs.getString(CACHE_KEY, "");
            if (!runtimeCacheKey.equals(savedKey)
                    && !DexCacheIdentity.sameRuntime(runtimeCacheKey, savedKey)) {
                resetCacheForRuntimeKey();
                return false;
            }
            if (!CACHE_SNAPSHOT_VERSION.equals(
                    cachePrefs.getString(CACHE_SNAPSHOT_VERSION_KEY, ""))) return false;
            if (!cachePrefs.getBoolean(CACHE_COMPLETE, false)) return false;
            String savedManifest = cachePrefs.getString(CACHE_MANIFEST, "");
            if (!DexFinderCacheValidator.manifest(runtimeCacheKey).equals(savedManifest)) {
                h.Hchat.utils.HLog.wRateLimited(
                        "dex.cacheGroups",
                        TAG + " 缓存分组版本变化，整份快照作废: saved=" + savedManifest
                                + " current=" + DexFinderCacheValidator.manifest(runtimeCacheKey),
                        null);
                return false;
            }

            addMsgClasses = cacheSerializer.loadClassList("addMsgClasses");
            receiveLuckyMoneyClass = cacheSerializer.loadClass("receiveLuckyMoneyClass");
            receiveLuckyMoneyUnionClass = cacheSerializer.loadClass("receiveLuckyMoneyUnionClass");
            openLuckyMoneyClass = cacheSerializer.loadClass("openLuckyMoneyClass");
            openLuckyMoneyUnionClass = cacheSerializer.loadClass("openLuckyMoneyUnionClass");
            String savedUnionLocatorVersion = cachePrefs.getString(
                    RED_PACKET_UNION_LOCATOR_VERSION_KEY, "");
            unionReceiveCtor = DexFinderCtors.findByArgCount(receiveLuckyMoneyUnionClass, 6);
            unionOpenCtor10 = DexFinderCtors.findByArgCount(openLuckyMoneyUnionClass, 10);
            unionOpenCtor9 = DexFinderCtors.findByArgCount(openLuckyMoneyUnionClass, 9);
            receiveUnionLocatorResolved = RED_PACKET_UNION_LOCATOR_VERSION.equals(savedUnionLocatorVersion)
                    && receiveLuckyMoneyUnionClass != null && unionReceiveCtor != null;
            openUnionLocatorResolved = RED_PACKET_UNION_LOCATOR_VERSION.equals(savedUnionLocatorVersion)
                    && openLuckyMoneyUnionClass != null
                    && (unionOpenCtor10 != null || unionOpenCtor9 != null);
            netQueueClass = cacheSerializer.loadClass("netQueueClass");
            netQueueCandidateClasses = cacheSerializer.loadClassList("netQueueCandidateClasses");
            networkQueueLocatorResolved = NETWORK_QUEUE_LOCATOR_VERSION.equals(
                    cachePrefs.getString(NETWORK_QUEUE_LOCATOR_VERSION_KEY, ""))
                    && netQueueClass != null;
            packetBaseClasses = cacheSerializer.loadClassList("packetBaseClasses");
            packetQueueClasses = cacheSerializer.loadClassList("packetQueueClasses");
            fakePacketClasses = cacheSerializer.loadClassList("fakePacketClasses");
            protobufBaseClass = cacheSerializer.loadClass("protobufBaseClass");
            protobufRawReqClass = cacheSerializer.loadClass("protobufRawReqClass");
            protobufGenericRespClass = cacheSerializer.loadClass("protobufGenericRespClass");
            protobufConfigBuilderClass = cacheSerializer.loadClass("protobufConfigBuilderClass");
            protobufReqRespClass = cacheSerializer.loadClass("protobufReqRespClass");
            protobufCallbackClass = cacheSerializer.loadClass("protobufCallbackClass");
            protobufNewSendMsgReqClass = cacheSerializer.loadClass("protobufNewSendMsgReqClass");
            protobufOplogReqClass = cacheSerializer.loadClass("protobufOplogReqClass");
            protobufOnGYNetEndClass = cacheSerializer.loadClass("protobufOnGYNetEndClass");
            protobufNetSceneBaseClass = cacheSerializer.loadClass("protobufNetSceneBaseClass");
            protobufStaticDispatchMethod = cacheSerializer.loadMethod("protobufStaticDispatchMethod");
            protobufSceneEndMethods = cacheSerializer.loadMethodList("protobufSceneEndMethods");
            wishWxHbClass = cacheSerializer.loadClass("wishWxHbClass");
            ecsGiftTaskClass = cacheSerializer.loadClass("ecsGiftTaskClass");
            ecsGiftServiceClass = cacheSerializer.loadClass("ecsGiftServiceClass");
            ecsGiftMsgClass = cacheSerializer.loadClass("ecsGiftMsgClass");
            msgDescTextMethods = cacheSerializer.loadMethodList("msgDescTextMethods");
            wishLocatorResolved = cachePrefs.getBoolean(LOCATOR_WISH_COMPLETE, false);
            packetCompatLocatorResolved = cachePrefs.getBoolean(LOCATOR_PACKET_COMPLETE, false);
            ecsGiftLocatorResolved = cachePrefs.getBoolean(LOCATOR_ECS_COMPLETE, false);
            msgDescLocatorResolved = cachePrefs.getBoolean(LOCATOR_MSG_DESC_COMPLETE, false);
            protobufLocatorResolved = cachePrefs.getBoolean(LOCATOR_PROTOBUF_COMPLETE, false);
            sendTextMsgClass = cacheSerializer.loadClass("sendTextMsgClass");
            serviceGetterMethod = cacheSerializer.loadMethod("serviceGetterMethod");
            getContactAddMethods = cacheSerializer.loadMethodList("getContactAddMethods");
            getContactServiceGetters = cacheSerializer.loadMethodList("getContactServiceGetters");
            sendImageMethod = cacheSerializer.loadMethod("sendImageMethod");
            sendImageAsyncParamsClass = cacheSerializer.loadClass("sendImageAsyncParamsClass");
            sendImageCrossParamsClass = cacheSerializer.loadClass("sendImageCrossParamsClass");
            sendImageAppInfoClass = cacheSerializer.loadClass("sendImageAppInfoClass");
            sendImageAsyncSubmitMethod = cacheSerializer.loadMethod("sendImageAsyncSubmitMethod");
            imageCdnTaskClass = cacheSerializer.loadClass("imageCdnTaskClass");
            imageCdnSubmitMethod = cacheSerializer.loadMethod("imageCdnSubmitMethod");
            imageCdnServiceGetterMethod = cacheSerializer.loadMethod("imageCdnServiceGetterMethod");
            marsCdnManagerClass = cacheSerializer.loadClass("marsCdnManagerClass");
            marsCdnDownloadRequestClass = cacheSerializer.loadClass("marsCdnDownloadRequestClass");
            marsCdnDownloadCallbackClass = cacheSerializer.loadClass("marsCdnDownloadCallbackClass");
            marsCdnStartDownloadMethod = cacheSerializer.loadMethod("marsCdnStartDownloadMethod");
            imageBestPathMethod = cacheSerializer.loadMethod("imageBestPathMethod");
            imageStorageGetterMethod = cacheSerializer.loadMethod("imageStorageGetterMethod");
            imageTokenPathMethod = cacheSerializer.loadMethod("imageTokenPathMethod");
            sendFileMethod = cacheSerializer.loadMethod("sendFileMethod");
            sendFileAttachDirMethod = cacheSerializer.loadMethod("sendFileAttachDirMethod");
            sendFileAttachPathMethod = cacheSerializer.loadMethod("sendFileAttachPathMethod");
            sendXmlAppMsgMethod = cacheSerializer.loadMethod("sendXmlAppMsgMethod");
            appMsgParseMethod = cacheSerializer.loadMethod("appMsgParseMethod");
            groupSolitairePluginClass = cacheSerializer.loadClass("groupSolitairePluginClass");
            groupSolitaireSendMethod = cacheSerializer.loadMethod("groupSolitaireSendMethod");
            localSystemMessageMethod = cacheSerializer.loadMethod("localSystemMessageMethod");
            localMessageInsertMethod = cacheSerializer.loadMethod("localMessageInsertMethod");
            localMessageCreateTimeMethod = cacheSerializer.loadMethod("localMessageCreateTimeMethod");
            localMessageClass = cacheSerializer.loadClass("localMessageClass");
            sendVideoMethod = cacheSerializer.loadMethod("sendVideoMethod");
            sendVideoTaskClass = cacheSerializer.loadClass("sendVideoTaskClass");
            videoPathMethod = cacheSerializer.loadMethod("videoPathMethod");
            videoPathOwnerGetterMethod = cacheSerializer.loadMethod("videoPathOwnerGetterMethod");
            videoInfoClass = cacheSerializer.loadClass("videoInfoClass");
            videoInfoByFileNameMethod = cacheSerializer.loadMethod("videoInfoByFileNameMethod");
            transferOperationClass = cacheSerializer.loadClass("transferOperationClass");
            transferQueryClass = cacheSerializer.loadClass("transferQueryClass");
            transferQueryResponseMethod = cacheSerializer.loadMethod("transferQueryResponseMethod");
            verifyUserClass = cacheSerializer.loadClass("verifyUserClass");
            contactCardXmlMethod = cacheSerializer.loadMethod("contactCardXmlMethod");
            patDisplayTemplateMethod = cacheSerializer.loadMethod("patDisplayTemplateMethod");
            patExtensionClass = cacheSerializer.loadClass("patExtensionClass");
            patCreatePairMethod = cacheSerializer.loadMethod("patCreatePairMethod");
            patSuffixMethod = cacheSerializer.loadMethod("patSuffixMethod");
            patCanSendMethod = cacheSerializer.loadMethod("patCanSendMethod");
            sendPatSceneClass = cacheSerializer.loadClass("sendPatSceneClass");
            voiceStartRecordMethod = cacheSerializer.loadMethod("voiceStartRecordMethod");
            voiceFullPathMethod = cacheSerializer.loadMethod("voiceFullPathMethod");
            voiceMessagePathMethod = cacheSerializer.loadMethod("voiceMessagePathMethod");
            if (!DexFinderPredicates.isVoiceMessagePathMethod(voiceMessagePathMethod)) voiceMessagePathMethod = null;
            voiceMessagePathLookupComplete = voiceMessagePathMethod != null
                    || (cachePrefs.getBoolean("voiceMessagePathLookupComplete", false)
                    && cachePrefs.getString("voiceMessagePathMethod", "").isEmpty());
            voiceFinishRecordMethod = cacheSerializer.loadMethod("voiceFinishRecordMethod");
            if (!DexFinderPredicates.isVoiceFinishRecordMethod(voiceFinishRecordMethod)) voiceFinishRecordMethod = null;
            voiceInfoQueryMethod = cacheSerializer.loadMethod("voiceInfoQueryMethod");
            voiceUploadClass = cacheSerializer.loadClass("voiceUploadClass");
            voiceUploadCdnCtor = DexFinderCtors.findByExactTypes(voiceUploadClass, String.class, boolean.class);
            voicePlaybackStartMethod = cacheSerializer.loadMethod("voicePlaybackStartMethod");
            voicePlaybackPauseMethod = cacheSerializer.loadMethod("voicePlaybackPauseMethod");
            voicePlaybackResumeMethod = cacheSerializer.loadMethod("voicePlaybackResumeMethod");
            voicePlaybackStopMethod = cacheSerializer.loadMethod("voicePlaybackStopMethod");
            emojiSendMethod = cacheSerializer.loadMethod("emojiSendMethod");
            emojiManagerSendMethod = cacheSerializer.loadMethod("emojiManagerSendMethod");
            emojiGetByMd5Method = cacheSerializer.loadMethod("emojiGetByMd5Method");
            emojiCreateInfoMethod = cacheSerializer.loadMethod("emojiCreateInfoMethod");
            emojiUpdateInfoMethod = cacheSerializer.loadMethod("emojiUpdateInfoMethod");
            emojiAccPathMethod = cacheSerializer.loadMethod("emojiAccPathMethod");
            emojiCheckGifMethod = cacheSerializer.loadMethod("emojiCheckGifMethod");
            emojiFilePathMethod = cacheSerializer.loadMethod("emojiFilePathMethod");
            emojiDecodeDataMethod = cacheSerializer.loadMethod("emojiDecodeDataMethod");
            emojiDecodeManagerGetterMethod = cacheSerializer.loadMethod("emojiDecodeManagerGetterMethod");
            favoriteItemClass = cacheSerializer.loadClass("favoriteItemClass");
            favoriteItemConvertFromCursorMethod = cacheSerializer.loadMethod("favoriteItemConvertFromCursorMethod");
            favoriteServiceClass = cacheSerializer.loadClass("favoriteServiceClass");
            favoriteServiceResolverMethod = cacheSerializer.loadMethod("favoriteServiceResolverMethod");
            favoriteStorageGetterMethod = cacheSerializer.loadMethod("favoriteStorageGetterMethod");
            favoriteListMethod = cacheSerializer.loadMethod("favoriteListMethod");
            favoriteListNextMethod = cacheSerializer.loadMethod("favoriteListNextMethod");
            favoriteListCursorMethod = cacheSerializer.loadMethod("favoriteListCursorMethod");
            favoriteGetMethod = cacheSerializer.loadMethod("favoriteGetMethod");
            favoriteSendMethod = cacheSerializer.loadMethod("favoriteSendMethod");
            mmKernelClass = cacheSerializer.loadClass("mmKernelClass");
            coreStorageClass = cacheSerializer.loadClass("coreStorageClass");
            configStorageClass = cacheSerializer.loadClass("configStorageClass");
            sqliteDbWrapperClass = cacheSerializer.loadClass("sqliteDbWrapperClass");
            conversationDeleteMethod = cacheSerializer.loadMethod("conversationDeleteMethod");
            messageClearByTalkerMethod = cacheSerializer.loadMethod("messageClearByTalkerMethod");
            messageClearBatchMethod = cacheSerializer.loadMethod("messageClearBatchMethod");
            contactMuteStateMethod = cacheSerializer.loadMethod("contactMuteStateMethod");
            contactMuteEnableMethod = cacheSerializer.loadMethod("contactMuteEnableMethod");
            contactMuteDisableMethod = cacheSerializer.loadMethod("contactMuteDisableMethod");
            contactStorageGetterMethod = cacheSerializer.loadMethod("contactStorageGetterMethod");
            contactStorageQueryMethod = cacheSerializer.loadMethod("contactStorageQueryMethod");
            chatroomMuteServiceGetterMethod = cacheSerializer.loadMethod("chatroomMuteServiceGetterMethod");
            chatroomMuteBuildMethod = cacheSerializer.loadMethod("chatroomMuteBuildMethod");
            chatroomMuteSubmitMethod = cacheSerializer.loadMethod("chatroomMuteSubmitMethod");

            receiveCtor = DexFinderCtors.findFirstByArgCounts(receiveLuckyMoneyClass, 7, 10, 8);
            unionReceiveCtor = DexFinderCtors.findByArgCount(receiveLuckyMoneyUnionClass, 6);
            openCtor10 = DexFinderCtors.findByArgCount(openLuckyMoneyClass, 10);
            openCtor9 = DexFinderCtors.findByArgCount(openLuckyMoneyClass, 9);
            openCtor8 = DexFinderCtors.findByArgCount(openLuckyMoneyClass, 8);
            unionOpenCtor10 = DexFinderCtors.findByArgCount(openLuckyMoneyUnionClass, 10);
            unionOpenCtor9 = DexFinderCtors.findByArgCount(openLuckyMoneyUnionClass, 9);
            wishWxHbCtor = DexFinderCtors.findByArgCount(wishWxHbClass, 4);
            sendTextMsgCtorLong = findSendTextConstructor(sendTextMsgClass, long.class);
            sendTextMsgCtorObject = findSendTextConstructor(sendTextMsgClass, Object.class);
            restoreSendTextLocatorCacheState();
            if (localMessageClass == null && localMessageInsertMethod != null
                    && localMessageInsertMethod.getParameterTypes().length == 1) {
                localMessageClass = localMessageInsertMethod.getParameterTypes()[0];
            }
            localMessageCtor = DexFinderCtors.findLocalMessageConstructor(localMessageClass);
            if (localMessageCreateTimeMethod == null && localMessageInsertMethod != null) {
                localMessageCreateTimeMethod = findLocalMessageCreateTimeMethod(localMessageInsertMethod.getDeclaringClass());
            }
            voiceUploadCtor = DexFinderCtors.findByExactTypes(voiceUploadClass, String.class, int.class);
            voiceUploadCdnCtor = DexFinderCtors.findByExactTypes(voiceUploadClass, String.class, boolean.class);
            sendPatSceneCtor = findSendPatSceneCtor(sendPatSceneClass);
            coreStorageGetter = cacheSerializer.loadMethod("coreStorageGetter");
            groupMemberDisplayNameMethod = cacheSerializer.loadMethod("groupMemberDisplayNameMethod");
            addChatroomMemberClass = cacheSerializer.loadClass("addChatroomMemberClass");
            addChatroomMemberCtor = findAddChatroomMemberCtor(addChatroomMemberClass);
            inviteChatroomMemberClass = cacheSerializer.loadClass("inviteChatroomMemberClass");
            inviteChatroomMemberCtor = findInviteChatroomMemberCtor(inviteChatroomMemberClass);
            delChatroomMemberClass = cacheSerializer.loadClass("delChatroomMemberClass");
            delChatroomMemberCtor = findDelChatroomMemberCtor(delChatroomMemberClass);
            revokeMsgClass = cacheSerializer.loadClass("revokeMsgClass");
            revokeMsgCtor = findRevokeMsgCtor(revokeMsgClass);
            uploadDeviceStepClass = cacheSerializer.loadClass("uploadDeviceStepClass");
            uploadDeviceStepCtor = findUploadDeviceStepCtor(uploadDeviceStepClass);
            addContactLabelClass = cacheSerializer.loadClass("addContactLabelClass");
            addContactLabelCtorString = DexFinderCtors.findByExactTypes(addContactLabelClass, String.class);
            addContactLabelCtorList = DexFinderCtors.findByExactTypes(addContactLabelClass, List.class);
            modifyContactLabelListClass = cacheSerializer.loadClass("modifyContactLabelListClass");
            modifyContactLabelListCtor = DexFinderCtors.findByExactTypes(modifyContactLabelListClass, java.util.LinkedList.class);
            snsUploadPackHelperClass = cacheSerializer.loadClass("snsUploadPackHelperClass");
            snsUploadManagerClass = cacheSerializer.loadClass("snsUploadManagerClass");
            snsUploadManagerGetterMethod = cacheSerializer.loadMethod("snsUploadManagerGetterMethod");
            snsSetContentMethod = cacheSerializer.loadMethod("snsSetContentMethod");
            snsSetSdkIdMethod = cacheSerializer.loadMethod("snsSetSdkIdMethod");
            snsSetSdkAppNameMethod = cacheSerializer.loadMethod("snsSetSdkAppNameMethod");
            snsAddImageMethod = cacheSerializer.loadMethod("snsAddImageMethod");
            // A bad optional video descriptor must not invalidate unrelated cached APIs.
            boolean cacheInvalidBeforeSnsVideo = cacheDescriptorInvalid;
            snsAddVideoMethod = cacheSerializer.loadMethod("snsAddVideoMethod");
            cacheDescriptorInvalid = cacheInvalidBeforeSnsVideo;
            boolean snsVideoLocatorVersionCurrent = SNS_VIDEO_LOCATOR_VERSION.equals(
                    cachePrefs.getString(SNS_VIDEO_LOCATOR_VERSION_KEY, ""));
            if (snsAddVideoMethod != null
                    && !isSnsAddVideoMethod(snsUploadPackHelperClass, snsAddVideoMethod)) {
                snsAddVideoMethod = null;
            }
            snsVideoLocatorResolved = snsVideoLocatorVersionCurrent && snsAddVideoMethod != null;
            if (!snsVideoLocatorResolved && snsUploadPackHelperClass != null) {
                Method found = findSnsAddVideoMethod(snsUploadPackHelperClass);
                if (found != null) {
                    snsAddVideoMethod = found;
                    SharedPreferences.Editor videoLocatorEditor = cachePrefs.edit();
                    cacheSerializer.putMethod(videoLocatorEditor, "snsAddVideoMethod", found);
                    videoLocatorEditor.putString(
                            SNS_VIDEO_LOCATOR_VERSION_KEY, SNS_VIDEO_LOCATOR_VERSION);
                    if (!videoLocatorEditor.commit()) {
                        DexFinderLog.detail(VERBOSE, "朋友圈视频定位缓存写入失败");
                    }
                }
            }
            snsCommitMethod = cacheSerializer.loadMethod("snsCommitMethod");
            snsShareAppMsgMethod = cacheSerializer.loadMethod("snsShareAppMsgMethod");
            snsUploadCheckMethod = cacheSerializer.loadMethod("snsUploadCheckMethod");
            chatPageStartMethod = cacheSerializer.loadMethod("chatPageStartMethod");
            chatPageFragmentEnterMethod = cacheSerializer.loadMethod("chatPageFragmentEnterMethod");
            chatPageFragmentExitMethod = cacheSerializer.loadMethod("chatPageFragmentExitMethod");
            chatFooterSendClickMethod = cacheSerializer.loadMethod("chatFooterSendClickMethod");
            applyOptionalCacheVersionsIfNeeded();
            return !cacheDescriptorInvalid;
        } catch (Throwable e) {
            DexFinderLog.detail(VERBOSE, "读取缓存失败，重新解析: " + e.getMessage());
            return false;
        }
    }

    private void resetCacheForRuntimeKey() {
        try {
            cachePrefs.edit()
                    .clear()
                    .putString(CACHE_KEY, runtimeCacheKey)
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    private Constructor<?> findSendImageAsyncParamsCtor(Class<?> clazz) {
        if (clazz == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(clazz)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != 5) continue;
            if (params[0] == String.class
                    && (params[1] == int.class || params[1] == Integer.class)
                    && params[2] == String.class
                    && params[3] == String.class
                    && params[4] != null
                    && !params[4].isPrimitive()) {
                return KavaReflector.accessible(ctor);
            }
        }
        return null;
    }

    private boolean isSendImageAppInfoClass(Class<?> clazz) {
        if (clazz == null || KavaReflector.findConstructor(clazz) == null) return false;
        if (hasDirectImageAppInfoFields(clazz)) return true;
        boolean hasOffsetField = false;
        for (Field field : KavaReflector.declaredFields(clazz)) {
            if (!KavaReflector.isStatic(field)
                    && (field.getType() == int.class || field.getType() == Integer.class)) {
                hasOffsetField = true;
                break;
            }
        }
        if (!hasOffsetField) return false;
        return findIndexedSetter(clazz) != null;
    }

    private boolean hasDirectImageAppInfoFields(Class<?> clazz) {
        int strings = 0;
        int ints = 0;
        int longs = 0;
        int objects = 0;
        for (Field field : KavaReflector.declaredFields(clazz)) {
            if (KavaReflector.isStatic(field)) continue;
            Class<?> type = field.getType();
            if (type == String.class) strings++;
            else if (type == int.class || type == Integer.class) ints++;
            else if (type == long.class || type == Long.class) longs++;
            else if (!type.isPrimitive()) objects++;
        }
        return strings == 5 && ints == 1 && longs == 1 && objects == 0;
    }

    private Method findIndexedSetter(Class<?> clazz) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            for (Method method : KavaReflector.declaredMethods(current)) {
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 2
                        && (params[0] == int.class || params[0] == Integer.class)
                        && params[1] == Object.class) {
                    if ("set".equals(method.getName())) {
                        return KavaReflector.accessible(method);
                    }
                }
            }
            current = current.getSuperclass();
        }
        current = clazz;
        while (current != null && current != Object.class) {
            for (Method method : KavaReflector.declaredMethods(current)) {
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 2
                        && (params[0] == int.class || params[0] == Integer.class)
                        && params[1] == Object.class) {
                    return KavaReflector.accessible(method);
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private boolean isImageCdnTaskClass(Class<?> clazz) {
        if (clazz == null) return false;
        return KavaReflector.findFieldRecursive(clazz, "field_mediaId") != null
                && KavaReflector.findFieldRecursive(clazz, "field_fileId") != null
                && KavaReflector.findFieldRecursive(clazz, "field_aesKey") != null
                && KavaReflector.findFieldRecursive(clazz, "field_fullpath") != null
                && KavaReflector.findFieldRecursive(clazz, "field_fileType") != null;
    }

    public boolean isMarsCdnReady() {
        return marsCdnManagerClass != null
                && marsCdnDownloadRequestClass != null
                && marsCdnDownloadCallbackClass != null
                && marsCdnStartDownloadMethod != null;
    }

    private Method findPatCreatePairMethod(Class<?> owner) {
        if (owner == null) return null;
        for (Method method : KavaReflector.declaredMethods(owner)) {
            if (DexFinderPredicates.isPatCreatePairMethod(method)) {
                return KavaReflector.accessible(method);
            }
        }
        return null;
    }

    private Method findPatSuffixMethod(Class<?> owner) {
        if (owner == null) return null;
        for (Method method : KavaReflector.declaredMethods(owner)) {
            if (DexFinderPredicates.isPatSuffixMethod(method)) {
                return KavaReflector.accessible(method);
            }
        }
        return null;
    }

    private Method findPatCanSendMethod(Class<?> owner) {
        if (owner == null) return null;
        for (Method method : KavaReflector.declaredMethods(owner)) {
            if (DexFinderPredicates.isPatCanSendMethod(method)) {
                return KavaReflector.accessible(method);
            }
        }
        return null;
    }

    private boolean isSendPatSceneClass(Class<?> clazz) {
        return findSendPatSceneCtor(clazz) != null;
    }

    private Constructor<?> findSendPatSceneCtor(Class<?> clazz) {
        if (clazz == null) return null;
        Constructor<?> ctor = DexFinderCtors.findByExactTypes(clazz, Pair.class, String.class, String.class, int.class);
        if (ctor != null) return ctor;
        return DexFinderCtors.findByExactTypes(clazz, Pair.class, String.class, String.class, Integer.class);
    }

    private Constructor<?> findInviteChatroomMemberCtor(Class<?> clazz) {
        if (clazz == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(clazz)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != 4) continue;
            if (params[0] != String.class) continue;
            if (!List.class.isAssignableFrom(params[1])) continue;
            if (params[2] != int.class && params[2] != Integer.class) continue;
            return KavaReflector.accessible(ctor);
        }
        return null;
    }

    private Constructor<?> findAddChatroomMemberCtor(Class<?> clazz) {
        if (clazz == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(clazz)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != 4) continue;
            if (params[0] != String.class) continue;
            if (!List.class.isAssignableFrom(params[1])) continue;
            if (params[2] != String.class) continue;
            return KavaReflector.accessible(ctor);
        }
        return null;
    }

    private Constructor<?> findDelChatroomMemberCtor(Class<?> clazz) {
        if (clazz == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(clazz)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != 3) continue;
            if (params[0] != String.class) continue;
            if (!List.class.isAssignableFrom(params[1])) continue;
            if (params[2] != int.class && params[2] != Integer.class) continue;
            return KavaReflector.accessible(ctor);
        }
        return null;
    }

    private Method findSendFileAppMsgMethod(Class<?> clazz) {
        if (clazz == null) return null;
        try {
            for (Method method : KavaReflector.declaredMethods(clazz)) {
                if (DexFinderPredicates.isSendFileAppMsgMethod(method)) return method;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private boolean isEmojiGetByMd5Method(Method method) {
        if (method == null || !DexFinderPredicates.isEmojiInfoClass(method.getReturnType())) return false;
        Class<?>[] params = method.getParameterTypes();
        return params.length == 1 && params[0] == String.class;
    }

    private boolean isTransferOperationClass(Class<?> clazz) {
        if (clazz == null) return false;
        if (!DexFinderPredicates.hasTransferOperationCtor(clazz)) return false;
        try {
            Object instance = newTransferProbe(clazz);
            if (instance == null) return false;
            Method uri = KavaReflector.findDeclaredMethod(clazz, "getUri");
            if (uri == null) throw new NoSuchMethodException("getUri");
            Object value = KavaReflector.invoke(uri, instance);
            return "/cgi-bin/mmpay-bin/transferoperation".equals(value);
        } catch (Throwable ignored) {
            return "com.tencent.mm.plugin.remittance.model.n0".equals(clazz.getName());
        }
    }

    private boolean isSnsUploadPackHelperClass(Class<?> clazz) {
        if (clazz == null) return false;
        boolean hasCtor = false;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(clazz)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length == 2 && DexFinderPredicates.isIntClass(params[0])
                    && Context.class.isAssignableFrom(params[1])) {
                hasCtor = true;
                break;
            }
        }
        if (!hasCtor) return false;

        boolean hasCommit = false;
        boolean hasAddImage = false;
        int chainStringMethods = 0;
        for (Method method : KavaReflector.declaredMethods(clazz)) {
            Class<?>[] params = method.getParameterTypes();
            if (params.length == 0 && DexFinderPredicates.isIntClass(method.getReturnType())) {
                hasCommit = true;
            } else if (params.length == 2
                    && method.getReturnType() == boolean.class
                    && params[0] == String.class
                    && params[1] == String.class) {
                hasAddImage = true;
            } else if (params.length == 1
                    && method.getReturnType() == clazz
                    && params[0] == String.class) {
                chainStringMethods++;
            }
        }
        return hasCommit && hasAddImage && chainStringMethods >= 2;
    }

    private boolean isSnsUploadManagerClass(Class<?> clazz) {
        if (clazz == null) return false;
        boolean hasCheckPost = false;
        boolean hasListenerMethod = false;
        for (Method method : KavaReflector.declaredMethods(clazz)) {
            Class<?>[] params = method.getParameterTypes();
            if (params.length == 0 && method.getReturnType() == void.class) {
                hasCheckPost = true;
            }
            if (params.length == 1 && method.getReturnType() == void.class
                    && !params[0].isPrimitive()
                    && params[0].getName().startsWith("com.tencent.mm.plugin.sns.model.")) {
                hasListenerMethod = true;
            }
        }
        return hasCheckPost && hasListenerMethod;
    }

    private Method findSnsUploadManagerGetter(Class<?> managerClass) {
        if (managerClass == null) return null;
        try {
            List<MethodData> methods = dexKit.findMethod(
                    DexFinderMatchers.methodUsingStrings("getSnsUploadManager"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (!KavaReflector.isStatic(method)) continue;
                    if (method.getParameterTypes().length != 0) continue;
                    if (method.getReturnType() != managerClass) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Method findSnsHelperChainMethod(String marker) {
        if (snsUploadPackHelperClass == null) return null;
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(marker));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (method.getDeclaringClass() != snsUploadPackHelperClass) continue;
                    if (method.getReturnType() != snsUploadPackHelperClass) continue;
                    Class<?>[] params = method.getParameterTypes();
                    if (params.length != 1 || params[0] != String.class) continue;
                    return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Method findSnsAddImageMethod(Class<?> helperClass) {
        if (helperClass == null) return null;
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings("addImageMediaObjByPath"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (method.getDeclaringClass() != helperClass) continue;
                    if (method.getReturnType() != boolean.class) continue;
                    Class<?>[] params = method.getParameterTypes();
                    if (params.length == 2 && params[0] == String.class && params[1] == String.class) {
                        return KavaReflector.accessible(method);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        for (Method method : KavaReflector.declaredMethods(helperClass)) {
            if (method.getReturnType() != boolean.class) continue;
            Class<?>[] params = method.getParameterTypes();
            if (params.length == 2 && params[0] == String.class && params[1] == String.class) {
                return KavaReflector.accessible(method);
            }
        }
        return null;
    }

    private Method findSnsAddVideoMethod(Class<?> helperClass) {
        snsVideoLocatorResolved = false;
        if (helperClass == null) return null;
        LinkedHashSet<Method> candidates = new LinkedHashSet<>();
        boolean anchorsComplete = true;
        for (String anchor : new String[]{"addSightObjectByPath", "produceSightByPath"}) {
            try {
                List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(anchor));
                if (methods == null) {
                    anchorsComplete = false;
                    continue;
                }
                for (MethodData data : methods) {
                    try {
                        Method method = data.getMethodInstance(classLoader);
                        if (isSnsAddVideoMethod(helperClass, method)) candidates.add(method);
                    } catch (Throwable ignored) {
                        anchorsComplete = false;
                    }
                }
            } catch (Throwable ignored) {
                anchorsComplete = false;
            }
        }
        Method selected = SnsVideoLocatorSupport.selectSingleCandidate(anchorsComplete, candidates);
        if (selected == null) {
            DexFinderLog.detail(VERBOSE, "朋友圈视频helper定位拒绝: " + SnsVideoLocatorSupport.rejectionReason(
                    anchorsComplete, candidates.size()));
            return null;
        }
        Method found = KavaReflector.accessible(selected);
        snsVideoLocatorResolved = isSnsAddVideoMethod(helperClass, found);
        return snsVideoLocatorResolved ? found : null;
    }

    private boolean isSnsAddVideoMethod(Class<?> helperClass, Method method) {
        return h.Hchat.hooks.api.sns.SnsVideoRequestArguments
                .isCompatibleMethod(helperClass, method);
    }

    private Method findSnsCommitMethod(Class<?> helperClass) {
        if (helperClass == null) return null;
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings("commit sns info ret %d"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (method.getDeclaringClass() != helperClass) continue;
                    if (!DexFinderPredicates.isIntClass(method.getReturnType())) continue;
                    if (method.getParameterTypes().length == 0) return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        for (Method method : KavaReflector.declaredMethods(helperClass)) {
            if (method.getParameterTypes().length == 0 && DexFinderPredicates.isIntClass(method.getReturnType())) {
                return KavaReflector.accessible(method);
            }
        }
        return null;
    }

    private Method findSnsUploadCheckMethod(Class<?> managerClass) {
        if (managerClass == null) return null;
        try {
            List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings("checkPostInUI"));
            for (MethodData methodData : methods) {
                try {
                    Method method = methodData.getMethodInstance(classLoader);
                    if (method.getDeclaringClass() != managerClass) continue;
                    if (method.getReturnType() != void.class) continue;
                    if (method.getParameterTypes().length == 0) return KavaReflector.accessible(method);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        for (Method method : KavaReflector.declaredMethods(managerClass)) {
            if (method.getReturnType() == void.class && method.getParameterTypes().length == 0) {
                return KavaReflector.accessible(method);
            }
        }
        return null;
    }

    private Method findSnsShareAppMsgMethod(Class<?> managerClass) {
        if (managerClass == null) return null;
        for (Method method : KavaReflector.declaredMethods(managerClass)) {
            if (DexFinderPredicates.isSnsShareAppMsgMethod(method)) {
                return KavaReflector.accessible(method);
            }
        }
        return null;
    }

    private Object newTransferProbe(Class<?> clazz) {
        if (clazz == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(clazz)) {
            try {
                Class<?>[] params = ctor.getParameterTypes();
                if (!DexFinderPredicates.isTransferOperationCtorTypes(params)) continue;
                Object[] args = new Object[params.length];
                for (int i = 0; i < params.length; i++) {
                    if (params[i] == String.class) {
                        args[i] = "";
                    } else if (params[i] == int.class || params[i] == Integer.class) {
                        args[i] = 0;
                    } else if (params[i] == long.class || params[i] == Long.class) {
                        args[i] = 0L;
                    } else if (Map.class.isAssignableFrom(params[i])) {
                        args[i] = null;
                    } else {
                        args[i] = null;
                    }
                }
                args[3] = "confirm";
                return KavaReflector.newInstance(ctor, args);
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public boolean hasTransferOperationApi() {
        return transferOperationClass != null && DexFinderPredicates.hasTransferOperationCtor(transferOperationClass);
    }

    public boolean hasTransferQueryApi() {
        return DexFinderPredicates.isTransferQueryClass(transferQueryClass)
                && DexFinderPredicates.isTransferQueryResponseMethod(transferQueryResponseMethod, transferQueryClass);
    }

    public boolean hasVerifyUserApi() {
        return verifyUserClass != null && DexFinderPredicates.hasVerifyUserCtor(verifyUserClass);
    }

    public boolean hasRevokeMsgApi() {
        return revokeMsgCtor != null || findRevokeMsgCtor(revokeMsgClass) != null;
    }

    public boolean hasUploadDeviceStepApi() {
        return uploadDeviceStepCtor != null || findUploadDeviceStepCtor(uploadDeviceStepClass) != null;
    }

    public boolean hasContactLabelNetworkApi() {
        return (addContactLabelCtorString != null || addContactLabelCtorList != null)
                && (modifyContactLabelListCtor != null
                || DexFinderCtors.findByExactTypes(modifyContactLabelListClass, java.util.LinkedList.class) != null);
    }

    public boolean hasSnsUploadApi() {
        if (!isSnsUploadPackHelperClass(snsUploadPackHelperClass)) return false;
        if (!isSnsUploadManagerClass(snsUploadManagerClass)) return false;
        resolveSnsUploadMethods();
        return snsUploadManagerGetterMethod != null
                && snsShareAppMsgMethod != null
                && snsSetContentMethod != null
                && snsAddImageMethod != null
                && snsCommitMethod != null
                && snsUploadCheckMethod != null;
    }

    public boolean hasLocalMessageApi() {
        return localSystemMessageMethod != null
                || (localMessageInsertMethod != null
                && localMessageCreateTimeMethod != null
                && localMessageClass != null
                && localMessageCtor != null);
    }

    public boolean hasGroupSolitaireApi() {
        return groupSolitairePluginClass != null && groupSolitaireSendMethod != null;
    }

    private void saveCache() {
        if (cachePrefs == null || runtimeCacheKey.length() == 0) return;
        // P0/P1：只在整轮解析完成后校验并写缓存；中途的局部保存直接跳过。
        if (!resolvedAll) {
            DexFinderLog.detail(VERBOSE, "解析尚未完成，跳过缓存写入");
            return;
        }
        // P1：关键 locator 未全部就绪时不写任何快照，避免负缓存跨启动复用。
        if (!DexFinderCacheValidator.criticalValid(this, isSendTextRequestApiValid(), networkQueueLocatorResolved, receiveUnionLocatorResolved, openUnionLocatorResolved)) {
            h.Hchat.utils.HLog.e(TAG + " 关键 locator 未全部就绪，跳过缓存写入: " + DexFinderCacheValidator.criticalIssues(this, isSendTextRequestApiValid(), networkQueueLocatorResolved, receiveUnionLocatorResolved, openUnionLocatorResolved));
            return;
        }
        List<String> optionalIssues = DexFinderCacheValidator.optionalIssues(this);
        if (!optionalIssues.isEmpty()) {
            DexFinderLog.detail(VERBOSE, "可选 locator 未解析，不阻塞缓存: " + optionalIssues);
        }
        try {
            SharedPreferences.Editor editor = cachePrefs.edit().clear();
            editor.putString(CACHE_KEY, runtimeCacheKey);
            if (receiveUnionLocatorResolved && openUnionLocatorResolved) {
                editor.putString(RED_PACKET_UNION_LOCATOR_VERSION_KEY,
                        RED_PACKET_UNION_LOCATOR_VERSION);
            }
            if (networkQueueLocatorResolved) {
                editor.putString(NETWORK_QUEUE_LOCATOR_VERSION_KEY,
                        NETWORK_QUEUE_LOCATOR_VERSION);
            }
            editor.putString("addMsgClasses", cacheSerializer.joinClassNames(addMsgClasses));
            cacheSerializer.putClass(editor, "receiveLuckyMoneyClass", receiveLuckyMoneyClass);
            cacheSerializer.putClass(editor, "receiveLuckyMoneyUnionClass", receiveLuckyMoneyUnionClass);
            cacheSerializer.putClass(editor, "openLuckyMoneyClass", openLuckyMoneyClass);
            cacheSerializer.putClass(editor, "openLuckyMoneyUnionClass", openLuckyMoneyUnionClass);
            cacheSerializer.putClass(editor, "netQueueClass", netQueueClass);
            editor.putString("netQueueCandidateClasses", cacheSerializer.joinClassNames(netQueueCandidateClasses));
            editor.putString("packetBaseClasses", cacheSerializer.joinClassNames(packetBaseClasses));
            editor.putString("packetQueueClasses", cacheSerializer.joinClassNames(packetQueueClasses));
            editor.putString("fakePacketClasses", cacheSerializer.joinClassNames(fakePacketClasses));
            cacheSerializer.putClass(editor, "protobufBaseClass", protobufBaseClass);
            cacheSerializer.putClass(editor, "protobufRawReqClass", protobufRawReqClass);
            cacheSerializer.putClass(editor, "protobufGenericRespClass", protobufGenericRespClass);
            cacheSerializer.putClass(editor, "protobufConfigBuilderClass", protobufConfigBuilderClass);
            cacheSerializer.putClass(editor, "protobufReqRespClass", protobufReqRespClass);
            cacheSerializer.putClass(editor, "protobufCallbackClass", protobufCallbackClass);
            cacheSerializer.putClass(editor, "protobufNewSendMsgReqClass", protobufNewSendMsgReqClass);
            cacheSerializer.putClass(editor, "protobufOplogReqClass", protobufOplogReqClass);
            cacheSerializer.putClass(editor, "protobufOnGYNetEndClass", protobufOnGYNetEndClass);
            cacheSerializer.putClass(editor, "protobufNetSceneBaseClass", protobufNetSceneBaseClass);
            cacheSerializer.putMethod(editor, "protobufStaticDispatchMethod", protobufStaticDispatchMethod);
            cacheSerializer.putMethodList(editor, "protobufSceneEndMethods", protobufSceneEndMethods);
            cacheSerializer.putClass(editor, "wishWxHbClass", wishWxHbClass);
            cacheSerializer.putClass(editor, "ecsGiftTaskClass", ecsGiftTaskClass);
            cacheSerializer.putClass(editor, "ecsGiftServiceClass", ecsGiftServiceClass);
            cacheSerializer.putClass(editor, "ecsGiftMsgClass", ecsGiftMsgClass);
            cacheSerializer.putMethodList(editor, "msgDescTextMethods", msgDescTextMethods);
            cacheSerializer.putClass(editor, "sendTextMsgClass", sendTextMsgClass);
            saveSendTextLocatorCache(editor);
            cacheSerializer.putMethod(editor, "serviceGetterMethod", serviceGetterMethod);
            cacheSerializer.putMethodList(editor, "getContactAddMethods", getContactAddMethods);
            cacheSerializer.putMethodList(editor, "getContactServiceGetters", getContactServiceGetters);
            cacheSerializer.putMethod(editor, "sendImageMethod", sendImageMethod);
            cacheSerializer.putClass(editor, "sendImageAsyncParamsClass", sendImageAsyncParamsClass);
            cacheSerializer.putClass(editor, "sendImageCrossParamsClass", sendImageCrossParamsClass);
            cacheSerializer.putClass(editor, "sendImageAppInfoClass", sendImageAppInfoClass);
            cacheSerializer.putMethod(editor, "sendImageAsyncSubmitMethod", sendImageAsyncSubmitMethod);
            cacheSerializer.putClass(editor, "imageCdnTaskClass", imageCdnTaskClass);
            cacheSerializer.putMethod(editor, "imageCdnSubmitMethod", imageCdnSubmitMethod);
            cacheSerializer.putMethod(editor, "imageCdnServiceGetterMethod", imageCdnServiceGetterMethod);
            cacheSerializer.putClass(editor, "marsCdnManagerClass", marsCdnManagerClass);
            cacheSerializer.putClass(editor, "marsCdnDownloadRequestClass", marsCdnDownloadRequestClass);
            cacheSerializer.putClass(editor, "marsCdnDownloadCallbackClass", marsCdnDownloadCallbackClass);
            cacheSerializer.putMethod(editor, "marsCdnStartDownloadMethod", marsCdnStartDownloadMethod);
            cacheSerializer.putMethod(editor, "imageBestPathMethod", imageBestPathMethod);
            cacheSerializer.putMethod(editor, "imageStorageGetterMethod", imageStorageGetterMethod);
            cacheSerializer.putMethod(editor, "imageTokenPathMethod", imageTokenPathMethod);
            cacheSerializer.putMethod(editor, "sendFileMethod", sendFileMethod);
            cacheSerializer.putMethod(editor, "sendFileAttachDirMethod", sendFileAttachDirMethod);
            cacheSerializer.putMethod(editor, "sendFileAttachPathMethod", sendFileAttachPathMethod);
            cacheSerializer.putMethod(editor, "sendXmlAppMsgMethod", sendXmlAppMsgMethod);
            cacheSerializer.putMethod(editor, "appMsgParseMethod", appMsgParseMethod);
            cacheSerializer.putClass(editor, "groupSolitairePluginClass", groupSolitairePluginClass);
            cacheSerializer.putMethod(editor, "groupSolitaireSendMethod", groupSolitaireSendMethod);
            cacheSerializer.putMethod(editor, "localSystemMessageMethod", localSystemMessageMethod);
            cacheSerializer.putClass(editor, "localMessageClass", localMessageClass);
            cacheSerializer.putMethod(editor, "localMessageInsertMethod", localMessageInsertMethod);
            cacheSerializer.putMethod(editor, "localMessageCreateTimeMethod", localMessageCreateTimeMethod);
            cacheSerializer.putMethod(editor, "sendVideoMethod", sendVideoMethod);
            cacheSerializer.putClass(editor, "sendVideoTaskClass", sendVideoTaskClass);
            cacheSerializer.putMethod(editor, "videoPathMethod", videoPathMethod);
            cacheSerializer.putMethod(editor, "videoPathOwnerGetterMethod", videoPathOwnerGetterMethod);
            cacheSerializer.putClass(editor, "videoInfoClass", videoInfoClass);
            cacheSerializer.putMethod(editor, "videoInfoByFileNameMethod", videoInfoByFileNameMethod);
            cacheSerializer.putClass(editor, "transferOperationClass", transferOperationClass);
            cacheSerializer.putClass(editor, "transferQueryClass", transferQueryClass);
            cacheSerializer.putMethod(editor, "transferQueryResponseMethod", transferQueryResponseMethod);
            cacheSerializer.putClass(editor, "verifyUserClass", verifyUserClass);
            cacheSerializer.putMethod(editor, "contactCardXmlMethod", contactCardXmlMethod);
            cacheSerializer.putMethod(editor, "patDisplayTemplateMethod", patDisplayTemplateMethod);
            cacheSerializer.putClass(editor, "patExtensionClass", patExtensionClass);
            cacheSerializer.putMethod(editor, "patCreatePairMethod", patCreatePairMethod);
            cacheSerializer.putMethod(editor, "patSuffixMethod", patSuffixMethod);
            cacheSerializer.putMethod(editor, "patCanSendMethod", patCanSendMethod);
            cacheSerializer.putClass(editor, "sendPatSceneClass", sendPatSceneClass);
            cacheSerializer.putMethod(editor, "voiceStartRecordMethod", voiceStartRecordMethod);
            cacheSerializer.putMethod(editor, "voiceFullPathMethod", voiceFullPathMethod);
            cacheSerializer.putMethod(editor, "voiceMessagePathMethod", voiceMessagePathMethod);
            editor.putBoolean("voiceMessagePathLookupComplete", voiceMessagePathLookupComplete);
            cacheSerializer.putMethod(editor, "voiceFinishRecordMethod", voiceFinishRecordMethod);
            cacheSerializer.putMethod(editor, "voiceInfoQueryMethod", voiceInfoQueryMethod);
            cacheSerializer.putClass(editor, "voiceUploadClass", voiceUploadClass);
            cacheSerializer.putMethod(editor, "voicePlaybackStartMethod", voicePlaybackStartMethod);
            cacheSerializer.putMethod(editor, "voicePlaybackPauseMethod", voicePlaybackPauseMethod);
            cacheSerializer.putMethod(editor, "voicePlaybackResumeMethod", voicePlaybackResumeMethod);
            cacheSerializer.putMethod(editor, "voicePlaybackStopMethod", voicePlaybackStopMethod);
            cacheSerializer.putMethod(editor, "emojiSendMethod", emojiSendMethod);
            cacheSerializer.putMethod(editor, "emojiManagerSendMethod", emojiManagerSendMethod);
            cacheSerializer.putMethod(editor, "emojiGetByMd5Method", emojiGetByMd5Method);
            cacheSerializer.putMethod(editor, "emojiCreateInfoMethod", emojiCreateInfoMethod);
            cacheSerializer.putMethod(editor, "emojiUpdateInfoMethod", emojiUpdateInfoMethod);
            cacheSerializer.putMethod(editor, "emojiAccPathMethod", emojiAccPathMethod);
            cacheSerializer.putMethod(editor, "emojiCheckGifMethod", emojiCheckGifMethod);
            cacheSerializer.putMethod(editor, "emojiFilePathMethod", emojiFilePathMethod);
            cacheSerializer.putMethod(editor, "emojiDecodeDataMethod", emojiDecodeDataMethod);
            cacheSerializer.putMethod(editor, "emojiDecodeManagerGetterMethod", emojiDecodeManagerGetterMethod);
            cacheSerializer.putClass(editor, "favoriteItemClass", favoriteItemClass);
            cacheSerializer.putMethod(editor, "favoriteItemConvertFromCursorMethod", favoriteItemConvertFromCursorMethod);
            cacheSerializer.putClass(editor, "favoriteServiceClass", favoriteServiceClass);
            cacheSerializer.putMethod(editor, "favoriteServiceResolverMethod", favoriteServiceResolverMethod);
            cacheSerializer.putMethod(editor, "favoriteStorageGetterMethod", favoriteStorageGetterMethod);
            cacheSerializer.putMethod(editor, "favoriteListMethod", favoriteListMethod);
            cacheSerializer.putMethod(editor, "favoriteListNextMethod", favoriteListNextMethod);
            cacheSerializer.putMethod(editor, "favoriteListCursorMethod", favoriteListCursorMethod);
        cacheSerializer.putMethod(editor, "favoriteGetMethod", favoriteGetMethod);
        cacheSerializer.putMethod(editor, "favoriteSendMethod", favoriteSendMethod);
            cacheSerializer.putClass(editor, "mmKernelClass", mmKernelClass);
            cacheSerializer.putClass(editor, "coreStorageClass", coreStorageClass);
            cacheSerializer.putClass(editor, "configStorageClass", configStorageClass);
            cacheSerializer.putClass(editor, "sqliteDbWrapperClass", sqliteDbWrapperClass);
            cacheSerializer.putMethod(editor, "coreStorageGetter", coreStorageGetter);
            cacheSerializer.putMethod(editor, "conversationDeleteMethod", conversationDeleteMethod);
            cacheSerializer.putMethod(editor, "messageClearByTalkerMethod", messageClearByTalkerMethod);
            cacheSerializer.putMethod(editor, "messageClearBatchMethod", messageClearBatchMethod);
            cacheSerializer.putMethod(editor, "contactMuteStateMethod", contactMuteStateMethod);
            cacheSerializer.putMethod(editor, "contactMuteEnableMethod", contactMuteEnableMethod);
            cacheSerializer.putMethod(editor, "contactMuteDisableMethod", contactMuteDisableMethod);
            cacheSerializer.putMethod(editor, "contactStorageGetterMethod", contactStorageGetterMethod);
            cacheSerializer.putMethod(editor, "contactStorageQueryMethod", contactStorageQueryMethod);
            cacheSerializer.putMethod(editor, "chatroomMuteServiceGetterMethod", chatroomMuteServiceGetterMethod);
            cacheSerializer.putMethod(editor, "chatroomMuteBuildMethod", chatroomMuteBuildMethod);
            cacheSerializer.putMethod(editor, "chatroomMuteSubmitMethod", chatroomMuteSubmitMethod);
            cacheSerializer.putMethod(editor, "groupMemberDisplayNameMethod", groupMemberDisplayNameMethod);
            cacheSerializer.putClass(editor, "addChatroomMemberClass", addChatroomMemberClass);
            cacheSerializer.putClass(editor, "inviteChatroomMemberClass", inviteChatroomMemberClass);
            cacheSerializer.putClass(editor, "delChatroomMemberClass", delChatroomMemberClass);
            cacheSerializer.putClass(editor, "revokeMsgClass", revokeMsgClass);
            cacheSerializer.putClass(editor, "uploadDeviceStepClass", uploadDeviceStepClass);
            cacheSerializer.putClass(editor, "addContactLabelClass", addContactLabelClass);
            cacheSerializer.putClass(editor, "modifyContactLabelListClass", modifyContactLabelListClass);
            cacheSerializer.putClass(editor, "snsUploadPackHelperClass", snsUploadPackHelperClass);
            cacheSerializer.putClass(editor, "snsUploadManagerClass", snsUploadManagerClass);
            cacheSerializer.putMethod(editor, "snsUploadManagerGetterMethod", snsUploadManagerGetterMethod);
            cacheSerializer.putMethod(editor, "snsSetContentMethod", snsSetContentMethod);
            cacheSerializer.putMethod(editor, "snsSetSdkIdMethod", snsSetSdkIdMethod);
            cacheSerializer.putMethod(editor, "snsSetSdkAppNameMethod", snsSetSdkAppNameMethod);
            cacheSerializer.putMethod(editor, "snsAddImageMethod", snsAddImageMethod);
            cacheSerializer.putMethod(editor, "snsAddVideoMethod", snsAddVideoMethod);
            editor.putString(SNS_VIDEO_LOCATOR_VERSION_KEY,
                    snsVideoLocatorResolved && isSnsAddVideoMethod(snsUploadPackHelperClass, snsAddVideoMethod)
                            ? SNS_VIDEO_LOCATOR_VERSION : "");
            cacheSerializer.putMethod(editor, "snsCommitMethod", snsCommitMethod);
            cacheSerializer.putMethod(editor, "snsShareAppMsgMethod", snsShareAppMsgMethod);
            cacheSerializer.putMethod(editor, "snsUploadCheckMethod", snsUploadCheckMethod);
            cacheSerializer.putMethod(editor, "chatPageStartMethod", chatPageStartMethod);
            cacheSerializer.putMethod(editor, "chatPageFragmentEnterMethod", chatPageFragmentEnterMethod);
            cacheSerializer.putMethod(editor, "chatPageFragmentExitMethod", chatPageFragmentExitMethod);
            cacheSerializer.putMethod(editor, "chatFooterSendClickMethod", chatFooterSendClickMethod);
            editor.putBoolean(LOCATOR_WISH_COMPLETE, wishLocatorResolved);
            editor.putBoolean(LOCATOR_PACKET_COMPLETE, packetCompatLocatorResolved);
            editor.putBoolean(LOCATOR_ECS_COMPLETE, ecsGiftLocatorResolved);
            editor.putBoolean(LOCATOR_MSG_DESC_COMPLETE, msgDescLocatorResolved);
            editor.putBoolean(LOCATOR_PROTOBUF_COMPLETE, protobufLocatorResolved);
            boolean snapshotReady = !cacheDescriptorInvalid && DexFinderCacheValidator.criticalValid(this, isSendTextRequestApiValid(), networkQueueLocatorResolved, receiveUnionLocatorResolved, openUnionLocatorResolved);
            editor.putString(CACHE_SNAPSHOT_VERSION_KEY,
                    snapshotReady ? CACHE_SNAPSHOT_VERSION : "");
            editor.putString(CACHE_MANIFEST,
                    snapshotReady ? DexFinderCacheValidator.manifest(runtimeCacheKey) : "");
            editor.putBoolean(CACHE_COMPLETE, snapshotReady);
            DexCacheGroups.writeVersions(editor, staleCacheGroups);
            if (!editor.commit()) {
                h.Hchat.utils.HLog.e(TAG + " 保存解析缓存失败: commit=false");
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " 保存缓存失败: " + e.getMessage(), e);
        }
    }

    // ============ 伪造/分裂红包与网络包兼容 ============
    private void resolvePacketCompatClasses() {
        if (packetCompatLocatorResolved) return;
        try {
            packetBaseClasses.clear();
            packetQueueClasses.clear();
            fakePacketClasses.clear();

            DexFinderCandidates.collectClassCandidates(dexKit, classLoader, packetBaseClasses, 10,
                    new String[][]{{"MicroMsg.NetSceneBase"}});
            DexFinderCandidates.collectClassCandidates(dexKit, classLoader, packetQueueClasses, 10,
                    new String[][]{{"doSceneImp mmcgi"}});
            DexFinderCandidates.collectClassCandidates(dexKit, classLoader, fakePacketClasses, 10,
                    new String[][]{
                            {"/cgi-bin/mmpay-bin/requestwxhb"},
                            {"NetScenePrepareLuckyMoney"},
                            {"sendMsgXml"}
                    });

            DexFinderLog.detail(VERBOSE, "包兼容类: base=" + packetBaseClasses.size()
                    + " queue=" + packetQueueClasses.size()
                    + " fake=" + fakePacketClasses.size());
            packetCompatLocatorResolved = true;
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolvePacketCompat 失败: " + e.getMessage(), e);
        }
    }

    private Class<?> findSqliteWrapperBySingleAnchor() {
        try {
            java.util.List<ClassData> classes = dexKit.findClass(
                    DexFinderMatchers.classUsingStrings("MicroMsg.SqliteDB"));
            for (ClassData cd : classes) {
                Class<?> cl;
                try {
                    cl = KavaReflector.loadClass(cd.getName(), classLoader);
                } catch (Throwable ignored) {
                    continue;
                }
                if (DexFinderCtors.hasSqliteMutationShape(cl)) return cl;
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " 单锚点定位 sqlite wrapper 失败: " + e.getMessage(), e);
        }
        return null;
    }

    private Constructor<?> findRevokeMsgCtor(Class<?> cl) {
        if (cl == null || localMessageClass == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(cl)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != 3) continue;
            if (!params[0].isAssignableFrom(localMessageClass)
                    && !localMessageClass.isAssignableFrom(params[0])) {
                continue;
            }
            if (params[1] != String.class || params[2] != String.class) continue;
            return KavaReflector.accessible(ctor);
        }
        return null;
    }

    private Constructor<?> findUploadDeviceStepCtor(Class<?> cl) {
        if (cl == null) return null;
        for (Constructor<?> ctor : KavaReflector.declaredConstructors(cl)) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length != 7) continue;
            if (params[0] != String.class || params[1] != String.class) continue;
            if (params[2] != int.class || params[3] != int.class || params[4] != int.class) continue;
            if (params[5] != String.class || params[6] != int.class) continue;
            return KavaReflector.accessible(ctor);
        }
        return null;
    }

    public void resolveGroupSolitaireApi() {
        if (ensureSnapshotLoaded()) return;
        try {
            if (groupSolitaireSendMethod != null && groupSolitairePluginClass != null) return;
            List<Class<?>> candidates = new ArrayList<>();
            DexFinderCandidates.collectSendTextClassCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"sendGroupSolitatire() content ret:%s", "PluginGroupSolitaire"},
                            {"GroupSolitaire", "sendGroupSolitatire"},
                            {"solitaire_info", "PluginGroupSolitaire"}
                    });
            DexFinderCandidates.collectSendTextMethodOwnerCandidates(dexKit, classLoader, candidates, 20,
                    new String[][]{
                            {"sendGroupSolitatire() content ret:%s", "PluginGroupSolitaire"},
                            {"sendGroupSolitatire"}
                    });
            for (Class<?> candidate : candidates) {
                Method method = findGroupSolitaireSendMethod(candidate);
                if (method == null) continue;
                groupSolitairePluginClass = candidate;
                groupSolitaireSendMethod = method;
                break;
            }
            DexFinderLog.detail(VERBOSE, "接龙发送API: "
                    + (groupSolitairePluginClass != null ? groupSolitairePluginClass.getName() : "null")
                    + " method=" + DexFinderLog.methodName(groupSolitaireSendMethod));
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveGroupSolitaireApi 失败: " + e.getMessage(), e);
        }
    }

    private Method findGroupSolitaireSendMethod(Class<?> cl) {
        if (cl == null) return null;
        for (Method method : KavaReflector.declaredMethods(cl)) {
            Class<?>[] params = method.getParameterTypes();
            if (params.length != 6) continue;
            if (params[0] != String.class || params[1] != String.class) continue;
            if (!params[2].getName().equals("jh2.a")
                    || !params[3].getName().equals("jh2.a")
                    || !params[4].getName().equals("jh2.a")) {
                continue;
            }
            if (params[5] != boolean.class && params[5] != Boolean.class) continue;
            return KavaReflector.accessible(method);
        }
        return null;
    }

    private Method findLocalMessageCreateTimeMethod(Class<?> owner) {
        if (owner == null) return null;
        Method fallback = null;
        for (Method method : KavaReflector.declaredMethods(owner)) {
            if (!DexFinderPredicates.isLocalMessageCreateTimeMethod(method)) continue;
            if ("m".equals(method.getName())) {
                return KavaReflector.accessible(method);
            }
            if (fallback == null) {
                fallback = KavaReflector.accessible(method);
            }
        }
        return fallback;
    }

    private Method findKnownMessageCreateTimeMethod() {
        try {
            Class<?> clazz = KavaReflector.loadClass("w41.ba", classLoader);
            if (clazz == null) return null;
            for (Method method : KavaReflector.declaredMethods(clazz)) {
                if ("o".equals(method.getName()) && DexFinderPredicates.isLocalMessageCreateTimeMethod(method)) {
                    return KavaReflector.accessible(method);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void collectAppMsgLogicCandidates(List<Class<?>> out, int maxCount, String[][] anchors) {
        if (out == null || anchors == null) return;
        for (String[] anchor : anchors) {
            try {
                List<MethodData> methods = dexKit.findMethod(DexFinderMatchers.methodUsingStrings(anchor));
                int max = Math.min(methods.size(), maxCount);
                for (int i = 0; i < max; i++) {
                    try {
                        Class<?> cl = KavaReflector.loadClass(methods.get(i).getClassName(), classLoader);
                        if (findSendFileAppMsgMethod(cl) != null && !out.contains(cl)) {
                            out.add(cl);
                        }
                    } catch (Throwable ignored) {}
                }
                if (!out.isEmpty()) return;
            } catch (Throwable ignored) {}
        }
    }

    private void addNetQueueCandidate(Class<?> cl) {
        if (cl != null && !netQueueCandidateClasses.contains(cl)) {
            netQueueCandidateClasses.add(cl);
        }
    }

    // ============ Protobuf 通用抓包/发包 ============
    // ============ ECS 礼物静默处理 ============
    private void resolveEcsGiftApi() {
        if (ecsGiftLocatorResolved) return;
        if (ecsGiftTaskClass != null && ecsGiftServiceClass != null && ecsGiftMsgClass != null) {
            ecsGiftLocatorResolved = true;
            return;
        }
        try {
            for (MethodData md : dexKit.findMethod(DexFinderMatchers.methodUsingStrings("updateGiftMsgByCgi"))) {
                Class<?> task = KavaReflector.loadClass(md.getClassName(), classLoader);
                if (task == null) continue;
                for (Constructor<?> ctor : KavaReflector.declaredConstructors(task)) {
                    Class<?>[] ps = ctor.getParameterTypes();
                    if (ps == null || ps.length != 2) continue;
                    Class<?> msg = null;
                    Class<?> svc = null;
                    for (Class<?> pt : ps) {
                        if (pt.getName() != null && pt.getName().startsWith("com.tencent.mm.storage.")) msg = pt;
                        else svc = pt;
                    }
                    if (msg == null || svc == null) continue;
                    ecsGiftTaskClass = task;
                    ecsGiftServiceClass = svc;
                    ecsGiftMsgClass = msg;
                    h.Hchat.utils.HLog.i(TAG + " ECS礼物静默类: task="
                            + task.getName() + " svc=" + svc.getName()
                            + " msg=" + msg.getName());
                    return;
                }
            }
            // 8.0.80 已确认：task=w20.j1，service=w20.k1，msg=com.tencent.mm.storage.f9。
            // 字符串查询失败时直接按构造器 (service, msg) 兜底。
            Class<?> knownTask = KavaReflector.loadClass("w20.j1", classLoader);
            Class<?> knownService = KavaReflector.loadClass("w20.k1", classLoader);
            Class<?> knownMsg = KavaReflector.loadClass("com.tencent.mm.storage.f9", classLoader);
            if (knownTask != null && knownService != null && knownMsg != null
                    && KavaReflector.findConstructor(knownTask, knownService, knownMsg) != null) {
                ecsGiftTaskClass = knownTask;
                ecsGiftServiceClass = knownService;
                ecsGiftMsgClass = knownMsg;
                h.Hchat.utils.HLog.i(TAG + " ECS礼物静默类(已知): task="
                        + knownTask.getName() + " svc=" + knownService.getName()
                        + " msg=" + knownMsg.getName());
                return;
            }
            h.Hchat.utils.HLog.e(TAG + " ECS礼物静默类未定位到");
            ecsGiftLocatorResolved = true;
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveEcsGiftApi 失败: " + e.getMessage(), e);
        }
    }

    private void resolveProtobufPacketApi() {
        if (protobufLocatorResolved) return;
        try {
            if (protobufBaseClass == null) protobufBaseClass = findProtobufBaseClass();
            Class<?> protoBase = protobufBaseClass;
            if (protoBase == null) {
                protobufLocatorResolved = true;
                return;
            }
            if (protobufRawReqClass == null) protobufRawReqClass = findRawReqClass();
            if (protobufNewSendMsgReqClass == null) protobufNewSendMsgReqClass = findNewSendMsgReqClass(protoBase);
            if (protobufOplogReqClass == null) protobufOplogReqClass = findOplogReqClass(protoBase);
            if (protobufGenericRespClass == null) protobufGenericRespClass = findGenericRespClass();
            if (protobufConfigBuilderClass == null) protobufConfigBuilderClass = findConfigBuilderClass(protoBase);
            if (protobufNetSceneBaseClass == null) protobufNetSceneBaseClass = findProtobufNetSceneBaseClass();
            if (protobufCallbackClass != null && !protobufCallbackClass.isInterface()) {
                protobufCallbackClass = null;
                protobufStaticDispatchMethod = null;
            }
            if (protobufReqRespClass == null || protobufCallbackClass == null) resolveProtobufCallbackApi();
            if (protobufOnGYNetEndClass == null) protobufOnGYNetEndClass = findOnGYNetEndClass();
            if (protobufReqRespClass == null) protobufReqRespClass = findReqRespClassFromConfigBuilder();
            resolveProtobufDispatchApi();
            if (protobufSceneEndMethods == null || protobufSceneEndMethods.isEmpty()) {
                protobufSceneEndMethods = findProtobufSceneEndMethods();
            }
            DexFinderLog.detail(VERBOSE, "Protobuf包API: raw=" + DexFinderLog.className(protobufRawReqClass)
                    + " sendMsg=" + DexFinderLog.className(protobufNewSendMsgReqClass)
                    + " oplog=" + DexFinderLog.className(protobufOplogReqClass)
                    + " resp=" + DexFinderLog.className(protobufGenericRespClass)
                    + " builder=" + DexFinderLog.className(protobufConfigBuilderClass)
                    + " reqResp=" + DexFinderLog.className(protobufReqRespClass)
                    + " cb=" + DexFinderLog.className(protobufCallbackClass)
                    + " gy=" + DexFinderLog.className(protobufOnGYNetEndClass)
                    + " scene=" + DexFinderLog.className(protobufNetSceneBaseClass)
                    + " dispatch=" + DexFinderLog.methodName(protobufStaticDispatchMethod)
                    + " sceneEnd=" + (protobufSceneEndMethods == null ? 0 : protobufSceneEndMethods.size()));
            protobufLocatorResolved = true;
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " resolveProtobufPacketApi 失败: " + e.getMessage(), e);
        }
    }

    private Class<?> findProtobufBaseClass() {
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            cm.usingEqStrings("Cannot use this method");
            MethodsMatcher methods = new MethodsMatcher();
            methods.add(new MethodMatcher().name("op").paramTypes("int", "java.lang.Object[]"));
            cm.methods(methods);
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (cl != null) return cl;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Class<?> findRawReqClass() {
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            cm.fieldCount(1);
            cm.addFieldForType(byte[].class);
            cm.addMethod(new MethodMatcher().name("<init>").paramTypes("byte[]"));
            cm.addMethod(new MethodMatcher().name("toByteArray").returnType("byte[]"));
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (KavaReflector.findConstructor(cl, byte[].class) != null
                            && KavaReflector.findMethod(cl, "toByteArray") != null) {
                        return cl;
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Class<?> findOplogReqClass(Class<?> protoBase) {
        if (protoBase == null) return null;
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            cm.superClass(protoBase.getName());
            cm.usingStrings("/cgi-bin/micromsg-bin/oplog");
            cm.fieldCount(1);
            cm.addMethod(new MethodMatcher().name("op").paramTypes("int", "java.lang.Object[]"));
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (cl != null && protoBase.isAssignableFrom(cl)) return cl;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            MethodsMatcher methods = new MethodsMatcher();
            methods.add(new MethodMatcher().name("getFuncId").returnType(int.class).usingNumbers(681));
            methods.add(new MethodMatcher().name("toProtoBuf").returnType(byte[].class));
            cm.methods(methods);
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> wrapper = KavaReflector.loadClass(cd.getName(), classLoader);
                    for (java.lang.reflect.Field field : KavaReflector.declaredFields(wrapper)) {
                        Class<?> type = field.getType();
                        if (type != null
                                && type != int.class
                                && type != Integer.class
                                && protoBase.isAssignableFrom(type)) {
                            return type;
                        }
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Class<?> findNewSendMsgReqClass(Class<?> protoBase) {
        Class<?> wrapperBase = protobufRawReqClass != null ? protobufRawReqClass.getSuperclass() : null;
        if (wrapperBase == null) return null;
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            cm.superClass(wrapperBase.getName());
            cm.fieldCount(2);
            cm.addFieldForType(int.class);
            cm.addFieldForType(java.util.LinkedList.class);
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (cl != null && hasParseFromMethod(cl)) return cl;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        try {
            FindClass fc = DexFinderMatchers.classUsingStrings("/cgi-bin/micromsg-bin/newsendmsg");
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (cl != null
                            && protoBase.isAssignableFrom(cl)
                            && hasParseFromMethod(cl)) {
                        return cl;
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private boolean hasParseFromMethod(Class<?> cl) {
        return KavaReflector.findMethodRecursive(cl, "parseFrom", byte[].class) != null;
    }

    public Class<?> findNativeNetSceneClass(String uri, int cgiId) {
        if (uri == null || uri.length() == 0 || cgiId <= 0) return null;
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            cm.usingStrings(uri);
            MethodsMatcher methods = new MethodsMatcher();
            methods.add(new MethodMatcher().name("getType").returnType(int.class).usingNumbers(cgiId));
            cm.methods(methods);
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                if (DexFinderPredicates.isNativeNetSceneCandidate(cl, cgiId, protobufNetSceneBaseClass)) {
                    DexFinderLog.detail(VERBOSE, "原生NetScene定位: uri=" + uri + " type=" + cgiId + " class=" + cl.getName());
                    return cl;
                }
            }
        } catch (Throwable ignored) {}

        try {
            FindMethod fm = DexFinderMatchers.methodUsingStrings(uri);
            for (MethodData md : dexKit.findMethod(fm)) {
                Class<?> cl = KavaReflector.loadClass(md.getClassName(), classLoader);
                if (DexFinderPredicates.isNativeNetSceneCandidate(cl, cgiId, protobufNetSceneBaseClass)) {
                    DexFinderLog.detail(VERBOSE, "原生NetScene定位: uri=" + uri + " type=" + cgiId + " class=" + cl.getName());
                    return cl;
                }
            }
        } catch (Throwable e) {
            h.Hchat.utils.HLog.e(TAG + " findNativeNetSceneClass 失败: uri=" + uri + " type=" + cgiId + " | " + e.getMessage(), e);
        }
        return null;
    }

    private Class<?> findGenericRespClass() {
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            cm.fieldCount(0, 1);
            cm.addMethod(new MethodMatcher().name("<init>"));
            cm.addMethod(new MethodMatcher().name("op").paramTypes("int", "java.lang.Object[]").returnType("int"));
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (KavaReflector.findConstructor(cl) != null
                            && KavaReflector.findMethod(cl, "op", int.class, Object[].class) != null) {
                        return cl;
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Class<?> findConfigBuilderClass(Class<?> protoBase) {
        if (protoBase == null) return null;
        try {
            FindClass fc = new FindClass();
            ClassMatcher cm = new ClassMatcher();
            cm.superClass("java.lang.Object");
            cm.fieldCount(10, 80);
            cm.addFieldForType(protoBase);
            cm.addFieldForType(protoBase);
            cm.addFieldForType(String.class);
            fc.matcher(cm);
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (cl != null && hasConfigBuilderShape(cl, protoBase)) return cl;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private boolean hasConfigBuilderShape(Class<?> cl, Class<?> protoBase) {
        if (cl == null || protoBase == null) return false;
        int protoFields = 0;
        int stringFields = 0;
        int intFields = 0;
        boolean hasBuild = false;
        for (java.lang.reflect.Field field : KavaReflector.declaredFields(cl)) {
            Class<?> type = field.getType();
            if (protoBase.isAssignableFrom(type)) protoFields++;
            if (type == String.class) stringFields++;
            if (type == int.class || type == Integer.class) intFields++;
        }
        for (Method method : KavaReflector.declaredMethods(cl)) {
            if (method.getParameterTypes().length == 0 && method.getReturnType() != void.class) {
                hasBuild = true;
                break;
            }
        }
        return protoFields >= 2 && stringFields >= 1 && intFields >= 3 && hasBuild;
    }

    private Class<?> findReqRespClassFromConfigBuilder() {
        if (protobufConfigBuilderClass == null) return null;
        for (Method method : KavaReflector.declaredMethods(protobufConfigBuilderClass)) {
            try {
                if (method.getParameterTypes().length != 0) continue;
                Class<?> rt = method.getReturnType();
                if (rt == null || rt == void.class || rt.isPrimitive() || rt == String.class) continue;
                if (hasReqRespShape(rt)) return rt;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private boolean hasReqRespShape(Class<?> cl) {
        if (cl == null) return false;
        boolean hasType = false;
        boolean hasUri = false;
        boolean hasReq = false;
        boolean hasResp = false;
        for (Method method : KavaReflector.declaredMethods(cl)) {
            if (method.getParameterTypes().length != 0) continue;
            if ("getType".equals(method.getName()) && method.getReturnType() == int.class) hasType = true;
            if ("getUri".equals(method.getName()) && method.getReturnType() == String.class) hasUri = true;
            if ("getReqObj".equals(method.getName()) && method.getReturnType() != void.class) hasReq = true;
            if ("getRespObj".equals(method.getName()) && method.getReturnType() != void.class) hasResp = true;
        }
        return hasType && hasUri && hasReq && hasResp;
    }

    private Class<?> findProtobufNetSceneBaseClass() {
        try {
            FindClass fc = DexFinderMatchers.classUsingStrings("MicroMsg.NetSceneBase");
            for (ClassData cd : dexKit.findClass(fc)) {
                try {
                    Class<?> cl = KavaReflector.loadClass(cd.getName(), classLoader);
                    if (isProtobufNetSceneBaseClass(cl)) return cl;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        if (packetBaseClasses != null && !packetBaseClasses.isEmpty()) {
            return packetBaseClasses.get(0);
        }
        return null;
    }

    private boolean isProtobufNetSceneBaseClass(Class<?> cl) {
        if (cl == null) return false;
        for (Method method : KavaReflector.declaredMethods(cl)) {
            try {
                if ("dispatch".equals(method.getName())
                        && method.getParameterTypes().length == 3
                        && method.getReturnType() == int.class) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private void resolveProtobufCallbackApi() {
        if (protobufNetSceneBaseClass == null) return;
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.name("callback");
            mm.returnType(int.class);
            mm.paramCount(5);
            fm.matcher(mm);
            for (MethodData md : dexKit.findMethod(fm)) {
                try {
                    Method method = md.getMethodInstance(classLoader);
                    if (!DexFinderPredicates.isProtobufCallbackMethod(method, protobufNetSceneBaseClass)) continue;
                    protobufCallbackClass = method.getDeclaringClass();
                    protobufReqRespClass = method.getParameterTypes()[3];
                    return;
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private Class<?> findOnGYNetEndClass() {
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.name("onGYNetEnd");
            mm.paramCount(6);
            fm.matcher(mm);
            for (MethodData md : dexKit.findMethod(fm)) {
                try {
                    Method method = md.getMethodInstance(classLoader);
                    if (DexFinderPredicates.isOnGYNetEndMethod(method)) {
                        return method.getDeclaringClass();
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private List<Method> findProtobufSceneEndMethods() {
        List<Method> result = new ArrayList<>();
        if (protobufNetSceneBaseClass == null) return result;
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.name("onSceneEnd");
            mm.paramCount(4);
            fm.matcher(mm);
            for (MethodData md : dexKit.findMethod(fm)) {
                try {
                    Method method = md.getMethodInstance(classLoader);
                    if (DexFinderPredicates.isProtobufSceneEndMethod(method, protobufNetSceneBaseClass) && !result.contains(method)) {
                        result.add(KavaReflector.accessible(method));
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return result;
    }

    private void resolveProtobufDispatchApi() {
        try {
            if (protobufReqRespClass != null && protobufCallbackClass != null && protobufStaticDispatchMethod != null) {
                return;
            }
            if (protobufReqRespClass == null || protobufCallbackClass == null) return;
            Method dispatch = findStaticDispatch(protobufReqRespClass, protobufCallbackClass);
            if (dispatch != null) {
                protobufStaticDispatchMethod = dispatch;
            }
        } catch (Throwable ignored) {}
    }

    private Method findStaticDispatch(Class<?> reqResp, Class<?> callback) {
        if (reqResp == null || callback == null) return null;
        Method broad = findStaticDispatchByName(reqResp, callback);
        if (broad != null) return broad;
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.paramCount(3);
            mm.addParamType(reqResp);
            mm.addParamType(callback);
            mm.addParamType(boolean.class);
            fm.matcher(mm);
            for (MethodData md : dexKit.findMethod(fm)) {
                try {
                    Method method = md.getMethodInstance(classLoader);
                    Class<?>[] params = method != null ? method.getParameterTypes() : null;
                    if (method != null
                            && KavaReflector.isStatic(method)
                            && params != null
                            && params.length == 3
                            && params[0] == reqResp
                            && params[1] == callback
                            && params[2] == boolean.class) {
                        return KavaReflector.accessible(method);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Method findStaticDispatchByName(Class<?> reqResp, Class<?> callback) {
        try {
            FindMethod fm = new FindMethod();
            MethodMatcher mm = new MethodMatcher();
            mm.name("d");
            mm.paramCount(3);
            fm.matcher(mm);
            for (MethodData md : dexKit.findMethod(fm)) {
                try {
                    Method method = md.getMethodInstance(classLoader);
                    if (DexFinderPredicates.isProtobufStaticDispatch(method, reqResp, callback, protobufNetSceneBaseClass)) {
                        return KavaReflector.accessible(method);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }


}
