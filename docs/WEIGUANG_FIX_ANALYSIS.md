# 微光已修 / Hchat 待移植对照（8.0.81，2026-12-16）

- Hchat 基线：`42c8f75`（分支 `feat/libxposed-102`，已带 `conversation_recycler_view` 实验开关）。
- 微光基线：本地 `D:\github\weiguang`，HEAD `0c72f69`（v261216.03，2026-12-16 03:09）。
- 方法：只读微光 docs / commits / 源码，与 Hchat 源码逐条对照；**本轮未改 Hchat 代码**，也未在 Hchat 真机启用「标签分组」复现。

## 0. 结论速览

| # | 微光已解决的问题 | 微光证据 | Hchat 现状 | 判断 |
| --- | --- | --- | --- | --- |
| 1 | 标签分组切标签（全部→未读）闪一帧，露出「最近」下拉页 | `dbfcc6b`（ListView）、`ebc83cb`（RV 预调） | 未移植：没有 footer 预调；仅有 topMargin 抑制、离开未读时清 ItemAnimator 的旧缓解 | **可直接移植（优先）** |
| 2 | 同一闪屏的 RecyclerView 宿主分支：`ConversationRecyclerView.o1()` 预调 | `ebc83cb` | 缺 `o1()` 预调 | 与 #1 同一个修法 |
| 3 | 聊天分组在 RecyclerView 首页闪退（`p16.n0` hook 误伤聊天页 adapter、`getItemId` 未映射） | `54f94a6` | Hchat 没有 `p16.n0` 首页行注入 hook | 不适用（微光自家行注入设计特有） |
| 4 | 聊天分组行长按/点击错位、置顶被分组行顶下 | `c2a8d8f`、`43520a8`、`dceed2a`、`4b6ccab` | Hchat 用真实虚拟会话 + 原生页面，无插入行改下标 | 不适用 |
| 5 | 互斥切换标签分组后列表截断 | `451bcf3` | 微光 `chat_groups` 行注入 + `conversation_tags` 互斥特有；Hchat 同时开两个功能未验证 | ⚠ 待验证，不是同机制 |
| 6 | 群聊归拢返回两次 / 分组页返「非好友」页 | **无** | 未修 | ❌ 微光也未解；微光改用「首页内联分组行」避开原生分组页 |

## 1. 标签分组闪屏（用户点名）

### 1.1 微光根因

微光 `conversation_tags` 的 `ConversationTagsFeature.kt` 注释（当前文件 212–218 行）把根因写得可量化：

- 切标签后 SQL 谓词让 adapter 条数骤减（实测 57→18）。
- 下一次 `ListView.layoutChildren` 进入 `correctTooHigh`，拿**旧 footer 高度**算 bottom 缺口（实测 1864px），执行 `offsetChildrenTopAndBottom(1864)`。
- `TaskBarContainer` 从 `top=-2400` 被拉到 `-536` 一帧，露出「最近」下拉页 → 看见闪屏。
- 微信自己在 `onLayout` 末尾的 `i()→h()`（checkEmptyFooter）才按新 count 把空 footer 撑高（219→2230），**晚了一拍**。

### 1.2 微光修法（提交 `dbfcc6b`，2026-12-16 00:42）

`fix(conversation_tags): 切标签不再闪「最近」下拉页（notify 后预调 checkEmptyFooter）`

- `ConversationTagsFeature.kt:61` 新增 `tabSwitchUntil`；`selectTab`（866–869 行）在切标签时置 `SystemClock.uptimeMillis() + 600L`。
- `precheckEmptyFooterAfterNotify()`（219–238 行）：只在 600ms 窗口内、**notifyDataSetChanged 之后（布局前）**预调一次：
  - ListView 宿主：`lv.javaClass.getMethod("h").invoke(lv)`（checkEmptyFooter）。
  - RV 宿主（v115，`ebc83cb`）：`lv.javaClass.getMethod("o1").invoke(lv)` = `ConversationRecyclerView.doCheckEmptyFooter` → `m1()` 算高度 → `k1() applyEmptyFooterHeight(E2)`。提前按新 count 算好 footer 高度，RV `onLayout` 里「footer height changed」的锚点重设（`scrollToPositionWithOffset`）不再触发一帧跳动。
