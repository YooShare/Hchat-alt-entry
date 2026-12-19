# 微信 8.0.81 适配差异清单（进行中）

- 日期：2026-12-19
- 目标：微信 8.0.81 (3240) / arm64 / Redmi K50 Ultra (Android 16)
- 对照：微光 `D:\github\weiguang` v261216.03（hook 点均为 8.0.81）
- 证据：Hchat vc2269（6.7.10-redpacketdiag2-test）在 8.0.81 上全新启动后的真机日志（2026-12-19 12:21）
- 说明：本表只列**已发现**的差异；未列出的功能不代表已适配。

## 1. 安装/定位失败（真机日志实证）

| 功能 | 微光 8.0.81 hook 点 / 参考 | 本项目现状（8.0.81 日志） | 适配状态 |
| --- | --- | --- | --- |
| 防撤回 `anti_recall` | `o61.u.d(String,long,p0,String,String,String)V`；sysmsg 插入 `e24.l.a(String,String,String)V` | 12:39 起安装成功（messageStorage=true，找到补丁后 `j9.ie(long,i9)`）；vc2276 干净版复验 ok=true。真实撤回行为未复测 | 已修（vc2276） |
| 会话优先级排序 `conversation_priority` | 8.0.81 已无 comparator 类（带 compareTo(Object) 的类无会话字段）。改：主列表 SelectSql 构造器 `(String,String[],long,bool,bool)` 改写 ORDER BY + `zt5.a1.notifyDataSetChanged` 前 MvvmList 重排 + `ym5.d0/b0/md3.l.C` | vc2280–2282：SQL 路径 `sqlHooks=3 ctorHook=true reorder=true` → done ok=true；设「萍萍」=10 后它跃居非置顶首位；设 0 → 「已恢复默认排序」。子开关默认关（本次测试时打开） | 已修（vc2282） |
| 首页文字颜色 `home_text_color` | 8.0.81 LayoutInflater.Factory2 实为 `com.tencent.mm.ui.pd`（`kd` 已不是） | vc2278：`knownLayoutInflaterFactory` 支持 kd/pd，`home_text_color done ok=true` | 已修（vc2278） |
| 僵尸粉检测 `zombie_check` | 8.0.81 补丁后 `remittance.model.r0` 构造器 31 参（旧条件只认 29/30） | vc2277：放宽 `isProbeConstructor` 到 31 参 → `zombie_check done ok=true` | 已修（vc2277） |
| 新好友自动备注 `auto_friend_remark` | 微光无对应功能 | 启动早期 `verifyUserClass 未定位` 后重试成功：`安装完成 hooks=1 class=kg5.r3`（13 个进程均有成功，非失败） | 正常（无需改） |
| 公众号文章广告 `ArticleAds` | 微光无对应功能；8.0.81 控制器 `y85.f3`（p(WebView,String)V，含 `WebView-Trace onPageFinished#`），8.0.80 是 `plugin.webview.core.f3` | 锚点已确认；vc2283–2287 试验：版本门限放开+y85.f3 后挂载成功、onResume 识别文章 URL、dispatch evaluateJavascript 被调用；但未收到脚本回执（文章检查）。曾观察到文章 onResume 后 ~150ms 又回调 `__tmpl__` URL 的 finishHook → state 被移除（keepState 尝试后仍未收到回执）→ 试验改动已回退 | 进行中（未修） |
| 聊天工具栏 `chat_toolbar` | 微光无对应功能 | vc2275 起安装恢复 `done ok=true`（行为未复测） | 已修安装（vc2276 复验） |
| DexKit 定位域 SnsLocators | — | `locate.miss: domain=SnsLocators` | 待核对 |
| DexKit 定位域 ChatLocators | — | `locate.miss: domain=ChatLocators` | 待核对 |
| DexKit 定位域 CallLocators | — | `locate.miss: domain=CallLocators` | 待核对 |

> 注：聊天工具栏是 2026-12-16 测试时手动打开的开关；其余为启动时默认启用功能的安装日志。

## 2. 自动抢红包（微光无此功能，用 8.0.81 APK 自查）

| 点 | 8.0.81 核对结果 | 状态 |
| --- | --- | --- |
| 收红包类 | `com.tencent.mm.plugin.luckymoney.model.n6`；`<init>(II String String I String String)` = 7 参 → findByArgCount 命中 | 静态匹配 |
| 拆红包类 | `...model.h6`；9/10 参构造器都在 | 静态匹配 |
| Union 收 | `...model.o6`；6 参 | 静态匹配 |
| Union 拆 | `...model.i6`；10 参 | 静态匹配 |
| `addMsgClasses`（缓存） | `com.tencent.mm.plugin.messenger.foundation.a2`, `com.tencent.mm.storage.x7` | 缓存有值 |
| warmup 后 hook | `AddMsgHook count=2`：`a2.b`(p0)、`a2.c`(ci5.k4) | 已安装 |
| 消息观察 | warmup 后 `observe.install pb=true db=true eventApiAvailable=true`；observer subscribed OK | 已订阅 |
| 网络发包队列 | 8.0.81 真队列 `com.tencent.mm.modelbase.t1`（`doSceneImp`/`waitingQueue_size` 字符串；`g(o1)Z`、`h(o1,I)Z`）。原 anchor 命中的 `c71.b0` 是 `MicroMsg.NetSceneQueueTracker`（只通知不入队） | 已修（vc2292/2293） |

