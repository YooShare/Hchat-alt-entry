# 已知问题与待验证清单

本文件汇总当前**未完成/未验证**的事项，避免“改完就忘”。修复后请同步更新本文件与相关排查文档。

> 当前新 fork 初始版为 `261223001 / 100`，目标 Play 微信 8.0.80 / 3204，尚无真机验证。下表 6.x 发布记录是上游历史，不能视为本 fork 已发布或已验证结论。使用说明/反馈与旧模块历史 UI 已移除；本 fork 更新源为 `YooShare/Hchat-alt-entry` 的日期版本。

更新时间：2026-12-04（6.7.0 已验证）

| 事项 | 状态 | 说明 / 下一步 | 相关文档 |
| --- | --- | --- | --- |
| 语音播放倒计时 | 已验证（6.7.0） | 播放时把剩余秒数追加到**会话标题（昵称）后面**，停止/暂停恢复；用户已确认 6.7.0 功能均验证通过 | `docs/DEBUGGING.md` §4.10 |
| 聊天分组页返回“非好友”页 | 已知未解决 | 原生分组页关闭后 LauncherUI 会恢复虚拟分组 ChattingUIFragment；不要继续只在“事后 remove Fragment”方向打补丁，优先拦截 `startChatting`/`ChattingUIProxy.onInit` | `docs/KNOWN_ISSUE_GROUP_PAGE_NONFRIEND.md` |
| 首页分组排序（置顶组按时间） | 已验证（6.7.0） | 置顶分组按最新消息时间倒序，非置顶交给微信混排；返回首页主动刷新 | `docs/DEBUGGING.md` §4.13 |
| 分组页预览显示 `[消息]` | 已验证（6.7.0） | 摘要退化时回退原生 `digest/digestUser`，图片/语音/视频不再显示 `[消息]` | `docs/DEBUGGING.md` §4.13 |
| 自定义头像不生效 | 已验证（6.7.0） | 运行时默认范围与设置页一致，聊天/首页/资料页均可替换 | `docs/DEBUGGING.md` §4.12 |
| 进退群提示时间 | 已验证（6.7.0） | 只插入一条系统提示，时间行交给微信原生渲染，不再有额外可点击“时间”消息 | `docs/DEBUGGING.md` §4.9 |
| 聊天工具栏 | 已验证（6.7.0） | 工具条注入/点击转发/快捷回复已随 6.7.0 验证通过；6.6.8 日志里的面板抓取告警不再跟进 | `docs/DEBUGGING.md` §4.11 |
| 模块更新提示 | 已改为 GitHub Releases | 原服务端 `/v1/module/update` 是原作者服务器，长期未维护（2026-12 仍返回 6.0.1/544），客户端已移除服务端更新检测，只读 GitHub Releases 并按语义化版本比较。旧版本（≤6.7.1）仍需要安装带此修复的版本才能收到后续更新。 | `docs/DEBUGGING.md` §4.9 |
| 本地第 121–140 轮改动 | 已验证编译/单测 | 第 140 轮批量点：本地 `testDebugUnitTest` BUILD SUCCESSFUL（96 文件 / 490 用例），推送 `8b0c816` 后 CI test.294 success（含发布流程统一、日志分析记录、发布门禁增强）；设备行为仍需按下表逐项验证 | `docs/MAINTAINABILITY.md` 批量推送流程 |
| 正式版发布 | **v6.7.9 已发布（2026-12-08）**，v6.7.8（2026-12-07）已验证 | 发布规则：标签名即版本、一个发布一个版本、更新内容只写功能层面；下次发布走 `git push origin vX.Y.Z` 标签触发 | `README.md`、`AGENTS.md` |
| 微信 8.0.81（3240）适配 | 部分已验证（2026-12-16） | 新功能「会话列表 使用 RecyclerView」在 8.0.81 实测：开关默认关闭；开启写入 `clicfg_conv_recycler_view=1` 并重启后首页 View Hierarchy 为 `com.tencent.mm.ui.conversation.recycler.ConversationRecyclerView`；关闭写 0 并重启恢复 `ConversationListView`。其余 Hchat 功能在 8.0.81 上未逐项验证 | `docs/FEATURE_FRAMEWORK.md` |

## 6.6.8 日志分析发现（2026-12-04，用户确认暂时忽略）

以下来自用户提供的两份 `Hchat-log-20261204-*.txt`（Hchat 6.6.8 + 微信 8.0.80/8.0.76）。**用户已确认 6.7.0 功能正常，这些日志问题暂时不修复、可忽略**，仅作记录：

- **聊天工具栏面板抓取失败**：每次注入后 `抓取失败: GridView 未找到 flipper=MMFlipper children=0`，`工具条隐藏: reason=constructor visible=... native=`；说明工具条依赖微信“+”面板初始化，面板未 inflate 时一直隐藏。复测时先确认手动点一次“+”后是否恢复。
- **三个功能安装失败**：`会话优先级排序`、`首页文字颜色` 重试 6 次后停止；`视频号详情解析` 报 `候选数量异常: count=2` 后重试 5/6 次停止。旧版本无 `locate.miss` 明细，需 6.7.0 日志确认是定位歧义还是方法缺失。
- **日志级别噪音**：`ConversationGroup` 的 `旧点击入口命中` / `启动前重定向虚拟分组` 属正常流程，却打成 E 级。
- **历史崩溃**：设置页导航 `Duplicate contentKey`（模块 6.9.6.0/微信 8.0.76，2026-12-02）；当前代码仍用默认 entry contentKey，重复压栈存在复发风险，未在本轮修复。
- **版本提示**：6.6.8 不包含语音倒计时/帮助反馈/进退群单条提示等改动，不能用 6.6.8 日志判断这些功能。


