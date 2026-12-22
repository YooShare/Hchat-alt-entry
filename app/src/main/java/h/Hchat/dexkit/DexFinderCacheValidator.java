package h.Hchat.dexkit;

import java.util.ArrayList;
import java.util.List;

/** DexFinder 缓存完整性校验。 */
final class DexFinderCacheValidator {
    private DexFinderCacheValidator() {
    }

    static String manifest(String runtimeCacheKey) {
        return DexCacheSchema.manifest(runtimeCacheKey);
    }

    /** 缓存关键项统一校验清单：任一失败即整份缓存作废并全量重解析。 */
    static List<String> criticalIssues(DexFinder f, boolean sendTextReady, boolean networkResolved, boolean receiveUnionResolved, boolean openUnionResolved) {
        List<String> issues = new ArrayList<>();
        if (f.sqliteDbWrapperClass == null) issues.add("sqliteWrapper");
        if (!addMsgClassesValid(f)) {
            issues.add("addMsg");
        }
        if (!DexFinderPredicates.isEmojiSendMethod(f.emojiSendMethod)) issues.add("emojiSend");
        if (!DexFinderPredicates.isSendFileAppMsgMethod(f.sendFileMethod)
                || f.sendFileAttachDirMethod == null || f.sendFileAttachPathMethod == null) {
            issues.add("sendFile");
        }
        if (!DexFinderPredicates.isSendXmlAppMsgMethod(f.sendXmlAppMsgMethod) || f.appMsgParseMethod == null
                || !DexFinderPredicates.isAppMsgParseMethod(f.appMsgParseMethod, f.sendXmlAppMsgMethod.getParameterTypes()[0])) {
            issues.add("sendXml/appMsgParse");
        }
        if (!sendTextReady) issues.add("sendText");
        if (!DexFinderPredicates.isSendImageMethod(f.sendImageMethod)) issues.add("sendImage");
        // sendVideo 在 8.0.80 可能缺少独立高层入口（视频走其他链路），不作为整份缓存作废条件。
        if (f.serviceGetterMethod == null || !DexFinderPredicates.isServiceGetterMethod(f.serviceGetterMethod)) {
            issues.add("serviceGetter");
        }
        if (!networkResolved || f.netQueueClass == null) issues.add("networkQueue");
        if (!receiveUnionResolved) issues.add("receiveUnion");
        if (!openUnionResolved) issues.add("openUnion");
        return issues;
    }

    static boolean criticalValid(DexFinder f, boolean sendTextReady, boolean networkResolved, boolean receiveUnionResolved, boolean openUnionResolved) {
        return criticalIssues(f, sendTextReady, networkResolved, receiveUnionResolved, openUnionResolved).isEmpty();
    }

    /** 可选 locator：失败只记录，不阻塞整份缓存。 */
    static List<String> optionalIssues(DexFinder f) {
        List<String> issues = new ArrayList<>();
        if (f.sendVideoMethod == null) issues.add("sendVideo");
        return issues;
    }

    /** 命中缓存后需要补解析的项目；任何一项存在都说明快照不完整。 */
    static List<String> repairIssues(DexFinder f, boolean muteReady, boolean sendTextReady, boolean receiveUnionResolved, boolean openUnionResolved, boolean networkResolved) {
        List<String> issues = new ArrayList<>();
        if (f.sqliteDbWrapperClass == null) issues.add("sqliteWrapper");
        if (f.addMsgClasses == null || f.addMsgClasses.isEmpty()) {
            issues.add("addMsg");
        } else if (!addMsgClassesValid(f)) {
            issues.add("addMsg.shape");
        }
        if (f.emojiSendMethod == null || !DexFinderPredicates.isEmojiSendMethod(f.emojiSendMethod)) issues.add("emojiSend");
        if (!DexFinderPredicates.isSendFileAppMsgMethod(f.sendFileMethod)
                || f.sendFileAttachDirMethod == null || f.sendFileAttachPathMethod == null) {
            issues.add("sendFile");
        }
        if (!DexFinderPredicates.isSendXmlAppMsgMethod(f.sendXmlAppMsgMethod) || f.appMsgParseMethod == null
                || !DexFinderPredicates.isAppMsgParseMethod(f.appMsgParseMethod, f.sendXmlAppMsgMethod.getParameterTypes()[0])) {
            issues.add("sendXml");
        }
        if (!muteReady) issues.add("conversationMute");
        if (!receiveUnionResolved || !openUnionResolved) issues.add("redPacketUnion");
        if (f.netQueueClass == null || !networkResolved) issues.add("networkQueue");
        if (f.ecsGiftTaskClass == null || f.ecsGiftServiceClass == null || f.ecsGiftMsgClass == null) {
            issues.add("ecsGift");
        }
        if (!sendTextReady) issues.add("sendText");
        if (f.groupMemberDisplayNameMethod == null) issues.add("groupMemberDisplayName");
        return issues;
    }

    static boolean addMsgClassesValid(DexFinder f) {
        if (f == null || f.addMsgClasses == null || f.addMsgClasses.isEmpty()) return false;
        for (Class<?> clazz : f.addMsgClasses) {
            if (AddMsgLocatorSupport.isOwnerClass(clazz)) return true;
        }
        return false;
    }

}