补充：
- 启动早期（warmup 前）`observe.install pb=false db=true eventApiAvailable=false`，warmup 完成后变 true 并重新订阅。
- 自己发出的文本消息不会触发 `AddMsgHook fired`（AddMsg 是入站消息链路）。**入站红包验证已完成**：vc2292 修复后 14:29 真机自动领取 0.01 元（见下文 vc2289–2293）。
- 排查时发现设置里「自动抢红包」总开关为**关**；已打开并保存（抢包模式=静默抢包、无延迟、默认规则/旧版全局设置）。

## 3. 下一步
- [ ] 逐一修正上表「待适配」项，用 8.0.81 真机日志确认安装成功/行为正确。
- [x] 用入站红包验证自动抢红包：已修（vc2292 → vc2293 干净版），见下文。
- [ ] 对 SnsLocators / ChatLocators / CallLocators 的 locate.miss 查清具体缺失锚点。
- [x] 清理临时诊断补丁（`[Hchat:RedPacketDiag]`、verbose 日志），提交最终修复（vc2293）。

## 4. 2026-12-19 Tinker 热补丁（重要）

12:18 微信应用了 Tinker 热补丁 `patch-3cce3cf9`（`/data/user/0/com.tencent.mm/tinker/patch-3cce3cf9/dex/tinker_classN.apk`，20 个 dex；base APK 18 个 dex）。

| 项 | base APK（8.0.81 官方） | 热补丁后（运行时） |
| --- | --- | --- |
| 消息入库更新方法 | `com.tencent.mm.storage.j9.ke(J, i9, Z)I` | 只剩 `j9.d(J, i9, Z)I`（ke 不存在）；o61.u.d 改调 `j9.ie / ib / S3 / D8` |

- 证据：`j9probe` 用 hostClassLoader 加载 `j9` 后 `ke=` 为空；DexKit 的 `invoke.getMethodInstance()` 抛 `NoSuchMethodException: Method Lcom/tencent/mm/storage/j9;->ke(JLcom/tencent/mm/storage/i9;Z)I not found`。
- 12:16（补丁前）`AntiRecall Hook状态 messageStorage=true`；12:18 补丁后一直 `messageStorage=false` → 防撤回多次安装失败。
- 根因：`ModuleEntry.buildRuntimeDexArchive` 把 **base dex（18）+ 补丁 dex（20）** 按 base 在前合并（archive 共 38 个 dex）。同名类有两份时 DexKit 返回 base 的旧名（ke），与运行时补丁类（d）不一致。
- 同时 archive 文件名只按补丁目录名 `3cce3cf9`，内容变化但同 id 时不重建。
- 修复（vc2275，待验证）：运行时补丁 dex 排到 base 前；archive tag 加 dex 内容指纹（size+mtime）。
- 另：`locateMessageStorageUpdateMethods` 在 revoke_entries 命中方法缓存（data=null）时无法用 invokes 重查 update 方法，已加回退：全部 data=null 时用 DexKit 按同一锚点重查带 invokes 的 RevokeEntry。

### vc2275 验证（2026-12-19 12:39）
- 新 archive `runtime-…-3cce3cf9_dex-1a3f3932639.zip`（dex=38，补丁 dex 在前）。
- 防撤回：`finalUpdateMethods=1 public int com.tencent.mm.storage.j9.ie(long,com.tencent.mm.storage.i9)` → `messageStorage=true` → `anti_recall done ok=true`。
- `chat_toolbar` 也从失败变为 `done ok=true`。
- conversation_priority / zombie_check / home_text_color 仍 retry（待确认最终结果）。
- ArticleAds / SnsLocators / ChatLocators / FriendRemark / HomeTextColor 仍报错。

### vc2276 干净版最终验证（2026-12-19 12:43，无临时诊断日志）
- build=6.7.10-tinkerfix-clean-test code=2276。
- 12:43 之后的日志无 `AntiRecallDiag`/`RedPacketDiag` 残留。
- `[Hchat:AntiRecall] Hook状态: revokeEntries=1 revokeInstalled=true messageStorage=true msgProcessing=true legacyCleanup=false sysMsgSuppress=true` → `anti_recall done ok=true`。
- `chat_toolbar done ok=true`。
- 仍失败：conversation_priority / home_text_color / zombie_check（重试耗尽，待下一轮）；ArticleAds（仅核对 8.0.80）；FriendRemark verifyUserClass；DexKit locate.miss（SnsLocators / ChatLocators）。

### vc2277 / vc2278 修复（2026-12-19 12:46–12:48）
- vc2277 `6.7.10-zombiefix-test`：`ZombieCheckFeature.isProbeConstructor` 接受 31 参（0–29 同旧版 + 末尾 String）；`zombie_check done ok=true`。
- vc2278 `6.7.10-hometextfix-test`：`HomeTextColorFeature.knownLayoutInflaterFactory` 先试 kd 再试 pd；`home_text_color done ok=true`。
- FriendRemark 的 `verifyUserClass 未定位` 仅为启动早期重试，稍后 `安装完成 hooks=1 class=kg5.r3`（此前各版本都如此）→ 并非失败。

