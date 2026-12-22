# Hchat 排查指南（维护者版）

目标：线上/测试机出问题时，能在 10 分钟内回答三个问题——**功能入口走到没有、卡在哪一层、下一次该改哪个文件**。
这份文档只管"怎么查"，功能怎么写见 [FEATURE_FRAMEWORK.md](FEATURE_FRAMEWORK.md)，规则见 [MAINTAINABILITY.md](MAINTAINABILITY.md)。

## 一、先记住这张分层图

    设置开关  ui/miuix/**（只读写配置）
      │
    功能入口  hooks/items/<feature>/<Xxx>Feature.kt   ← featureId、onFeatureInit/Install/Destroy
      │
    运行逻辑  <Xxx>Runtime / <Xxx>Hooker / <Xxx>Adapter ← 真正挂钩子、处理消息
      │
    定位层    dexkit/locators/<域>Locators.kt 或 hooks/api/**/*Locator(s).kt
      │
    微信内部  DexKit / 反射 / KavaReflector

排查顺序永远是**自下而上定位、自上而下确认**：先看日志里功能入口的 tag，再顺着入口找 Runtime，最后才看定位器。

## 二、四步排查法

1. **确认功能状态**：设置页开关是否打开；功能是否在 `FeatureRegistry` 注册；`featureId` 是否与日志 tag 对上。
2. **找入口日志**：每个功能的 `Feature` 在安装/跳过时应有明确日志（见第三节）。没有入口日志 = 问题在安装链，不在业务代码。
3. **看分支与参数**：关键 Hook 回调必须打印"命中的条件 + 关键 ID"（talker、msgId、itemId、sessionId），从日志判断走了哪个分支。
4. **才轮到定位器**：只有"找不到类/方法"或"微信版本升级后失效"才需要看 `*Locators.kt`；定位器本身应缓存结果且有降级返回。

## 三、日志规范（必须遵守）

- 统一用 `HLog.e("$TAG ...")`，TAG 用 `[Hchat:<功能>]`。
- 每条日志带**唯一事件名**和**可 grep 的关键参数**，例如：

      HLog.e("$TAG removeGroupNow: talker=$talker id=$id result=ok")
      HLog.e("$TAG locateRevoke: version=8.0.80 hit=true ctor=1")

- 关键路径至少三条：**开始** / **命中条件** / **实际结果（成功或失败 + 原因）**。
- 失败分支必须带异常对象：`HLog.e("$TAG hookMenu 失败", throwable)`。
- 不要打整段 JSON 或聊天内容；只打定位需要的 ID 与状态。

### 骨架日志（不用翻代码就能判断"装没装上"）

`FeatureManager` 在安装/销毁/配置变更时输出统一事件，TAG 固定为 `[Hchat:FeatureManager]`：

| 事件 | 含义 |
| --- | --- |
| `install.start: features=94 termsAccepted=true` | 安装开始，含功能总数与协议状态 |
| `install.skip: id=xxx reason=disabled` | 开关关闭，未安装 |
| `install.ok: id=xxx name=...` | 该功能安装成功 |
| `install.error: phase=init/install id=xxx ...` | 初始化或安装抛错（带堆栈） |
| `install.done: installed=32/94` | 安装结束，成功数/总数 |
| `config.changed: id=xxx key=...` | 设置项变更被分发 |
| `destroy.ok: id=xxx` / `destroy.done` | 功能卸载 |

定位调度器 `DexInstallScheduler` 另有一组事件，TAG 为 `[Hchat:DexInstall]`：

| 事件 | 含义 |
| --- | --- |
| `defer: key=xxx label=... reason=not-ready` | 该功能在等 DexKit 就绪（"装不上"常见原因） |
| `ready: stage=BRIDGE/WARMUP level=.. pending=..` | DexKit 桥接/预热就绪时间点 |
| `retry: key=xxx attempt=2 delayMs=6000` | 定位失败后第 N 次重试 |
| `done: key=xxx ok=true` | 该功能的延迟安装流程结束 |

典型判断：

- 功能"完全没反应"：先 grep 它的 featureId，看是 `install.skip`（开关没开）还是根本没出现（没注册/协议未接受）。
- 功能"时好时坏"：看 `install.error` 是否出现在启动日志里。
- 设置改了没生效：看 `config.changed` 是否打出对应 featureId 与 key。

### 日志开关

设置页 → "日志与异常" → "输出模块调试日志"：测试版默认开启、正式版默认关闭；关闭后 `HLog` 不再写缓冲/文件/LSPosed 日志。

### 崩溃捕获
测试版默认开启崩溃捕获（与日志开关一致，可在「日志与异常」里手动关闭），正式版默认关闭。
开启后崩溃报告会写入 Hchat 日志导出的"崩溃记录"部分（已归档的最近一次 + 未归档的 pending 报告，含 Java/Native/子进程）；
「日志与异常」页还提供 **导出崩溃记录 / 导出并分享崩溃记录**，可单独拿到报告；下次启动时日志里会有一条 `检测到上次异常: ...` 摘要，便于直接检索。

### 功能级日志（头部功能）