- 触发点：`zt5.a1.notifyDataSetChanged` after（255–269 行）与 `androidx.recyclerview.widget.f2.notifyDataSetChanged` after（241–252 行）都调 `precheckEmptyFooterAfterNotify()`。
- 文档：`PROJECT-CARDS.md:72` T63「修标签分组切换标签（全部→未读）时屏幕会短暂闪一下…无可见闪帧」；`docs/MODULE_MAP.md:95` v115 条目。
- 现场数字（57→18、1864px、-2400/-536、219→2230）来自微光注释中的真机实测；微光自己的 commit 为「已修」，本轮未复测。

### 1.3 Hchat 现状（同一路径没有覆盖）

- 标签切换：`ConversationTabsRuntime.kt:514-530` `select()`
  - 518 行：`suppressGeometryUntil = now + 400ms`（只抑制 topMargin 几何调整，对应旧反馈「下拉小程序只拉一半又松开」）。
  - 520–524 行：只有 **离开 `unread` 标签** 才 `beginTemporaryAnimatorDisable(...)`（旧修：RV ItemAnimator 预测动画在 `onLayoutChildren` 里 offsetChildrenVertical(1588)，TaskBarContainer top -2068→-480 大块空白；`AGENTS.md:95`）。
  - 528–529 行 → `requestRefresh()`（80ms 后）与 `scheduleHostAdapterRefresh()`（120ms 后）。
- 刷新：`ConversationTabsRuntime.kt:579-585` `refreshHostAdapters()` → `ConversationGroupHomeProjection.refreshFromAdapter(adapter)`
  - `ConversationGroupHomeProjection.kt:434-461`：调 update 方法 → **460 行 `KavaReflector.invokeMethod(adapter, "notifyDataSetChanged")`** 之后没有预调。
  - 全仓库 `git grep checkEmptyFooter|doCheckEmptyFooter|correctTooHigh|EmptyFooter` = 0 命中；`conversationtabs` 没有 `notifyDataSetChanged` 的 Hook。
- Hchat 已能识别双宿主：`ConversationTabsRuntime.kt:264-270` 同时认 `ConversationListView` 与 `com.tencent.mm.ui.conversation.recycler.ConversationRecyclerView`。
- 8.0.81 真机日志（2026-12-16 12:56）`[Hchat:ConversationGroupHome] 投影安装路径: legacy=0 modern=1 updates=2`，`[Hchat:ConversationTabs] 配置加载: enabled=false`：投影可安装，但标签分组默认没开。
- 结论：Hchat 的旧 ORV 缓解只覆盖「离开未读」的 ItemAnimator 预测动画；**Weiguang 这条 footer 高度预调（ListView `h()` / RV `o1()`）没有移植**。在 8.0.81 默认 ListView 宿主下，All→未读 条数骤减走的正是 correctTooHigh 路径。

### 1.4 移植建议（尚未实施）

目标文件：`hooks/items/conversationtabs/ConversationTabsRuntime.kt`（+ 视需要 `ConversationGroupHomeProjection.refreshFromAdapter`）。

1. `ConversationTabsRuntime` 增加 `@Volatile tabSwitchUntil = 0L`；`select()` 开头设 `SystemClock.uptimeMillis() + 600L`（与微光一致；见下面的时序注意）。
2. `refreshHostAdapters()` 调完 `refreshFromAdapter(adapter)` 后（同在主线程，紧接着 notify 返回、布局仍未来得及发生），对 `host.list ?: findConversationList(host.root)` 调 precheck。
3. 新增 `precheckEmptyFooterAfterNotify(list: View?)`：
   - 不在窗口内直接 return；
   - `list is android.widget.ListView` → 反射 `getMethod("h")`；
   - `list.javaClass.name.contains("ConversationRecyclerView")` → 反射 `getMethod("o1")`；
   - 全部 `runCatching` + `HLog.d("[Hchat:ConversationTabs] 预调 checkEmptyFooter ...")`，失败 `HLog.e`（混淆方法名随版本变的 fail-safe）。