### vc2280–2282 会话优先级 SQL 路线（2026-12-19 12:54–13:01）
- 根因：8.0.81 没有满足 `installComparator` 条件的类（DexSQL：有 compareTo(Object):int 的类没有一个有会话字段；带 l4 类型字段的只有 2 个非 comparator 类）。
- 修复：comparator 失败时走 SQL 路线：
  - 主列表 `MicroMsg.Sql.SelectSql` 的构造器 (String,String[],long,boolean,boolean) before 改写 `order by flag desc, conversationTime desc` → `order by (flag & 1<<62) desc, CASE username ... END desc, conversationTime desc`；
  - `zt5.a1.notifyDataSetChanged` before 对 MvvmList.o 重排（item.d → e1() / field_flag / field_conversationTime）；
  - 另 hook `ym5.d0 / ym5.b0 / md3.l` 的 `C(String,String[])`。
- 真机：设「萍萍」优先级 10 → 重启后顺序 追梦赤子心/文件传输助手/陈/秋艳 → 萍萍 → 公众号/服务号/郭诏鹏…（原 秋艳/陈 置顶内顺序对调，按 conversationTime tiebreak）；设 0 → toast「已恢复默认排序」且顺序恢复（秋艳→陈，郭诏鹏→萍萍）。
- 子开关「长按会话设置优先级」默认 false，本次测试时打开。

### ArticleAds 8.0.81 锚点发现（进行中，未提交代码）
- 8.0.81 的 `plugin.webview.core.f3` 已不在；对应类为 `y85.f3`：`p(Lcom/tencent/xweb/WebView;Ljava/lang/String;)V`，方法字符串含 `WebView-Trace onPageFinished#`、`WebViewRenderReporter.onPageStart failed`（与 8.0.80 f3 一致）。
- 试验（vc2283–2287）：放宽版本门限到 8.0.80/8.0.81、8.0.81 用 y85.f3 → `文章广告已挂载 controller=y85.f3`；`finishHook`(p) 会触发（__tmpl__ URL），`onResume` 可拿到文章 URL（isArticle=true）→ dispatch → evaluateJavascript 调用。
- 未解决：evaluateJavascript 后**未收到 ValueCallback 回执**（文章检查=0）；vc2286 曾见 onResume 后 150ms 又有 __tmpl__ URL 的 finishHook 导致 rememberPage 删除 state（竞态）。vc2287 加 keepState 后回执仍未来；原因待查（可能 evaluate 方法在 8.0.81 上不同/JS 回调路径变化）。
- 当前源码已回退试验改动（诊断日志含 AdFeatureLog capture 等全部回退），仅留本条记录。

### vc2289–2293 自动抢红包：8.0.81 netQueue 误选 NetSceneQueueTracker（2026-12-19 14:02–14:31）
- 真机入站红包（用户多次测试）链路：`AddMsgHook fired class=ci5.k4` → `dispatchAddMsg type=49 redPacket=true` → `observe.onMessageReceived kind=red_packet` → `processDetected enabled=true` → `accepted mode=1 delay=0` → trySilentReceive → 构造 n6 请求 → `静默收包 count=1` → 3 次 `收红包响应超时`。**n6.onGYNetEnd 回调从未触发**（recvCallback = 0）。
- 根因：8.0.81 的 `DexFinderQueue.collectKnown` 没有对应类名 → anchor 候选命中 `c71.b0`。该类的字符串是 `MicroMsg.NetSceneQueueTracker` / `#onEnqueueNetScene:` / `#onDequeueNetScene:`，是**队列跟踪器**；`a(o1)V`/`b(o1)V` 只做 tracker 通知，不入队。`send()` 调 void 方法被 normalizeSendResult 当成成功 → 请求根本没发出。
- 修复：`DexFinderQueue.collectKnown` 加 `com.tencent.mm.modelbase.t1`（含 `doSceneImp`、`waitingQueue_size`、`On doscene  mmcgi`；方法 `g(o1)Z`、`h(o1,I)Z`、`d(o1)V`、`onSceneEnd(...,o1)`）；`NETWORK_QUEUE_LOCATOR_VERSION` 3→4 让旧 c71.b0 缓存失效重解析。
- 真机 vc2292：`网络队列解析: class=com.tencent.mm.modelbase.t1 candidates=3 resolved=true` → `Hook成功: com.tencent.mm.modelbase.t1 methods=3` → 14:29:13.967 `recvCallback fired retcode 0` → `收红包响应: sendid=... timingId=...` → `拆红包请求已发送` → `拆红包完成: amount=0.01` → 截图「你领取了追梦赤子心的红包」；自动回复/自动祝福默认关 → 正确跳过。
- vc2293 干净版（无诊断）复验：`Hook成功: com.tencent.mm.modelbase.t1 methods=3`，日志无 RedPacketDiag/verbose 残留。