| 功能 | 事件 | 含义 |
| --- | --- | --- |
| 语音转发 | `click: source=chat/favorite/favorite-select action=forward/save` | 菜单点击进入处理 |
| 语音转发 | `click.skip: source=... reason=message/activity/voice-file/favorite` | 提前返回原因 |
| 语音转发 | `save.start` / `save.done: ok=... file=... error=...` | 保存语音结果 |
| 语音转发 | `forward.done: ok=...` / `forward.skip: reason=...` | 发送结果 |
| 会话分组 | `menu.add: talker=... groupId=...` | 会话长按菜单已插入 |
| 会话分组 | `menu.click: talker=...` / `menu.action: action=... talker=... groupId=...` | 点击与动作分发 |
| 会话分组 | `menu.result: action=... ok=...` | 移出/置顶/置底结果 |
| 朋友圈防撤回 | `安装完成: hooks=N` / `标记朋友圈撤回: type=... snsId=...` | 朋友圈写入被拦截并打标 |
| 朋友圈防撤回 | `恢复被删朋友圈评论: count=... total=...` | 被删评论已合并回 attrBuf |
| 朋友圈防撤回 | `重写朋友圈查询: ...` | 个人页/时间线 SQL 被改写以恢复已删内容 |
| 朋友圈防撤回 | `强制旧版朋友圈主页: 已拦截 enableFlutterSNSPage` | 旧版主页开关被强制 |
| 消息自动转发 | `命中转发: talker=... type=... targets=... key=...` | 收到消息并匹配到规则 |
| 消息自动转发 | `跳过: talker=... type=... 无匹配规则 reasons=...` | 未命中规则及具体原因（ruleDisabled/sourceMismatch/ownMessage/memberFilter/memberMismatch/kindMismatch/keywordMismatch/noTarget） |
| 消息自动转发 | `发送结果: target=... type=... ok=...` | 每个目标发送的成功/失败 |
| 消息自动转发 | `源消息已撤回，取消待转发: ...` | 源消息撤回导致转发取消 |
| 聊天分组 | `分组长按菜单异步安装: click=... create=...` | 分组页长按菜单（移出/移至/置顶/置底）安装结果 |
| 聊天分组 | `会话长按菜单(聊天分组)异步安装=...` | 首页会话长按"聊天分组"入口安装结果 |
| 聊天分组 | `父级计划: updates=... restoring=... unresolved=...` | 父级归拢计划规模（写入前） |
| 聊天分组 | `父级写入: parent=... size=... ok=...` | 每批 200 个会话的真实 parentRef 写入结果 |
| 聊天分组 | `父级应用完成: successful=... remainingBackups=...` | 本次成功写入数/剩余恢复备份数 |
| 聊天分组 | `虚拟行清理: existing=... removed=...` | 不再需要的虚拟会话行清理数量 |
| 聊天分组 | `移入/移出: talker=... group=... from=... ok=...` | 会话归属变更结果（含原/新分组） |
| 聊天分组 | `移入/移出失败: reason=...` | 账号为空/虚拟会话/目标分组不存在等拒绝原因 |
| 聊天分组 | `删除分组: ids=... ok=...` / `删除分组失败: 目标分组不存在` | 分组删除结果与原因 |
| QQ点歌 | `QQ点歌语音截取: duration=...ms 超过上限 60000ms` | 歌曲超过 60 秒，截取前 60 秒再转 silk（长语音 CDN 链路会闪退） |
| QQ点歌 | `QQ点歌语音跳过: 无法读取音频时长` | 音频无有效时长，放弃语音 |
| QQ点歌 | `QQ点歌语音转换失败: code=...` | mp3→silk 转换失败（不会直接交给微信发送） |
| 自动收款 | `检测到待收款转账: talker=... amount=... payer=...` | 收到待收款转账 |
| 自动收款 | `不自动收款: reason=... amount=...` | 白/黑名单、金额、关键词、禁收时段等拒绝原因 |
| 自动收款 | `自动收款成功: amount=... tx=...` | 收款成功 |
| 自动收款 | `已自动退回: reason=... amount=...` | 拒收并退回成功 |
| 屏蔽消息 | `屏蔽 Hook 安装: count=...` | AddMsg 拦截入口数量（0 表示未找到） |
| 屏蔽消息 | `命中屏蔽: talker=... type=... reason=...` | 消息被拦截及原因（binding.*/default.*/template.*/no-rule/empty-key/self-message） |
| 屏蔽消息 | `屏蔽放行: ... reason=keyword-notify` | 关键词通知需要入库时放行 |
| QQ点歌 | `触发: talker=... keyword=...` | 识别到点歌指令 |
| QQ点歌 | `搜索命中: keyword=... title=... singer=...` | 搜索成功及命中歌曲 |
| QQ点歌 | `搜索未命中/搜索不可用: keyword=...` | 搜索失败原因（未搜到/版权或数字专辑） |
| QQ点歌 | `发送结果: talker=... card=... voice=...` | 音乐卡片/语音的实际发送结果（null=未开启） |
| QQ点歌 | `聊天点歌开关: talker=... allowed=...` | 开启/关闭当前聊天"允许他人点歌" |
| QQ点歌 | `QQ点歌处理异常` | 点歌流程异常，附堆栈 |
| 聊天工具栏 | `安装: start=... stop=... pause=... resume=... player=...` | Hook 安装结果（ChatFooter/AppPanel/GridView） |
| 聊天工具栏 | `抓取失败: AppPanel 未找到` / `抓取失败: MMFlipper 未找到` | 当前聊天"+"面板未就绪/未找到 |
| 聊天工具栏 | `点击失败: 工具当前不可用` / `点击失败: GridView 已回收` | 工具无法转给原生面板点击 |
| 语音播放倒计时 | `开始倒计时: file=... duration=...` | 捕获到微信 SceneVoicePlayer 播放 |
| 语音播放倒计时 | `时长来源=voiceStore/amrHeader/fileDecoder/estimate` | 语音时长解析来源 |
| 语音播放倒计时 | `忽略播放（无法确定语音时长）` / `未找到会话标题，无法显示倒计时` / `找不到 Activity，无法定位会话标题` | 倒计时未生效的原因 |
| 语音播放倒计时 | `已接管会话标题: view=... original=...` / `会话标题探测: talker=... expected=... candidates=...` | 标题是否命中与候选数量 |
| 自定义头像 | `头像 Hook 安装: legacy=... ctor=... modify=... draw=...` | 头像替换入口安装结果 |
| 自定义头像 | `替换头像(` / `头像跳过(应用范围关闭)` | 实际替换或范围拦截（stage=Legacy/Draw） |
| 进退群监控 | `退群系统消息插入失败` / `邀请详情插入失败` | 系统提示插入失败（本地消息 API 未就绪等） |
| 会话分组排序 | `虚拟行写入: group=... pinned=... time=... flag=...` | 虚拟行排序字段 |
| 会话分组排序 | `分组排序:` / `首页列表顺序:` / `首页适配器反射刷新` | 原生列表顺序与刷新结果 |
| 会话分组预览 | `分组行摘要: id=... msgType=... digest=... digestUser=... -> ...` | 分组行预览最终文案 |