4. 时序注意：Hchat `requestRefresh` 是 80ms + 350ms 重试（最多 5 次），比微光的通知链长；600ms 窗口可能错过后续重试的 notify。建议窗口按「本次标签切换的 refresh 代次」保持有效（每次 refresh 都重新 arm 窗口，直到代次结束），不要只按 select 时刻 600ms 硬截止。
5. 若想更贴近微光：可在 `refreshFromAdapter` 内 notify 的同一函数末尾回调 precheck（两个调用方中只有 `ConversationTabsRuntime.refreshHostAdapters` 和 `ConversationGroupClickBridge` 需要 tab 窗口判定）。
6. 验证：启用标签分组 → screenrecord 60fps 录「全部→未读→全部」逐帧看有无「最近」下拉页/空白帧；同时可 dump `TaskBarContainer` 的 top 是否再从 -2400 跳 -536；再测未读→其他、群聊、自定义标签。

## 2. 微光其它 chat_groups 已修 bug 的适用性判断

| 提交 | 微光修了什么 | 机制 | Hchat 是否同样有 |
| --- | --- | --- | --- |
| `4b6ccab` | 置顶会话保持在最顶，分组行只在非置顶区混排 | 微光往 zt5.a1 数据里插虚拟行，按 flag 2^62 拆置顶区 | 不适用：Hchat 的虚拟分组是真实 rconversation（虚拟联系人），排序交微信原生 flag |
| `c2a8d8f` | 长按菜单 position 校正，修复群聊长按无菜单 | 插入行后 holder.p 是原索引，需换回显示位 + header | 不适用：Hchat 不会插行改下标 |
| `43520a8` | 分组行长按操作作用于分组自身 | 同上 position 映射 | 同上 |
| `dceed2a` | 点击普通会话「陈」进入分组 — 点普通会话 position 校正 | 同上 | 同上 |
| `451bcf3` | 互斥切换到标签分组后列表截断（setAdapter 重置 ListView + 启用后主动应用标签） | 微光 chat_groups 与 tags 互斥，切回时 adapter 被重设 | **未验证**：Hchat 若同时开「聊天分组」「标签分组」会怎样，建议真机回归；不是同机制 |
| `54f94a6` | RV 闪退：p16.n0 hooks 只门控 eu5.x + 新增 getItemId 映射 | Hchat 无 p16.n0 首页行注入 hook（grep 0），不会误伤聊天页 adapter | 不适用 |
| `15b9a00`、`2a9d399`、`919f7df` | 分组菜单增强/原生弹层/组内 header 等 | 微光自家交互增强，非 Hchat 的 bug | 功能参考，非 bug |

## 3. 微光也没有解决的 Hchat 未解项

