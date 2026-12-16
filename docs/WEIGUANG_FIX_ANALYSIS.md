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


## 7. vc2246 闪屏录屏根因（ListView 重载 → 400ms 几何抑制挡住 topMargin 恢复）

> 第一阶段（vc2245/2246）：修掉 0.4s 的 topMargin 裁切。之后又发现每次切未读仍有 1 帧「最近」任务栏闪屏，完整根因与最终修复见 §9。

环境：8.0.81 3240 / RecyclerView 实验关（ConversationListView）/ 标签分组启用。

### 录屏证据（vc2245：有 reload、有旧 suppression）

- `tabswitch_lv_2245.mp4`：10s，30fps 抽 293 帧，序列 全部→未读→全部→未读（t≈1.93/4.13/6.2s）。
- 逐帧聚类（61x136 灰度、相邻帧 mean abs diff > 0.8）：
  - f58 起切未读；f60 正确未读（2 条：南京日报、京东白条）
  - **f61–f71（11 帧 ≈0.37s）列表被上移：南京日报只剩半条/消失，只剩京东白条**（f61 顶部裁切明显）
  - f72 恢复正确；第二次切未读 f189–f199 同样 11 帧残缺 → f200 恢复。
- 同期日志：`首页列表顺序: 364a58c89019@0/f0,d7274b80465f@0/f0`（2 条）连续不变 → 数据没变；`几何调整被抑制: current=0 desired=146` 在 13:37:13.27–13:37:13.60 反复出现，恰恰覆盖残缺窗口。

### 根因（代码级）

- `ConversationTabsRuntime.select()` 设 `suppressGeometryUntil = now + GEOMETRY_SUPPRESS_MS (400ms)`（来自 12-03 `62dbdec`「切换标签后 400ms 内抑制列表几何重排，避免首页下移回弹」）。
- 上一轮加的 ListView reload（event=5）之后，ListView 的 `topMargin` 被原生重置为 0（正确值 = 标签栏高度 146）。
- `updateGeometry()` 在 OnPreDrawListener 里：`desired(146) != current(0)`，但 `suppressGeometry` 为 true → 只打日志、不写 topMargin；400ms 后才写 146 恢复。
- 于是 0.4s 内列表内容整体上移 146px，被标签条盖住顶部：「南京日报」被裁/消失 → 视觉闪屏。不是数据/过滤问题（rows 日志始终 2 条）。

### 修复（vc2246）

- `select()` 先判断 `listViewHost = hasListViewHost()`：
  - ListView：`suppressGeometryUntil = 0L`（不设 400ms suppression），下一帧 preDraw 立即重套 topMargin=146。
  - RV：保持 400ms suppression 原行为。
- 录屏验证 vc2246（287 帧）：f59–60 仅 1 帧过渡；f61–85 未读正确；**没有 vc2245 的 11 帧残缺态**；第二次切未读 f188–195 为「高亮已变、列表还旧」8 帧（0.27s）→ f196 正确（无裁切）。
- 第二段录屏（309 帧）：全部→群聊→全部→私聊→全部，各段一直稳定到下次点击；群聊=陈(262@chatroom) 1 条、私聊正常。日志不再出现 `几何调整被抑制`（ListView）。
- 说明：上轮按微光 `dbfcc6b` 加的 2200ms 窗口 + h()/o1() 预调仍在（防 footer 高度跳帧）；本次观测到的闪屏根因是 400ms suppression 与 ListView reload 的冲突，不是 footer。

## 8. 未灰度 RecyclerView 的 ListView 宿主标签过滤（vc2244–2246）

- 旧现象：8.0.81 关实验 → ConversationListView；切标签只变高亮列表不变。日志 `首页投影刷新: refreshers=0`、`适配器刷新: adapter=android.widget.HeaderViewListAdapter updates=2 owners=0`，无 `首页列表顺序`。
- 根因：Hchat 现有「modern」page/visible 投影依赖刷新对象；ListView 启动路径没有捕获 refresher（RV 宿主正常）。另 Hchat 的 `ConversationGroupStorageLocator.captureByConstructor` 在 8.0.81 上把 `com.tencent.mm.storage.m4`（继承 hq.a）误当 ConversationStorage；正确是 `com.tencent.mm.storage.n4`（继承 el5.a1）。
- 试过并已移除：hook `ym5.d0/b0/md3.l` 的 `C/f` 改 SQL（微光路线）→ 会误伤 `SELECT rowid,* FROM rconversation WHERE username=?` 单会话查询，导致标题变「微信(135)」等；reload 之后 Hchat 原有 modern visible 投影本身即可过滤 → 不需要 SQL 改写。顺带修了 `ConversationTabFilter.query()` tail 截断 bug：无 ORDER/LIMIT 时 `top.lastOrNull().end` 落在顶层 AND，丢 parentRef 条件；改 `statementEnd(sql)`。
- 修复：ListView 宿主切标签时
  1. `ConversationGroupStorageLocator.resolve(ctx)` 得到 `com.tencent.mm.storage.n4`（日志`ListView 标签 storage 已定位`）；
  2. `reloadListViewConversationList()` 沿父类找 `(int, isInstance, void)` 方法 → `el5.a1.b`，`invoke(5, storage, "")`；
  3. 之后 modern page 投影 refreshers=1，`首页列表顺序` 按 filter visible 过滤。