| 自定义通知 | `intercept: talker=... msgSvrId=... mode=...` | 原生通知被接管 |
| 自定义通知 | `skip: reason=disabled/no-rule/rule-disabled/dnd-or-mute/wechat-dnd/rule-suppress/at-all-block` | 未接管的判定原因 |
| 自定义通知 | `published: talker=... id=... unread=... merge=...` | 自定义通知已发出 |
| 红包 | `hookAll 开始/完成`、`红包: ... mode=... delay=... rule=...` | Hook 安装与检测到的红包（模式/延迟/命中规则） |
| 红包 | `忽略: <原因>`、`跳过: nu=empty/dup` | 红包被过滤或去重的原因 |
| 红包 | `延迟收款取消: 功能已关闭`、`UI 模式启动失败: 未找到可用收款 Activity` | 延迟/UI 模式失败原因 |
| 红包 | `收红包响应失败: errorCode=...`、`拆红包完成: amount=...` | 静默收款响应与开包结果 |
| 红包 | `请求/跳过/计划/发送`（RedPacketAutoReply 已内置） | 是否回复、为什么跳过、计划几步 |

### 防撤回（WeKit 方案）

实现分三层，排查时按层定位：

1. **拦截撤回系统消息**：Hook 微信写入 `sysmsg` 的入口，命中 `revokemsg` 时直接返回，原消息内容不被改写；
   日志：`拦截撤回系统消息: newmsgid=... selfSent=... xml=...` / `放行自己的撤回: newmsgid=...`；
   若只有 `系统消息Hook: methods=1 installed=true` 而没有拦截日志，说明当前场景走的是别的入库路径（不影响徽标）。
2. **记录撤回**：撤回事件到达时把 `talker:svrId` 持久化；
   日志：`收到撤回事件: talker=... svrId=...`、`已标记撤回消息: ... keys=[...]`。
3. **绑定后打标记**：消息行绑定/重进聊天页时恢复半透明 + "已撤回"徽标；
   日志：
   - `总线绑定: root=... hasMessage=...`（来自 HchatExtra 的 `MessageRowBindBus`；防撤回只订阅总线，不自己安装绑定 Hook）
   - `绑定后标记撤回: key=... attached=true`
   - `绑定后标记跳过: key=... reason=stale-row/talker-mismatch`（同一行更晚的一次绑定覆盖了旧任务，正常）
   - `重放撤回标记: source=enter-450/enter-1200/recall bound=N styled=M`（N=当前绑定行数，M=本次真正上标记的行数）

常见误判：`bound=0` 表示当前没有绑定行（不是"Hook 没装"）；`styled=0` 且 `bound>0` 表示绑定的消息都不在撤回集合里。

**徽标会消失的两类已知原因（都已处理）**：

1. **伪 exit/enter**：微信在暂停、弹窗、切页时会发出 `enter=false` 后立刻 `enter=true`。旧实现会在这两个事件上清空全部行标记，而重放时行还没绑定（`bound=0`），徽标就丢了。
   现在不再整页清空，行复用由 `onMessageBound` 的显式清理负责；日志里如果还看到 `bound=0 styled=0` 且界面已显示行，说明行还没绑定，滚动/重绑后会补上。
2. **overlay 被重建**：微信滚动复用可能重建行的 overlay，导致徽标 View 被移除。preDraw 每帧自检，发现 `badge.parent == null` 会重新挂载，并打限频日志 `徽标重新挂载: row=... ok=...`。

行标记是"视图级"的；不要用"消息库里有没有已撤回字样"来判断。

**误标/记录陈旧的处理**：设置页 → 防撤回 → "清除撤回标记记录"，会清空持久化的 `talker:svrId` 记录并立即移除界面上的徽标（运行中的功能通过偏好项变更监听即时生效，无需重启）。
排查误标时配合日志：`载入撤回记录: count=N`、`打标: key=... content=<消息正文>`、`已清除撤回标记记录`。

排查方式：先按功能 TAG（如 `[Hchat:voice_forward]`、`[Hchat:conversation_group]`）过滤，再按事件名过滤；`click.skip` 能直接说明"为什么这次点击没反应"。

### 查 LSPosed 日志

    # 取最新模块日志
    adb shell "su -c 'ls -1t /data/adb/lspd/log | grep modules | head -1'"
    # 按关键字过滤
    adb exec-out su -c "grep -a -E 'removeGroupNow|locateRevoke' /data/adb/lspd/log/<modules日志> | tail -n 100"

先按功能 tag 过滤，再按事件名过滤；两条命令就能缩小到具体文件。

## 四、三类故障的排查路径

目录：

- 4.1 功能完全没反应（最常见）
- 4.2 功能生效但行为不对
- 4.3 崩溃 / 异常
- 4.4 定位失败（微信升级后最常见）
- 4.5 视图标记类问题（时有时无 / 贴错行）
- 4.6 聊天分组页（自绘浮层，不是微信原生分组页）
- 4.7 标签分组布局类问题（整页下移 / 残留空白）
- 4.8 脚本插件 / Agent 排查
- 4.9 进退群监控与帮助/更新排查
- 4.10 语音播放倒计时（已实现，6.7.0 验证）
- 4.11 聊天工具栏排查
- 4.12 自定义头像排查
- 4.13 会话分组排序与预览排查

### 4.1 功能完全没反应（最常见）

按顺序排除：