- **群聊归拢返回两次**（Hchat `docs/KNOWN_ISSUES.md:51`）：微光没有 Hchat 这种「虚拟联系人 → 原生 ConvBox 分组页」实现。微光 `docs/群聊归拢功能调研.md:17,137-140` 明确建议不要照抄 Hchat 的 30+ 文件虚拟联系人+parentRef 体系；其 `ChatGroupsFeature` 是首页内联分组行（v105），返回处理是 hook `LauncherUI.onBackPressed` / `MainUI.onKeyDown` 关闭组内视图并消费（`ChatGroupsFeature.kt:704-740`），与 ConvBox 的 Fragment 返回栈无关。
- **聊天分组页返回「非好友」页**（Hchat `docs/KNOWN_ISSUES.md:10`）：微光 `docs/DEBUGGING.md:279` 记录「为什么不用微信原生分组页：原生分组页返回时会露出'非好友'页/闪屏，这是已记录未解决问题…因此当前采用自绘浮层规避」——这是**换设计规避**，不是可移植的返回键修复。
- **群聊 @ 高亮**：微光仓库 grep `@高亮|at_highlight|AtHighlight` = 0，未做。
- **新好友自动备注** / **视频播放器内模块转发**：微光无对应实现（`auto_friend_remark` 0 命中）；未给出结论。
- 其它 8.0.81 锚点（防撤回、朋友圈防撤回、语音转发、去广告、原图、模拟扫码、群昵称颜色、历史发言、实名尾字、拍一拍、正在输入、会话时间样式等）：微光 `docs/ADAPTATION_8.0.81.md` 有逐项记录，可作后续 8.0.81 适配的资料；本报告不展开。

## 4. 主要证据索引

- 微光 `docs/PROJECT-CARDS.md:72`（T63 标签分组闪屏）、`:73-79`（T64-T69 聊天分组 bug）、`:79`（T73 RV 闪退）
- 微光 `app/src/main/java/com/weiguang/module/features/conversationtags/ConversationTagsFeature.kt:61,133,212-269,866-869`
- 微光 `app/src/main/java/com/weiguang/module/features/chatgroups/ChatGroupsFeature.kt:704-740`（返回键）、v115/v116 注释
- 微光 `docs/MODULE_MAP.md:95-96`（v115/v116 说明）
- Hchat `app/src/main/java/h/Hchat/hooks/items/conversationtabs/ConversationTabsRuntime.kt:264-270,514-530,579-614`
- Hchat `app/src/main/java/h/Hchat/hooks/items/conversationgroup/ConversationGroupHomeProjection.kt:434-461`
- Hchat `AGENTS.md:95`（离开未读 ItemAnimator 旧修）、`docs/KNOWN_ISSUES.md:10,51`

## 5. 局限

- 未在 Hchat 真机上启用「标签分组」复现闪屏（默认关闭，本轮只做对照）；微光修法的实机数字来自其注释/提交。
- 未重新验证微光的修复是否在 8.0.81 全场景有效（只读它们的文档与提交）。


## 6. 实施记录（2026-12-16，vc2240）

- 按 §1.4 在 `ConversationTabsRuntime.kt` 落地：`TAB_SWITCH_FOOTER_WINDOW_MS = 2200L`（覆盖 80ms + 350ms×5 refresh 重试链）；`select()` 设 `tabSwitchFooterUntil`；`refreshHostAdapters()` 在 `refreshFromAdapter(adapter)` 后调用 `precheckEmptyFooterAfterTabSwitch(list)`；`scheduleRefresh` 每次 `refresh.run()` 后 `main.post { precheckEmptyFooterAfterTabSwitchForHosts() }`；ListView → `h()`，ConversationRecyclerView → `o1()`，`runCatching` + 日志 fail-safe。
- 8.0.81（3240）真机日志：RV 宿主 `预调 checkEmptyFooter ... ConversationRecyclerView method=o1` 每次切标签 7 次（refreshFromAdapter 1 + 重试 6），`refreshers=1 owners=1`，过滤生效（全部→未读 20+ 项变 3 项）；ListView 宿主 `method=h` 同样 7 次。
- A/B 录屏（旧包 vc2239 vs 新包 vc2240）逐帧对比：两边都只有「高亮变→列表替换」的 1-2 帧过渡，未录到「最近」页/空白闪帧（修复前也未复现）；视觉验证为阴性、无回归。
- **附带发现（另一个 8.0.81 适配缺口）**：ListView 宿主下 Hchat 标签查询投影 `refreshers=0`、`适配器刷新 ... owners=0`，切标签只变高亮列表不变；RV 宿主正常（`refreshers=1 owners=1`）。不在本次闪屏修复范围。
