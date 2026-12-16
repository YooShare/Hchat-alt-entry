# Hchat 模块索引（自动生成）

> 本文件由 `node scripts/gen_module_map.cjs` 生成，**不要手改**；改代码后重新生成并一起提交。
> 用途：从现象（设置项/日志 tag/功能名）快速定位到入口类与设置页，排查流程见 [DEBUGGING.md](DEBUGGING.md)。

| featureId | 名称 | 入口 Feature | 运行/支撑类 | 设置 Provider | 设置页 | 本包/域定位器 |
| --- | --- | --- | --- | --- | --- | --- |
| `anti_recall` | 防撤回 | `AntiRecallFeature` |  | `AntiRecallSettingsProvider` | `AntiRecallMiuixPage` | `AntiRecallLocators` |
| `audio_transform` | 音频转换 | `AudioTransformFeature` |  | `AudioTransformSettingsProvider` | `AudioTransformMiuixPages` |  |
| `auto_friend_remark` | 新好友自动备注 | `FriendRemarkFeature` | `FriendRemarkRuntime` | `FriendRemarkSettingsProvider` | `FriendRemarkMiuixPage` |  |
| `auto_gift` | 自动抢礼物 | `AutoGiftFeature` |  | `GiftSettingsProvider` |  |  |
| `auto_message_forward` | 消息自动转发 | `AutoMessageForwardFeature` | `AutoMessageForwardRuntime` | `AutoMessageForwardSettingsProvider` | `AutoMessageForwardMiuixPages` |  |
| `auto_original_image` | 自动勾选原图 | `AutoOriginalImageFeature` |  | `AutoOriginalImageSettingsProvider` |  |  |
| `auto_redpacket` | 自动抢红包 | `AutoRedPacketFeature` |  | `RedPacketSettingsProvider` | `RedPacketDelaySupport`<br>`RedPacketMiuixPages` |  |
| `auto_reply` | 自动回复 | `AutoReplyFeature` | `AutoReplyRuntime`<br>`XiaozhiMcpBridge` | `AutoReplySettingsProvider` | `AutoReplyAiMiuixPages`<br>`AutoReplyMiuixPages` |  |
| `auto_transfer` | 自动收款 | `AutoTransferFeature` |  | `AutoTransferSettingsProvider` |  |  |
| `auto_view_original` | 自动查看原图 | `AutoViewOriginalFeature` |  | `AutoViewOriginalSettingsProvider` |  |  |
| `block_at_all_notification` | 屏蔽艾特所有人 | `AtAllNotificationBlockFeature` | `AtAllNotificationBlockRuntime` | `AtAllNotificationBlockSettingsProvider` |  |  |
| `block_typing_report` | 拦截正在输入上报 | `TypingReportBlockFeature` |  | `TypingReportBlockSettingsProvider` |  |  |
| `call_media_limit` | 移除通话媒体限制 | `CallMediaLimitFeature` | `CallRingtoneBlockFeature` | `CallMediaLimitSettingsProvider` |  |  |
| `call_ringtone_block` | 屏蔽通话铃声 | `CallRingtoneBlockFeature` | `CallMediaLimitFeature` | `CallMediaLimitSettingsProvider` |  |  |
| `cancel_module` | 取消模块 | `CancelModuleFeature` |  | `CancelModuleFeature` |  |  |
| `chat_menu_layout` | 长按菜单布局 | `ChatMenuLayoutFeature` | `ChatMenuLayoutRuntime` | `ChatMenuLayoutSettingsProvider` | `ChatMenuLayoutMiuixPage` |  |
| `chat_time_style` | 会话时间样式 | `ChatTimeStyleFeature` |  | `ChatTimeStyleSettingsProvider` | `ChatTimeStyleMiuixPage` |  |
| `chat_toolbar` | 聊天工具栏 | `ChatToolbarFeature` | `ChatToolbarRuntime` | `ChatToolbarSettingsProvider` | `ChatToolbarMiuixPage` | `ChatToolbarLocators` |
| `conversation_group` | 聊天分组 | `ConversationGroupFeature` | `ConversationGroupClickBridge`<br>`ConversationGroupDocumentBridge`<br>`ConversationGroupHomeProjection`<br>`ConversationGroupRuntime` | `ConversationGroupSettingsProvider` | `ConversationGroupMiuixPages` | `ConversationGroupLocators`<br>`ConversationGroupStorageLocator` |
| `conversation_priority` | 会话优先级排序 | `ConversationPriorityFeature` | `ConversationPriorityRuntime` | `ConversationPrioritySettingsProvider` | `ConversationPriorityMiuixPage` |  |
| `conversation_recycler_view` | 会话列表 使用 RecyclerView | `ConversationRecyclerFeature` |  | `ConversationRecyclerSettingsProvider` |  |  |
| `conversation_tabs` | 标签分组 | `ConversationTabsFeature` | `ConversationTabsRuntime` | `ConversationTabsSettingsProvider` | `ConversationTabsMiuixPage` |  |
| `custom_bottom_bar` | 自定义底栏 | `CustomBottomBarFeature` | `CustomBottomBarRuntime` | `CustomBottomBarSettingsProvider` | `CustomBottomBarMiuixPage` |  |
| `custom_friend_avatar` | 自定义头像 | `CustomFriendAvatarFeature` |  | `CustomFriendAvatarSettingsProvider` | `CustomFriendAvatarMiuixPage` |  |
| `custom_notification` | 自定义通知 | `CustomNotificationFeature` | `CustomNotificationRuntime` | `CustomNotificationSettingsProvider` | `CustomNotificationMiuixPages` |  |
| `disable_hot_update` | 屏蔽热更新 | `DisableHotUpdateFeature` |  | `DisableHotUpdateSettingsProvider` |  |  |
| `disable_pat` | 禁止拍一拍 | `PatBlockFeature` |  | `PatBlockSettingsProvider` |  |  |
| `edit_message` | 修改聊天记录 | `EditMessageFeature` |  | `EditMessageSettingsProvider` | `EditMessageMiuixDialog` |  |
| `emoji_collection_limit` | 扩展表情收藏上限 | `EmojiCollectionLimitFeature` |  | `EmojiCollectionLimitFeature` |  |  |
| `emoji_save` | 保存表情 | `EmojiSaveFeature` |  | `EmojiSaveSettingsProvider` | `EmojiSaveMiuixPage` |  |
| `fake_location` | 虚拟定位 | `FakeLocationFeature` |  | `FakeLocationSettingsProvider` | `FakeLocationMiuixPage` |  |
| `fake_mini_program_base_lib` | 兼容低版本小程序 | `FakeMiniProgramBaseLibFeature` |  | `FakeMiniProgramBaseLibSettingsProvider` | `FakeMiniProgramBaseLibMiuixPage` |  |
| `fake_scan_camera` | 模拟相机扫码 | `FakeScanCameraFeature` |  | `FakeScanCameraSettingsProvider` | `FakeScanCameraMiuixPage` |  |
| `fake_voice_duration` | 伪造语音时长 | `FakeVoiceDurationFeature` |  | `FakeVoiceDurationSettingsProvider` | `FakeVoiceDurationMiuixPage` |  |
| `fake_wallet_balance` | 伪造零钱 | `FakeWalletBalanceFeature` |  | `FakeWalletBalanceSettingsProvider` |  |  |
| `finder_media_download` | 视频号媒体下载 | `FinderMediaDownloadFeature` |  | `FinderMediaDownloadSettingsProvider` |  |  |
| `floating_shortcut_menu` | 悬浮快捷菜单 | `FloatingShortcutFeature` | `FloatingShortcutRuntime` | `FloatingShortcutFeature` | `FloatingShortcutMiuixPages` |  |
| `game_emoji_result` | 指定骰子猜拳 | `GameEmojiFeature` |  | `GameEmojiSettingsProvider` | `GameEmojiMiuixPage` |  |
| `group_chat_label` | 群聊标签 | `GroupChatLabelFeature` | `QuickGroupChatLabelFeature` | `GroupChatLabelSettingsProvider` | `GroupChatLabelMiuixPages` |  |
| `group_leave_monitor` | 进退群监控 | `GroupLeaveMonitorFeature` | `GroupLeaveMonitorRuntime` | `GroupLeaveMonitorSettingsProvider` | `GroupLeaveMonitorMiuixPages` |  |
| `group_rename_monitor` | 改名监控 | `GroupRenameMonitorFeature` | `GroupRenameMonitorRuntime` | `GroupRenameMonitorSettingsProvider` |  |  |
| `hchat_extra` | 分支扩展功能 | `HchatExtraFeature` |  | `GroupMemberHistorySettingsProvider` |  | `HchatExtraAvatarLocator`<br>`MessageBindLocator`<br>`MessageDetailsContentViewLocator`<br>`MessageDetailsHolderLocator` |
| `hide_chat_avatar` | 隐藏头像 | `HideChatAvatarFeature` |  | `HideChatAvatarSettingsProvider` | `HideChatAvatarMiuixPage` |  |
| `hide_chat_menu` | 隐藏长按菜单 | `HideChatMenuFeature` |  | `HideChatMenuSettingsProvider` |  |  |
| `hide_windows_online` | 隐藏 Windows 在线 | `HideWindowsOnlineFeature` |  | `HideWindowsOnlineSettingsProvider` | `HideWindowsOnlineMiuixPage` |  |
| `home_text_color` | 首页文字颜色 | `HomeTextColorFeature` |  | `HomeTextColorSettingsProvider` | `HomeTextColorMiuixPage` |  |
| `input_hint` | 输入框提示 | `InputHintFeature` |  | `InputHintSettingsProvider` |  |  |
| `keyword_notification` | 关键词通知 | `KeywordNotificationFeature` | `KeywordNotificationRuntime` | `KeywordNotificationSettingsProvider` | `KeywordNotificationMiuixPages` |  |
| `link_parse` | 链接解析 | `LinkParseFeature` | `LinkParseRuntime` | `LinkParseFeature` | `LinkParseMiuixPage` |  |
| `member_title` | 群员头衔 | `MemberTitleFeature` |  | `MemberTitleSettingsProvider` | `MemberTitleMiuixDialog` |  |
| `message_affix` | 发送文本格式 | `MessageAffixFeature` |  | `MessageAffixSettingsProvider` |  |  |
| `message_block` | 屏蔽消息 | `MessageBlockFeature` |  | `MessageBlockSettingsProvider` | `MessageBlockBindingMiuixPages`<br>`MessageBlockMiuixPages` |  |
| `message_bubble` | 消息气泡 | `MessageBubbleFeature` |  | `MessageBubbleSettingsProvider` | `MessageBubbleMiuixPage` |  |
| `message_forward` | 转发 | `MessageForwardFeature` | `MessageForwardHooker`<br>`SnsForwardMenuHooker` | `MessageForwardSettingsProvider` | `AutoMessageForwardMiuixPages`<br>`MessageForwardMiuixPages` |  |
| `message_text_color` | 消息文本颜色 | `MessageTextColorFeature` |  | `MessageTextColorSettingsProvider` | `MessageTextColorMiuixPage` |  |
| `moments_auto_comment` | 朋友圈自动评论 | `MomentsAutoCommentFeature` | `MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `moments_auto_forward` | 朋友圈自动转发 | `MomentsAutoForwardFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` | `MomentsAutoForwardMiuixPages` |  |
| `moments_auto_like` | 朋友圈自动点赞 | `MomentsAutoLikeFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` | `MomentsAutoLikeMiuixPages` |  |
| `moments_auto_refresh` | 朋友圈自动刷新 | `MomentsAutoRefreshFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `moments_bottom_detail` | 朋友圈底部详情 | `MomentsBottomDetailFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `moments_contact_filter` | 朋友圈过滤 | `MomentsContactFilterFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `moments_fake_interaction` | 朋友圈伪互动 | `MomentsFakeInteractionFeature` |  | `MomentsFakeInteractionSettingsProvider` |  |  |
| `moments_keyword_block` | 朋友圈关键词屏蔽 | `MomentsKeywordBlockFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `moments_post_notification` | 朋友圈发布通知 | `MomentsPostNotificationFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `moments_upload_tail` | 朋友圈上传尾巴 | `MomentsUploadTailFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` | `MomentsUploadTailPresetPicker` |  |
| `multi_recall` | 多选撤回 | `MultiRecallFeature` |  | `MultiRecallSettingsProvider` |  |  |
| `original_moments_upload` | 朋友圈原图上传 | `OriginalMomentsUploadFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`RemoveMomentsAdsFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `profile_id` | 资料页显示ID | `ProfileIdFeature` |  | `ProfileIdSettingsProvider` |  |  |
| `protobuf_packet` | Protobuf | `ProtobufPacketFeature` |  | `ProtobufPacketSettingsProvider` | `ProtobufPacketMiuixPage` |  |
| `qq_music_order` | QQ点歌 | `QQMusicOrderFeature` | `QQMusicOrderRuntime` | `QQMusicOrderSettingsProvider` | `QQMusicOrderMiuixPages` |  |
| `quick_contact_edit` | 快捷设置备注和标签 | `QuickContactEditFeature` |  | `QuickContactEditSettingsProvider` |  | `ConversationMenuLocator`<br>`SnsAvatarMenuLocator` |
| `quick_group_chat_label` | 快捷设置群聊标签 | `QuickGroupChatLabelFeature` | `GroupChatLabelFeature` | `GroupChatLabelSettingsProvider` | `GroupChatLabelMiuixPages` |  |
| `quick_mark_read` | 快捷已读 | `QuickMarkReadFeature` | `QuickMarkReadRuntime` | `QuickMarkReadSettingsProvider` |  |  |
| `quick_moments` | 快捷查看朋友圈 | `QuickMomentsFeature` |  | `QuickMomentsSettingsProvider` |  |  |
| `quick_terminate` | 快捷终止 | `QuickTerminateFeature` |  | `QuickTerminateSettingsProvider` |  |  |
| `quote_delete_clear` | 删除键清引用 | `QuoteDeleteClearFeature` |  | `QuoteDeleteClearSettingsProvider` | `QuoteDeleteClearMiuixPage` |  |
| `real_name_tail` | 实名尾字 | `RealNameTailFeature` |  | `RealNameTailSettingsProvider` |  |  |
| `remove_article_ads` | 去除公众号文章内广告 | `RemoveArticleAdsFeature` |  | `RemoveArticleAdsFeature` |  |  |
| `remove_forward_limit` | 移除转发限制 | `RemoveForwardLimitFeature` |  | `RemoveForwardLimitSettingsProvider` |  |  |
| `remove_moments_ads` | 去除朋友圈广告 | `RemoveMomentsAdsFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`SnsAntiRecallFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `remove_subscribe_ads` | 去除公众号信息流广告 | `RemoveSubscribeAdsFeature` |  | `RemoveSubscribeAdsFeature` |  |  |
| `restore_legacy_chat_input` | 恢复旧版聊天输入框 | `LegacyChatInputFeature` |  | `LegacyChatInputSettingsProvider` |  |  |
| `round_avatar` | 圆角头像 | `RoundAvatarFeature` |  | `RoundAvatarSettingsProvider` | `RoundAvatarMiuixPage` |  |
| `scheduled_task` | 定时任务 | `ScheduledTaskFeature` |  | `ScheduledTaskSettingsProvider` | `ScheduledTaskEditorMiuixPages`<br>`ScheduledTaskMiuixPages` |  |
| `script_plugin` | 脚本插件 | `ScriptPluginFeature` | `ScriptAudioBridge`<br>`ScriptDexKitBridge`<br>`ScriptPluginBridge`<br>`ScriptPluginManager`<br>`ScriptPluginRuntime`<br>`ScriptWaBridge` | `ScriptPluginSettingsProvider` | `ScriptPluginAgentChatUi`<br>`ScriptPluginAgentConfigUi` |  |
| `selected_messages` | 群发助手 | `SelectedMessagesFeature` |  | `SelectedMessagesSettingsProvider` | `SelectedMessagesMiuixPages` |  |
| `settings` | 设置入口 | `SettingsFeature` |  | `SettingsFeature` | `EntrySettingsMiuixPages`<br>`MainSettingsPageMiuix` |  |
| `skip_global_mini_program_splash_ads` | 跳过全局小程序开屏广告 | `SkipGlobalMiniProgramSplashAdsFeature` |  | `SkipGlobalMiniProgramSplashAdsSettingsProvider` | `SkipGlobalMiniProgramSplashAdsMiuixPage` |  |
| `skip_mini_program_video_ads` | 跳过小程序视频广告 | `SkipMiniProgramVideoAdsFeature` |  | `SkipMiniProgramVideoAdsSettingsProvider` | `SkipMiniProgramVideoAdsMiuixPage` |  |
| `sns_anti_recall` | 朋友圈防撤回 | `SnsAntiRecallFeature` | `MomentsAutoCommentFeature`<br>`MomentsAutoForwardFeature`<br>`MomentsAutoLikeFeature`<br>`MomentsAutoRefreshFeature`<br>`MomentsBottomDetailFeature`<br>`MomentsContactFilterFeature`<br>`MomentsKeywordBlockFeature`<br>`MomentsPostNotificationFeature`<br>`MomentsUploadTailFeature`<br>`OriginalMomentsUploadFeature`<br>`RemoveMomentsAdsFeature` | `MomentsAutoCommentSettingsProvider` |  |  |
| `status_text_limit` | 解除状态词长度限制 | `StatusTextLimitFeature` |  | `StatusTextLimitSettingsProvider` |  |  |
| `step_modify` | 修改步数 | `StepModifyFeature` | `StepModifyRuntime` | `StepModifySettingsProvider` | `StepModifyMiuixPage` |  |
| `swipe_quote` | 滑动手势 | `SwipeQuoteFeature` | `SwipeQuoteAdapter` | `SwipeQuoteSettingsProvider` | `SwipeQuoteMiuixPage` |  |
| `text_speech` | 文字转语音播报 | `TextSpeechFeature` | `TextSpeechRuntime` | `TextSpeechSettingsProvider` |  |  |
| `text_voice` | 文本转语音 | `TextVoiceFeature` | `TextVoiceRuntime` | `TextVoiceSettingsProvider` |  |  |
| `video_to_voice` | 视频转语音 | `VideoToVoiceFeature` | `VideoToVoiceRuntime` | `VideoToVoiceSettingsProvider` | `VideoToVoiceMiuixPage` |  |
| `voice_countdown` | 语音播放倒计时 | `VoiceCountdownFeature` | `VoiceCountdownRuntime` | `VoiceCountdownSettingsProvider` | `VoiceCountdownMiuixPage` | `VoiceCountdownLocators` |
| `voice_forward` | 语音转发保存 | `VoiceForwardFeature` | `VoiceForwardHooker` | `VoiceForwardSettingsProvider` | `VoiceForwardDialogSupport`<br>`VoiceForwardMiuixDialog` | `VoiceForwardLocators` |
| `voice_preview` | 语音消息预览 | `VoicePreviewFeature` |  | `VoicePreviewSettingsProvider` | `VoicePreviewMiuixPage` |  |
| `wechat_keep_alive` | 微信强保活 | `WeChatKeepAliveFeature` | `WeChatKeepAliveRuntime` | `WeChatKeepAliveSettingsProvider` |  |  |
| `wechat_tablet` | 平板模式 | `WeChatTabletFeature` |  | `WeChatTabletSettingsProvider` |  |  |
| `zombie_check` | 僵尸粉检测 | `ZombieCheckFeature` | `ZombieCheckRuntime` | `ZombieCheckSettingsProvider` | `ZombieCheckMiuixPages` | `ZombieCheckLocators` |
| `微信公共API` | ? | `WechatApiFeature` |  |  |  |  |

共 `103` 个注册功能。跨功能共用定位器在 `app/src/main/java/h/Hchat/dexkit/locators/`，按域命名，不在本表逐条列出。