1. **开关没生效**：设置页是否写入宿主的 `HchatStorage.preferences(hostContext, ...)`；`BaseFeature.isEnabled` 读取的是否同一个 key。
2. **没安装**：日志里搜该功能 `install`；没有则看 `FeatureManager` 的安装顺序与 `DexReady` 事件是否触发。
3. **装上了但 Hook 没命中**：搜 Hook 点的入口日志；没有则定位器返回 null，转 4.4。
4. **命中了但判断提前返回**：看 Hook 里最早的几个 `return` 条件日志（消息类型、会话、开关）。

### 4.2 功能生效但行为不对

- 先看 Hook 回调日志的参数是否与预期一致（talker/msgId/type）。
- 再看分支：消息类型判断、白名单、免打扰等前置条件最容易误伤。
- 状态类问题（重复、丢失、覆盖）：检查该功能是否只有一个状态所有者；跨线程写入是否有锁和代次判断（见 MAINTAINABILITY 4.2）。
- 时序类问题（打开慢、第一次不生效）：看是不是在 `onFeatureInit` 里做了依赖 `DexReady` 的事。

### 4.3 崩溃 / 异常

0. **先区分 Java 还是 Native**：设置「日志与异常」→ **导出崩溃记录**（或直接导出日志，已含全部崩溃记录）。报告里 `signal=SIGABRT/SIGSEGV` + `pc=libc.so` 属于 Native；`java.lang.*` 堆栈才是 Java。
   - 测试版默认开启崩溃捕获；正式版默认关闭，可在设置里手动开启。
   - 下次启动日志会出现 `检测到上次异常: ...` 摘要。
1. 从 LSPosed 日志找 `HLog.e` 与堆栈，定位到具体功能包。
2. 单个功能崩溃不应拖垮整条安装链：检查该功能是否在 install 阶段抛出（契约要求只记日志）。
3. 临时禁用该功能复现：设置页关闭后重启微信，确认崩溃消失，缩小范围。

### 4.4 定位失败（微信升级后最常见）

症状：日志出现 `locate*: not found` 或 Hook 点静默不触发。

1. 确认微信版本：目标为 8.0.80 / versionCode 3220；**其他版本一律写"未验证"**。
2. 看对应 `*Locators.kt` 的匹配条件（字符串、方法签名、类名前缀）；用 DexSQL 在当前 APK 上重新确认：

       D:\android-build-tools\dexsql.exe query --input <apk> --sql "SELECT ..."

3. 定位器失败要**降级返回 null 并打日志**，不要抛异常；调用方必须能接受 null。
4. 定位缓存按微信版本 + 类加载器隔离；改定位逻辑后确认缓存 key 会变，避免旧缓存掩盖修复。

定位器现在统一输出未命中诊断（命中不刷屏）：

    adb exec-out su -c "grep -a 'Hchat:DexKit' /data/adb/lspd/log/<modules日志> | grep locate.miss | tail -n 50"

格式为 `[Hchat:DexKit] locate.miss: domain=AntiRecallLocators caller=AntiRecallLocators.findLegacyRevokeScene`，
可以直接看出**哪个域、哪个定位方法**在升级后失效；`app/src/main/java/h/Hchat/dexkit/locators/` 下的定位器已全部接入；新增定位器请用 `DexLocate.guard("域名", ...)` 包一层，否则未命中不会有日志。

### 4.5 视图标记类问题（时有时无 / 贴错行）

症状：徽标、角标、水印时有时无，或出现在错误的消息/行上。

排查顺序：

1. **看打标日志的 key 与内容**：`打标: key=... content=...`，确认命中的 key 是否就是该行消息（content 对不上 → 行/消息映射错位）。
2. **确认绑定来源**：日志里搜 `总线绑定: root=... hasMessage=...`。绑定 Hook 由 HchatExtra 安装、经 `MessageRowBindBus` 派发；功能不要自建绑定 Hook（6.9.13 试过，旧消息行不触发，已回退）。
3. **确认清空时机**：搜 `聊天页事件` 是否在标记后立刻出现 `enter=false`/`enter=true`；旧实现整页清空会导致 `重放撤回标记: bound=0`。
4. **确认 overlay 是否被重建**：搜 `徽标重新挂载`；没有该日志但徽标消失，说明 preDraw 自愈没生效。
5. **切换会话残留**：日志搜 `切换会话清理标记: talker=... cleared=N`。防撤回只在"进入的 talker 与上次不同"时清空行标记；同一会话的伪 exit/enter 不清，避免闪标识。若该日志缺失，检查会话事件是否正常。
6. 行复用错位：微信 RecyclerView 复用行 View 时，overlay 徽标会跟着行走、看起来贴到别的消息上。文本快照必须在**首帧非空时补记**（绑定瞬间 TextView 还没文本，打标时抓到空串会让校验失效），之后 preDraw 对比文本变化立即清理。
7. 标记数量对不上：数一下日志里 `打标:` 的条数与界面徽标数，能快速区分"多打"还是"位置漂移"。

布局/位置类问题另见 FEATURE_FRAMEWORK "视图/界面级标记"。

### 4.6 聊天分组页（自绘浮层，不是微信原生分组页）

关键事实：**聊天分组页是模块自己在 decorView 上画的浮层**，不是微信原生分组页，所以微信原生 ContextMenu / 原生分组长按 Hook 对它无效。

实现链路：

1. 首页分组行由 home projection 生成，talker 为虚拟 `wxid_hchat_group_...`；
2. 点击后 `ConversationGroupClickBridge` 拦截 `ChattingUIFragment` / `ConvBoxServiceConversationUI`；
3. 在 `decorView` 上盖自绘 `FrameLayout`（标题栏 + `ScrollView` + `LinearLayout` 行列表），行数据来自 `rconversation` 查询；
4. 行点击 = 打开聊天；**行快捷菜单也必须自己实现**（长按 → 模块"分组快捷设置"对话框），不能指望微信菜单。

排查：