- 验证（vc2244/2245 ListView）：全部→未读 2 条；未读→群聊（262@chatroom 1 条）；私聊 10 条；公众号 4 条（含 weixin/微信团队）；回全部恢复完整列表；未读下点开一条再返回保持筛选。

## 9. vc2253–vc2262：「最近」任务栏 1 帧闪屏 → 滚动锚点根因（最终修复）

vc2246 去掉 ListView 的 400ms 几何抑制后，0.4s 的裁切消失；但录屏逐帧发现每次切「未读」仍有 **1 帧「最近 / 搜索小程序」页**（vc2247/2253b/2254cold/2255 的最近模板 min-dist = 0.0/3.93/3.93/4.35；vc2245 为 13.99，无此帧）。

### 定位过程（关键证据）

- vc2257/2258 探针：hook AppBrandDesktopView / AppBrandDesktopContainerView 的构造器 + 全部方法 → 只在启动时构造，切换未读时无构造、无方法调用 → 不是它。
- 手动下拉复现同一页，dumpsys activity top 的 View Hierarchy（页面显示时）看到：ConversationListView 的 child[0] 是 com.tencent.mm.plugin.taskbar.ui.TaskBarContainer（0,0-1220,2517），页面就是 **TaskBar（任务栏）**；正常态它是 0,-2254-1220,263（几乎全在视口上方，被滚掉）。任务栏**不是 visibility 切换**（View.setVisibility 探针没有触发），是列表滚动露出来的。
- vc2260 在 preDraw 打「列表滚动 first/c0@top/scrollY」：16:24:10.773 切未读；.849 首页投影刷新；.881 未读 3 条；**.902 c0=TaskBarContainer@-2254 → @-830**（上移 1424px，露出任务栏）；**.938 回到 -2254**（约 36ms 后自己恢复）；.985 才套 margin。
- 正常态 dump：TaskBarContainer top=-2254、底部 263；后接 3 个未读会话行（263-923）和 fill footer 到 2569。数据从 26 条缩到 3 条时 ListView 的滚动 anchor 被临时校正到 -830（露出任务栏），随后恢复 → 中间这 1–2 帧就是闪屏。

### 根因

切标签 → modern 投影刷新把数据集从 26 条过滤到 3 条 → ListView 的滚动位置/锚点在这次缩短中临时被挪到 -830（任务栏露出）→ 约 36ms 后回到 -2254。不是数据错误，是滚动锚点的瞬态。

### 修复（vc2262）

- Host.scrollAnchorTop：稳定态（非切换窗口）记录 list.getChildAt(0).top（TaskBarContainer 时为 -2254）。
- 切换窗口（tabSwitchFooterUntil 2200ms）内，若 top > scrollAnchorTop（朝任务栏方向偏移）：
  1. list.setSelectionFromTop(0, scrollAnchorTop) 把锚点拉回；
  2. updateGeometry 直接 return false（OnPreDrawListener 取消这一帧的绘制），下一帧布局已恢复再画。
- 关键日志：几何: 滚动回锚 anchor=-2254 top=-830（每次切未读触发 1 次）。
- 注意：ListView 不设 400ms suppression（§7），RV 宿主保持原行为。

### 验证（vc2262 清理后 vc2263，15 秒冷启动 + 7 次快切）

- vc2260（修复前）：7 次切换中 4 次切未读出现 TaskBarContainer@-830 → 录屏有「最近」帧。
- vc2262：滚动回锚 4 次；录屏 355 帧，最近模板 **min-dist = 14.87**（无最近帧），只有 7 个大跳变（正常切换），状态段 = 全部/未读 交替 + 1–3 帧高亮过渡；无残缺/任务栏帧。
- 过滤仍正常（未读 3 条；切换后列表按标签刷新）。

### 补充（vc2264）：多标签快切暴露 anchor 死循环 → 容差 + anchor 跟随

- 用户手动快切（含 群聊/私聊/公众号）时日志出现 `滚动回锚 anchor=-2464 top=-2403` 158 次循环：数据变化后可达 max scroll 变了（-2464 已不可达，被 clamp 在 -2403），旧 anchor 永远满足 top > anchor → 每次 preDraw 都 setSelectionFromTop 却回不去。
- 修：加 `SCROLL_ANCHOR_TOLERANCE = 300`，且在非异常时 `host.scrollAnchorTop = top` 持续跟随（只把「朝任务栏露出方向偏移 >300」当异常才回锚）。
- 验证 vc2264：11 次多标签快切（未读↔群聊↔私聊↔全部），`滚动回锚` 仅 4 次（top -830/-830/-390/-830），无循环；录屏 439 帧 min-dist 13.44，无「最近」帧；过滤正常。

### RV 宿主同样适用（vc2265–2266）

- RV 层级同样有 TaskBarContainer 头（top=-2254）：vc2264 录屏在 RV 上也能看到最近帧（min-dist 3.81，index 132/218/305）。
- vc2265 先只加 RV 分支但 `scrollBy` 符号写反（top → 0，回锚 58 次循环）；vc2266 改 `scrollBy(0, top - anchor)` 后：RV 多标签快切 11 次 → `RV 滚动回锚` 9 次、min-dist 13.13 无最近帧；o1 预调 47 次保留；过滤正常。
- 最终：把 RV 开关关回并重启等 15 秒（C2）→ ListView 7 次切换（4 次回锚）min-dist 14.76，无闪；设备留在 ListView 宿主。