## 6.7.8 待补验证（2026-12-07）

| 事项 | 状态 | 说明 / 下一步 | 相关文档 |
| --- | --- | --- | --- |
| 长按菜单布局：行数滚动 | 已验证列/行重排与缩放，滚动分支未实测 | 文本消息菜单 11 项、7 列时只有 2 行，未触发“超过可见行数后滚动”分支；需要 2 列或更多菜单项的消息复测 | `docs/MODULE_MAP.md` |
| 长按菜单布局：其他消息类型 | 未逐一验证 | 语音菜单已确认重排 7 列；图片/视频/文件等菜单沿用同一识别逻辑，未逐类型截图 | 同上 |
| 日志保留 2 天 | 代码与编译已验证，真机长期滚动未验证 | 内存按时间裁剪、文件按天分文件并清理 2 天前日志；需开启调试日志运行跨天后检查目录 | `docs/DEBUGGING.md` 日志章节 |
| 应用消息详情 XML | 未单独截图 | 文字消息详情已验证；公众号/卡片等应用消息沿用同一原始内容读取与 XML 格式化路径，未单独截图确认 | `docs/DEBUGGING.md` |

## 6.7.9 修复与待验证（2026-12-08）

| 事项 | 状态 | 说明 / 下一步 | 相关文档 |
| --- | --- | --- | --- |
| 长按菜单布局丢「撤回」 | 已修复并真机验证 | 改为结构识别菜单项，撤回/模块注入项均保留；日志确认 11 项含撤回 | `docs/MODULE_MAP.md` |
| 视频转发失败 | 已修复并真机验证 | 直接发送与下载后发送两条路径都回退微信原生重发页，并复用已下载缓存；用户确认视频发送成功 | `docs/DEBUGGING.md` |
| DexKit 与 Tinker 补丁隔离 | 已修复并验证 | 合并 base.apk + 补丁 dex 后建 bridge，日志 dexNum=37（补丁版 19），缓存按补丁版本复用 | `docs/MAINTAINABILITY.md` |
| 多选撤回失效 | 已修复并真机验证 | 缓存快照缺 localMessageClass 导致撤回 API 从未解析；改为按需补解析并从构造函数反推。日志确认 revoke ok=true 2/2 | `docs/DEBUGGING.md` |
| 群聊 @ 高亮 | 已搁置，相关代码已移除 | 8.0.80 正文由微信 X2C 渲染，无法用 Span 着色；尝试整行/气泡着色时出现误标（无 @ 的消息也被染红），按用户要求先搁置 | — |
| 群聊归拢返回两次 | 未修复（6.7.9 仍复现），计划明天继续 | 原生分组页内第一次返回只退到列表页，第二次才回微信首页；已尝试 ConvBox dispatchKeyEvent 与 MMActivity.onBackPressed 拦截仍未覆盖真实返回链，需重新抓调用栈/返回 Fragment 层级 | — |
| 标签分组切换闪屏 | 已修复（vc2262 录屏逐帧验证；根因=任务栏滚动锚点） | 两层：① vc2245 的 400ms suppression 挡住 topMargin 重套 → 0.4s 裁切（已改为 ListView 不设 suppression）；② vc2246 后每次切未读仍有 1 帧「最近」任务栏：过滤后 26→3 条，ListView 把 child0 TaskBarContainer 的 top 从 -2254 临时挪到 -830 再恢复。修：稳定态记 scrollAnchorTop，切换窗口内发现 top 偏移则 setSelectionFromTop 拉回 + return false 取消当帧绘制。vc2262 录屏 min-dist 14.87（无最近帧）、清理后 vc2263 冷启动 15s 复验；RV 同根因也在 vc2266 用 scrollBy 修复（min-dist 13.13）；关回 RV 后 ListView min-dist 14.76 | `docs/WEIGUANG_FIX_ANALYSIS.md` §7/§9 |
| 分组页后台恢复回首页 | 已修复，待反馈者验证 | 移除聊天分组「后台恢复强制回首页」的生命周期处理，微信恢复原生页面栈；真实聊天不再被容器页 finish 关闭 | — |
| 群成员邀请人 | 已实现并真机验证 | 群成员资料页新增「邀请人」行，历史发言记录仍由原开关控制；打开资料页时从 Intent 还原群 ID | `docs/FEATURE_FRAMEWORK.md` |
| 新好友自动备注 | 新功能已完成，待真机加好友验证 | 独立开关；Hook NetSceneVerifyUser 通过回调，等待联系人入库后按模板写备注；需实际通过好友申请验证 | `docs/MODULE_MAP.md` |
| 8.0.81 ListView 宿主标签过滤不生效 | 已修复（vc2244–2246 → vc2262 最终） | 根因：ListView 启动未捕获 refresher + storage locator 8.0.81 误当 m4。修：resolve n4 storage → `el5.a1.b(5,storage,"")` 触发 reload → modern visible 投影恢复；全部/未读/群聊/私聊/公众号均正确，RV 不变 | `docs/WEIGUANG_FIX_ANALYSIS.md` §8/§9 |
## 验证与反馈建议

1. 装测试包后先确认模块加载（LSPosed 日志无崩溃）；
2. 新改动按上表/冒烟清单逐项验证，失败时导出日志（设置 → 调试 → 打开模块调试日志 → 重启微信 → 复现 → 导出并分享）；
3. 日志关键字见 `docs/DEBUGGING.md` 对应章节；新增排查结论请回写对应章节。