- 页面出现但操作无效：搜 `分组页已显示: N 行`；行点击 `点击分组行: id=...`；行长按 `长按分组行: id=... group=...`；
- 行菜单动作结果：`长按菜单: action=REMOVE/PIN/UNPIN/BOTTOM/UNBOTTOM ok=...`；
- 不要再用 `原生分组页 onActivityCreated` / `分组长按菜单异步安装` 来判断这个页面（那些是给真正的微信原生分组页准备的，本页不会触发）。

为什么不用微信原生分组页：原生分组页返回时会露出"非好友"页/闪屏，这是已记录未解决问题（`docs/KNOWN_ISSUE_GROUP_PAGE_NONFRIEND.md`，6.6.60-test 至 6.6.82-test 均复现），因此当前采用自绘浮层规避；行交互（点击/长按）都在浮层内自行实现。

### 4.7 标签分组布局类问题（整页下移 / 残留空白）

标签栏是盖在首页内容层上的自绘视图，通过列表 `topMargin` 预留高度；坐标跟随原生标题/下拉位移。

排查日志（测试版开日志）：

- `[Hchat:ConversationTabs] 标签切换: 抑制几何调整 ...`：切换标签后 400ms 内暂时不再改列表 `topMargin`（避免刷新期间整页下移再回弹）；
- `[Hchat:ConversationTabs] 几何调整被抑制: current=... desired=...`：本该改间距但被抑制，属正常；
- `[Hchat:ConversationTabs] 更新标签栏坐标失败`：几何计算异常，会临时关闭标签栏；
- `[Hchat:ConversationTabs] publish: selected=...`：确认当前选中的标签。

已修复语义：列表间距 = **原生 base + 标签栏高度**；原生主动改 `topMargin` 时把它当作新 base；关闭功能时恢复最近一次原生 base。若仍然出现残留空白，先确认是否走了 `restoreListGeometry`（`baseTopMargin` 为 null 时不会恢复）。

### 4.8 脚本插件 / Agent 排查

相关日志 TAG（测试版开日志后 grep）：

| TAG | 覆盖范围 |
| --- | --- |
| `[Hchat:ScriptAgent]` | 请求/会话/校验/工作区事务/附件恢复失败 |
| `[Hchat:codex]` | Codex 配置读写、拉取模型列表、测试连接 |
| `[Hchat:CodexWeb]`、`[Hchat:CodexWebGuard]`、`[Hchat:CodexWebUpdater]` | 网页版运行环境、保活、更新 |
| `[Hchat:CodexUpdater]` | Codex 二进制下载/校验/更新 |
| `[Hchat:Proot]`、`[Hchat:Term]` | 终端环境与会话 |

排查顺序：

1. **插件生成失败**：搜 `插件生成失败` / `上下文压缩失败` / `异步保存会话失败`；
2. **模型不通**：搜 `拉取模型列表失败` / `测试连接失败`，核对 baseUrl、apiPath、endpointMode、模型名、鉴权头（自定义头不能覆盖 Authorization，除非开启允许覆盖）；
3. **工具不执行**：确认工具名在 workspace / reverse / skills catalog 中；写操作（write_file、apply_patch、replace_text、run_shell、run_command）需要审批；
4. **技能无效**：SKILL.md 必须是 YAML 头（`---` 开始，`name` 为小写字母/数字/短横线），否则保存失败并给出原因；
5. **工作区事务失败**：搜 `恢复插件目录失败` / `清理插件事务备份失败`，先 `workspace_status` + `show_diff` 再重试；
6. **超长工具结果**：返回 `handle` 与 `nextOffset`，用分页读取工具继续，不要重复整段调用；
7. **MCP**：响应必须是 JSON-RPC 2.0 且 id 匹配；SSE 必须用空行结束事件；响应上限 4 MiB；
8. **网页搜索**：内网/保留地址会被拒绝（SSRF 防护），`fdfe:dcba:9876::` 段视为系统代理地址放行。

对应单测集中在 `app/src/test/java/h/Hchat/hooks/items/script/agent/`（Agent 解析、补丁、技能、MCP、工具、URL 防护等）。

### 4.9 进退群监控与帮助/更新排查

日志前缀：`[Hchat:group_leave_monitor]`（进退群监控）、`[Hchat:Settings]`（设置页）、`[Hchat:LocalMessage]`（系统消息插入）。

**进退群提示时间**
- 设计行为：退群/邀请详情只插入**一条**系统消息（与微信原生系统提示同类），时间行交给微信自己渲染；不要额外插入“时间”文本消息（原生时间行不可点击，额外消息会显得不一致且可被选中/长按）；
- 若没有时间行：与微信原生消息规则一致，通常只有与上一条消息间隔足够久（约 5 分钟）或跨天时才会显示时间分隔；
- 若提示本身没出现，搜 `退群系统消息插入失败` / `邀请详情插入失败`（多为本地消息 API 未就绪）。

**设置页初始版本**
- 当前初始版本不再展示独立「使用说明与反馈」入口，也不在首次打开时弹出使用说明；
- 调试日志仍可在「设置 → 调试」开启并通过「导出并分享 Hchat 日志」导出。

**更新提示**
- 更新检查只读本 fork GitHub Releases（`https://github.com/YooShare/Hchat-alt-entry/releases`），仅接受自 `261223001` 起的 `YYMMDDNNN` 日期版本；继承的旧 semver 版本不作为当前系列更新，不再依赖原作者服务端 `/v1/module/update`；
- 「关于」下方会根据缓存显示常驻「发现新版本」入口；忽略版本记录在 `ignored_version_code`；
- 检查失败时在「关于 → 版本」点击可重试，日志搜 `检查更新失败`。

### 4.10 语音播放倒计时（已实现，6.7.0 验证）

目标：播放聊天语音时，把剩余秒数追加到**会话标题（昵称）后面**（不再用浮窗，也不改语音气泡）。6.7.0 已随其余功能一起验证通过。当前实现文件：

- 运行时：`app/src/main/java/h/Hchat/hooks/items/voicecountdown/VoiceCountdownRuntime.kt`
- 定位器：`app/src/main/java/h/Hchat/dexkit/locators/VoiceCountdownLocators.kt`
- 设置页：`app/src/main/java/h/Hchat/ui/miuix/VoiceCountdownMiuixPage.kt`
- 日志 TAG：`[Hchat:VoiceCountdown]`

已确认的关键事实（微信 8.0.80 / 3220）：

1. 聊天语音**不走**系统 `android.media.MediaPlayer`，Hook 系统播放器等不到事件；
2. 真实播放入口是 `MicroMsg.SceneVoicePlayer`（混淆类 `am.x`）：
   - `t(Ljava/lang/String;ZZI)Z`：播放，日志字符串 "start file name:[%s] speakerOn:[%b], isFullPath: %s, type: %s, userType: %s"；
   - `stop(Z)V`、`a(Z)Z`（暂停）、`resume()Z`；
   - DexKit 用上述 start 日志字符串定位，运行时不直接调 DexKit；
3. 播放事件能捕获到完整语音路径（`/data/user/0/com.tencent.mm/MicroMsg/<account>/voice2/**/msg_amr_*.amr`）；
4. 时长解析兜底链：微信语音库 `WeChatApis.media().voices().storedDurationMillis(fileName)` → AMR 帧头解析 → 系统解码器 → 按码率估算（日志会写 `时长来源=voiceStore/amrHeader/fileDecoder/estimate`）；
5. 语音库按文件名查不到时长（已尝试带路径/带扩展名/去 `msg_amr_` 前缀等形式）；
6. 标题查找需要当前 Activity：`WeChatApis.currentActivity()` 可能为空，已加 `ActivityThread.mActivities` 反射兜底；
7. 显示秒数向下取整，避免比语音消息上写的 N″ 多 1（时长估算可能略大于真实值）；
7. 播放倍速会影响倒计时准确度，后续需要读取倍速或按播放进度计算。

排查关键字：

```text
[Hchat:VoiceCountdown] 安装: start=... stop=... pause=... resume=... player=...
[Hchat:VoiceCountdown] 定位语音播放器失败
[Hchat:VoiceCountdown] 开始倒计时: file=... duration=...
[Hchat:VoiceCountdown] 时长来源=... duration=...
[Hchat:VoiceCountdown] 时长库未命中: candidates=...
[Hchat:VoiceCountdown] 忽略播放（无法确定语音时长）
[Hchat:VoiceCountdown] 找不到 Activity，无法定位会话标题
[Hchat:VoiceCountdown] 已接管会话标题: view=... original=... duration=...
[Hchat:VoiceCountdown] 未找到会话标题，无法显示倒计时
[Hchat:VoiceCountdown] 会话标题探测: talker=... expected=... candidates=... texts=...
[Hchat:VoiceCountdown] 找不到 Activity，无法定位会话标题
[Hchat:VoiceCountdown] 停止倒计时: reason=...
```

后续方向：优先按"播放进度"驱动倒计时（如果 SceneVoicePlayer 暴露 `getNowProgress/isPlaying`），避免依赖文件时长；同时观察气泡行定位是否稳定（播放动画/图标状态）。

标题定位判读：`会话标题探测 candidates=0` 说明顶部区域没找到 TextView（可能标题不在 decor 顶部/不是 TextView）；`texts=...` 可对照真实标题文本；`未找到会话标题` 说明 `currentTalker()/displayName()` 拿到的名称与标题不一致；`已接管会话标题` 表示已成功追加，停止后应恢复原标题。

### 4.11 聊天工具栏排查

功能位置：设置 → 实用 → 聊天 → 聊天工具栏（默认关闭）。日志 TAG：`[Hchat:ChatToolbar]`。

已确认实现方式：

- Hook `com.tencent.mm.pluginsdk.ui.chat.ChatFooter` 构造/挂载/测量生命周期，在输入区容器顶部插入自绘 `HorizontalScrollView`；
- 工具来源是当前聊天 `AppPanel` → `MMFlipper` → `GridView` 的条目，点击时转给 GridView 自己的 `OnItemClickListener`（等价于点微信"+"面板）；
- "系统拍摄"= 相册项长按；"快捷回复"= Hchat 自己弹窗发送文本；
- 设置保存后通过 `notifySettingsChanged` 热更新已注入的工具条。

排查顺序：

1. 工具条完全不出现：搜 `install: 功能未开启` / `安装失败: footer 类未找到` / `安装失败: footer 构造器未找到` / `注入失败: 输入区容器未找到`；
2. 工具条出现但为空/只有快捷回复：
   - 若日志是 `抓取失败: GridView 未找到 flipper=... children=0`，说明微信“+”面板尚未初始化（MMFlipper 无子 View），工具栏会保持隐藏；先手动点一次“+”再回聊天观察搜 `抓取失败: AppPanel 未找到` / `抓取失败: MMFlipper 未找到` / `读取面板 itemView 失败` / `面板存在但未解析到工具`；可先手动点一次微信"+"让面板完成初始化，再回聊天；
3. 点击无反应：搜 `点击失败: 工具当前不可用` / `点击失败: GridView 已回收` / `OnItemClickListener 字段未找到`；
4. 快捷回复：搜 `快捷回复: 尚未配置内容` / `快捷回复发送失败` / `快捷回复已回填输入框`；
5. 设置改了不生效：搜 `设置开启: 安装 Hook ok=` / `设置变更注入失败` / `设置变更刷新失败`。

注意：工具按微信"+"面板的**中文标题**匹配（相册/拍摄/视频通话/语音通话/转账/收藏/位置/红包/礼物/语音输入/接龙/个人名片/文件/音乐）；微信语言或版本变化导致标题变化时会跳过对应工具并记日志，不会影响微信本身。

### 4.12 自定义头像排查

功能位置：设置 → 实用 → 美化 → 自定义头像。日志 TAG：`[Hchat:CustomAvatar]`。

实现要点：

- 全局替换微信头像绘制：Hook `AvatarDrawable` 的 legacy 静态入口 + 头像 worker 的构造/`modify`/`draw`；
- 每个 wxid 用文件保存头像（路径在 `Hchat/custom_avatars/<sha256>.png`），按"应用范围"（聊天/会话列表/通讯录/资料页/朋友圈/其他）决定是否替换；
- 应用范围开关的**运行时默认值必须与设置页初始展示一致**（历史 bug：UI 默认开、运行时默认关，导致"设置后无效"）。

排查顺序：

1. 搜 `头像 Hook 安装: legacy=... ctor=... modify=... draw=... player=...`，确认四个入口都装上；
2. 搜 `保存自定义头像: wxid=... path=... size=...`，确认图片真的落盘；
3. 搜 `绑定头像 Drawable(ctor/modify): wxid=...`，确认 wxid 绑定到了绘制对象；
4. 搜 `替换头像(Legacy/Draw): wxid=... surface=...`，确认实际替换；
5. 只有 `头像跳过(应用范围关闭): wxid=... surface=... enabled=... chat=... conversation=... otherUi=...` → 对应范围开关是关的（或旧配置默认值不一致），到设置里重新打开并保存；
6. 设置页显示"已设置头像"但聊天不生效：确认微信进程里读到的设置目录是 `/data/user/0/com.tencent.mm/Hchat`，且头像文件存在、可解码。

### 4.13 会话分组排序与预览排查

功能位置：首页聊天分组（虚拟分组行）。日志 TAG：`[Hchat:ConversationGroup]`、`[Hchat:ConversationGroupHome]`。

已确认的关键机制：

- 分组虚拟行写入 `rconversation` 表；**实测微信普通会话的 flag = TOP 位 + 最新会话时间(ms)**，所以置顶/非置顶虚拟分组都写同一格式：`(1L shl 62) + conversationTime`。写 0 会被 flag DESC 排到所有普通会话之后；
- 首页列表实际由微信内存中的会话列表渲染；SQL 游标重排并不总会执行，因此排序必须依赖原生 flag/时间字段，不要依赖事后游标重排；
- 返回首页时需要主动刷新原生列表适配器（`Launcher onResume 刷新首页分组顺序` → `首页适配器反射候选/首页适配器反射刷新`），否则顺序会停留在返回前的旧位置，滑动后才恢复；非置顶分组仍排在底部时，先确认 `虚拟行写入` 的 flag 是否为 `TOP位 + time`，以及数据库 `rconversation.conversationTime` 是否为毫秒；
- 分组行预览优先解析 `rconversation.content`，退化时回退 `digest`/`digestUser`（图片等非文本消息不会显示成 "[消息]"）。

排查顺序：

1. 顺序不对：搜 `虚拟行写入: group=... pinned=... time=... flag=...` 确认置顶与时间；搜 `首页列表顺序:` 看微信原生返回的真实顺序；搜 `首页投影刷新: refreshers=`、`首页适配器刷新` 确认刷新是否触发；
2. 返回首页后顺序异常、滑动后正常：重点看 `Launcher onResume` 是否出现、`首页适配器反射候选` 是否为 0（RecyclerView 未找到时不会刷新）；
3. 置顶分组之间顺序不对：确认 flag 是否写成 `TOP 位 + 时间`，而不是 `Long.MAX_VALUE - order`；
4. 预览显示 "[消息]"：搜 `分组行摘要: id=... msgType=... digest=... digestUser=... content=... -> ...`，确认 digest 是否为空、msgType 是否为图片/语音/视频类型；
5. 分组行数量/成员异常：搜 `父级计划`、`父级应用完成`、`虚拟行清理: existing=... removed=...`。

## 五、按功能找代码

完整索引见 [MODULE_MAP.md](MODULE_MAP.md)（自动生成，含 featureId → 入口 Feature / 运行类 / 设置 Provider / 设置页 / 域定位器）。

只记三个入口：

1. 知道 **featureId**（设置项或日志 tag）：直接查索引表；
2. 只知道 **设置页名字**：在 §app/src/main/java/h/Hchat/ui/miuix/§ 找同名文件，文件里 import 的 Feature 类就是入口；
3. 什么都不知道：按日志里的 TAG（§[Hchat:<功能>]§）反查功能包，§rg "\[Hchat:" app/src/main/java/h/Hchat§ 找 TAG 定义处。

索引是脚本生成的：改功能入口/新增功能后运行 §node scripts/gen_module_map.cjs§ 并一起提交，CI 会校验它是否最新。

## 六、测试与验证入口

- 日志 TAG → 源码索引：`docs/LOG_TAGS.md`；
- 脚本用途/状态：`docs/SCRIPTS.md`；
- 当前未完成/待验证：`docs/KNOWN_ISSUES.md`；
- 发布前检查：`docs/RELEASE_CHECKLIST.md`；
- Gradle 测试清单（自动生成）：`docs/TEST_INVENTORY.md`。

| 目的 | 命令 | 期望输出 |
| --- | --- | --- |
| 一键回归（推荐） | `node scripts/verify_all.cjs` | `全部回归通过（16 项）`；`--static` 只跑不编译的 13 项；加 `--gradle` 连单测 |
| 架构门禁（提交前必跑） | `node scripts/check_architecture.cjs` | 末尾 `架构门禁通过` |
| 模块索引最新 | `node scripts/gen_module_map.cjs --check` | `模块索引已是最新` |
| 日志关键字与文档一致 | `node scripts/check_doc_logs.cjs` | `文档日志关键字检查通过` |
| 文档相对链接 | `node scripts/check_doc_links.cjs` | `文档相对链接检查通过` |
| 正式版工作流 | `node scripts/check_release_workflow.cjs` | `正式版工作流检查通过` |
| 帮助/反馈文案 | `node scripts/check_help_texts.cjs` | `帮助/反馈文案检查通过` |
| 功能注册边界 | `node scripts/check_feature_registration.cjs` | `功能注册检查通过` |
| 设置入口分组 | `node scripts/check_settings_entry.cjs` | `设置入口检查通过` |
| 脚本清单 | `node scripts/check_scripts_documented.cjs` | `脚本清单检查通过` |
| 测试清单/包名 | `node scripts/gen_test_inventory.cjs --check` | `测试清单已是最新` |
| 基线数字一致 | `node scripts/check_maintainability_baseline.cjs` | `可维护性基线数字一致` |
| Gradle 单测（新测试都放这里） | `gradle :app:testDebugUnitTest` | `BUILD SUCCESSFUL` |
| 会话分组父级运行时切片 | `node scripts/run_conversation_group_parent_runtime_tests.cjs` | `92 assertions passed` |
| 标签生命周期切片 | `node scripts/run_conversation_tabs_lifecycle_tests.cjs` | `23 scenarios, 156 checks, 0 failures` |
| SNS 视频定位切片 | `node scripts/run_sns_video_locator_runtime_tests.cjs` | 全部 `PASS` |
| 设备冒烟 | 按 [SMOKE_TEST.md](SMOKE_TEST.md) 的四步法执行并记录 | 记录测试包版本与结果 |

切片脚本依赖本机 Gradle 缓存的 Kotlin 编译器（脚本会自动匹配已装版本）。**新增测试一律写成 Gradle 单测；切片脚本只允许减少。** 语音切片已删除，其 DexFinder 校验器由 `DexFinderPredicatesVoiceTest` 覆盖。

门禁只对**硬规则**失败：DexKit 直调越界、hooks 反向依赖 UI 入口、测试脚本硬编码 Kotlin 版本、新增源码切片测试。
**没有任何文件行数限制**：不要为了数字拆文件，也不要为了数字保留不合理的拆分。

## 七、已修复问题（案例库）

### 防撤回标识"时有时无 / 贴错消息 / 跨会话残留"（2026-12）

最终稳定链路：HchatExtra 安装消息行绑定 → `MessageRowBindBus` 派发 → 防撤回订阅并打标。

踩过的坑（都已修复，回归时优先核对）：

1. **自建绑定 Hook 不可靠**（6.9.13 试过）：只对新建行触发，旧消息行不派发，已撤回消息重开聊天页看不到标记 → 回退为总线订阅。
2. **enter/exit 整页清空**：微信暂停/弹窗会发成对伪事件，清空后重放时行未绑定（`bound=0`），标记丢失 → 只在"进入的 talker 与上次不同"时清理。
3. **行复用导致徽标错位**：RecyclerView 复用行时 overlay 徽标跟着行走；文本快照必须首帧补记（绑定瞬间还没文本）。
4. **孤儿徽标**：清理时行已脱离窗口，overlay 移除失败，徽标跟随复用行进其它会话 → 附着重试 + preDraw 自检（`styledRows` 无此样式就摘徽标）。
5. **adapter 绑定不能用来打标**：position/payload 解析出的行根可能是列表容器，会把 A 的 key 贴到 B 行。

关键日志：`总线绑定`、`打标: key=... text=... source=`、`切换会话清理标记`、`重放撤回标记: bound/styled`。

### 进退群提示时间行与原生不一致（2026-12）

- 现象：退群/邀请提示前多出一条“时间”样式的灰字，可被长按/选中，与微信原生时间行不一致；
- 根因：为给提示补时间，额外插入了一条只含时间的系统消息；
- 修复：只插入提示本身（一条系统消息），时间行完全交给微信原生渲染；原生按间隔/跨天规则决定是否显示；
- 回归：test.287（`c5c140e`）；日志搜 `退群系统消息插入失败` / `邀请详情插入失败` 判断提示是否插入成功。

### 标签分组点击后首页下移回弹 / 关闭后残留空白（2026-12）

- 现象：点标签后微信首页整体下移再回弹，像"下拉小程序只拉一半又松开"；或关闭标签栏后列表顶部留白。
- 根因：切换标签触发列表重建/刷新，几何逻辑在刷新期间重复应用 `topMargin`；`baseTopMargin` 只写 null、恢复路径失效。
- 修复：切换后 400ms 抑制几何重排；间距改为"原生 base + 标签栏高度"，原生改 margin 时更新 base，关闭时恢复 base。
- 回归：`scripts/run_conversation_tabs_lifecycle_tests.cjs`（23 场景 156 断言）+ 设备冒烟。

### 点歌语音导致微信 Native 闪退（2026-12）

- 现象：点歌"发送语音"时微信闪退，卡片正常；Hchat 日志到菜单点击即中断，无 Java 堆栈。
- 捕获到的 Native 报告：`SIGABRT`、`thread=RenderThread`、寄存器内 ASCII 为 "corrupted frame pointer (likely due to memory corruption)"。
- 根因：旧实现把下载的 **mp3 直接交给微信语音发送接口**，微信语音链路只接受 silk，原生媒体管线被非法格式触发 abort。
- 修复：`QQMusicOrderRuntime.sendTrackAsVoice` 先下载 mp3 并读时长；≤60 秒直接 `AudioTransformBridge.autoToSilk` 后台转 silk；>60 秒解码 PCM 截取前 60 秒再编码 silk，最后带 duration 发送（禁止把 mp3 直接交给微信，也禁止把超长音频交给长语音 CDN 链路）。转换/时长读取失败只记日志并回退提示。
- 补充（2026-12-03）：尝试改为"整首 silk + 完整时长"走 CDN 长语音链路后，再次出现 Native 闪退（SIGSEGV、libgui.so、binder 线程），已回退并固定为 ≤60 秒截取方案。
- 回归要点：任意长度歌曲都不应闪退；>60 秒歌曲应截取前 60 秒；日志出现 `QQ点歌语音截取/转换失败` 属预期。

## 八、修复完成的标准

修复一个 bug 至少留下：

1. 一条关键路径日志（成功或失败），能被上面命令找到；
2. 一个能复现的验证步骤（真机操作路径或测试脚本）；
3. 如果改了定位逻辑，写明"目标微信版本 8.0.80 已验证 / 其他版本未验证"。
