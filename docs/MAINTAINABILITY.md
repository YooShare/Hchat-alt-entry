### 默认值例外（用户指定，2026-12）

“所有设置默认关闭”的约定保留，但以下三项按用户要求默认开启：

- 聊天分组 → **预览最新一条消息**（新建分组默认开启；已有分组保留用户原值，可在分组页 ⋯ 菜单开启）
- Hchat 设置主页 → **悬浮底栏**、**液态玻璃**（仅影响设置应用自身的底部导航栏，默认开启）
- 注意：微信首页的「自定义底栏 → 悬浮底栏/液态玻璃」仍默认关闭，不在本次例外内

## 可维护性验收状态（2026-12）

目标口径：**只按"可维护、好排查"评判**，代码行数不再是门禁或拆分依据。

| 项目 | 状态 |
|---|---|
| 规模门禁 | 已删除（只保留计数输出，不做限制） |
| 按行数做的破坏性拆分 | 已合并：CustomNotificationSupport / MessageForwardSupport / VoiceForwardSupport / ScriptPluginAgentWorkspaceSupport / LinkParseGallerySupport / HchatExtraHookSupport / ScriptPluginProtobufSupport 等 |
| DexKit 直调 | 门禁守死，当前 0（locators 之外不允许） |
| 源码切片测试 | 5 → 3（发文本定位、语音兼容迁移为 Gradle 单测） |
| 新增 Gradle 单测 | 反撤回键、消息屏蔽规则/配置、自动转发配置、点歌匹配、音频错误码、PCM 截取、分组父级规划、分组列表查找、分组行菜单、关键词替换、发文本定位等 |
| 功能生命周期 | 后台异步 Hook 必须自检功能开关；进入场景时清理视图标记；Hook 归属表见 FEATURE_FRAMEWORK |
| 日志与诊断 | 防撤回/朋友圈防撤回/消息自动转发/自动收款/点歌等关键路径日志；崩溃捕获测试版默认开启 + 崩溃记录单独导出；日志关键字见 DEBUGGING |
| 文档 | MODULE_MAP 自动生成并在 CI 校验；DEBUGGING 含四步排查法、故障路径、案例库；SMOKE_TEST 覆盖主要功能 |
| CI | 普通 push/PR：门禁 + 模块索引 + 文档/日期发布检查；R8 签名构建仅在明确触发且有签名配置时运行 |


### 本地优先工作流

默认只在本地修改并本地提交：未经用户授权不 push、不触发打包或发布。开发分支的普通 push/PR 自动执行静态门禁；R8 打包和日期标签发布另外显式触发。每约 20 轮可批量检查并请求推送，不能由轮次替代用户的发布授权。

## 当前统计与上游整体验收参考

一键命令：`node scripts/verify_all.cjs`；只跑不编译的静态门禁用 `--static`（13 项），加 `--gradle` 连 Gradle 单测。当前 Gradle 测试文件 99 个（94 kt + 5 java）、`@Test` 509 个；清单由 `docs/TEST_INVENTORY.md` 自动生成（`node scripts/gen_test_inventory.cjs`）。下方只更新当前结构统计，历史运行日志、版本记录仍是上游参考，不代表本 fork 的真机或全量测试结论。

```
node scripts/check_architecture.cjs
  源码文件: 943，总行数: 277446（仅统计，不作门禁）
  DexKit 直调: 0
  UI 入口反向依赖: 2，版本硬编码脚本: 11，源码切片测试: 3
  功能注册: 103，可解析 featureId: 102，未继承 BaseFeature: 2
  架构门禁通过

node scripts/gen_module_map.cjs --check
  模块索引已是最新: docs/MODULE_MAP.md

node scripts/check_doc_logs.cjs
  文档日志关键字检查通过（63 行）

node scripts/check_doc_links.cjs
  文档相对链接检查通过（28 个文件）

node scripts/check_release_workflow.cjs
  正式版工作流检查通过（标签触发、无 release/* 分支）

node scripts/check_help_texts.cjs
  帮助/反馈文案检查通过（与调试页入口一致）

node scripts/check_feature_registration.cjs
  功能注册检查通过（97 个 *Feature 类均已注册）

node scripts/check_settings_entry.cjs
  设置入口检查通过（94 个 SettingsProvider 均已分组）

node scripts/check_scripts_documented.cjs
  脚本清单检查通过（44 个文件均已记录）

node scripts/gen_test_inventory.cjs --check
  测试清单已是最新: docs/TEST_INVENTORY.md（99 文件 / 503 用例）

node scripts/check_maintainability_baseline.cjs
  可维护性基线数字一致（源码 915 文件 / 功能 98 / 测试 99 文件 / 503 用例）

node scripts/audit_dead_code.cjs
  共 0 个疑似未使用的 private 声明

gradle :app:testDebugUnitTest
  BUILD SUCCESSFUL

node scripts/run_conversation_group_parent_runtime_tests.cjs
  ConversationGroupParentRuntime: 92 assertions passed

node scripts/run_conversation_tabs_lifecycle_tests.cjs
  Conversation tabs lifecycle: 23 scenarios, 156 checks, 0 failures

node scripts/run_sns_video_locator_runtime_tests.cjs
  exit=0（全部 PASS）

node scripts/verify_all.cjs
  全部回归通过（16 项）
```

第 100 轮批量点（距上次约 20 轮）：本地 `:app:testDebugUnitTest` **BUILD SUCCESSFUL**（94 个测试文件 / 479 用例），随后推送 `5af117e`（共 21 个本地提交），CI `安卓测试构建（无 R8）` **success**，run `47261373602`（test.286）。第 112 轮补做本地编译验证：`:app:compileDebugKotlin` BUILD SUCCESSFUL（含 renderNotice 重构、isModuleUpdateIgnored、时间测试等本地改动）；下一次批量点约第 120 轮，届时跑完整单测再推送。

另有 bugfix 单独推送：`c5c140e`（进退群提示改为单条系统消息，时间行交给微信原生渲染），CI test.287 success（run `47262325429`），测试包已交付待用户设备验证。

残留风险（明确记录，不隐藏）：3 个切片脚本仍依赖源码切片（会话分组父级运行时、会话标签生命周期、SNS 视频定位），迁移前置条件见上表；聊天分组页为自绘浮层（原生分组页受"非好友页"已知问题限制）。

### 门禁脚本清单

| 脚本 | 拦截的问题 |
| --- | --- |
| `check_architecture.cjs` | DexKit 直调越界、UI 反向依赖、切片脚本增加、功能未继承 `BaseFeature` |
| `gen_module_map.cjs --check` | 模块地图过期（新增/删除源码目录后忘记更新） |
| `check_doc_logs.cjs` | DEBUGGING 中列出的功能级日志关键字在源码里不存在；§4 章节编号不连续 |
| `check_doc_links.cjs` | README/AGENTS/docs 的相对 Markdown 链接指向不存在的文件；文档引用的 `scripts/*` 脚本必须存在 |
| `check_release_workflow.cjs` | 正式版工作流退回分支触发、标签版本不再直出、更新内容过滤失效、README/AGENTS 发布说明缺失、发布检查清单缺失/未被引用 |
| `check_help_texts.cjs` | 使用/反馈说明引用了调试页不存在的按钮，或首次帮助不再只弹一次 |
| `check_feature_registration.cjs` | `*Feature` 类未注册/重复注册/注册了不存在的类 |
| `check_settings_entry.cjs` | SettingsProvider 未出现在设置分组或隐藏列表里 |
| `check_scripts_documented.cjs` | `scripts/` 下有脚本未在 `docs/SCRIPTS.md` 登记用途 |
| `gen_test_inventory.cjs --check` | `docs/TEST_INVENTORY.md` 过期，或测试文件包名与目录不一致 |
| `check_maintainability_baseline.cjs` | MAINTAINABILITY 里手写的源码文件数/功能数/测试数/脚本清单数过期 |
| `gen_log_tags.cjs --check` | `docs/LOG_TAGS.md` 与源码里的 `[Hchat:*]` TAG 不一致；已注册 Feature 的 ID 未收录 |
| `audit_dead_code.cjs` | 新增未使用的 private 声明（仅提示，人工确认后清理） |

一键执行：`node scripts/verify_all.cjs`（16 项，加 `--gradle` 连 Gradle 单测）；`--static` 只跑不编译的静态门禁（13 项）。

# Hchat 可维护性契约

本文管"怎么改不腐烂"；功能怎么写见 [FEATURE_FRAMEWORK.md](FEATURE_FRAMEWORK.md)，单个坑的历史见 [TECH_RETROSPECTIVE.md](TECH_RETROSPECTIVE.md)。

所有规则都可以用一条命令检查：

```sh
node scripts/check_architecture.cjs
```

CI（`.github/workflows/android-test.yml`）在 push 本分支和 PR 时只做无签名静态门禁；R8 APK 仅限手动触发且签名配置齐全时构建。单元测试本地按需执行：`./gradlew :app:testDebugUnitTest`。日期标签发布使用 `android-single.yml`，不覆盖提交中的日期版本名和 versionCode。

## 一、分层与依赖方向

| 层 | 职责 | 允许依赖 | 禁止 |
| --- | --- | --- | --- |
| `hooks/core/**` | 生命周期、Hook 注册、FeatureContext | dexkit、utils、event、ui 接口 | 具体功能业务 |
| `hooks/items/<feature>/**` | 功能行为与设置 Provider | hooks/core、hooks/api、dexkit、utils、`ui.FeatureSettingsProvider` | `ui.miuix.MiuixSettingsPage`、`ui.SettingsUI`、`*MiuixPages` |
| `hooks/api/**` | 跨功能复用的微信 API | dexkit、utils | 单个功能的私有逻辑 |
| `dexkit/**` | 混淆名定位与缓存；域级定位器放 `dexkit/locators/<域>Locators.kt` | utils | 任何业务/UI 依赖 |
| `ui/**` | 设置页与共享 UI | hooks/items、hooks/api | 不直接调 DexKit |

反向依赖（UI 入口被 hook 调用）会让设置页从"可替换的表现层"变成"流程的一部分"，所以列为硬规则。

## 批量推送流程（每约 20 轮）

平时本地提交，累计约 20 轮后集中推送一次（用户约定）。批量点按以下步骤执行：

1. `git status --short` 必须干净；`git log --oneline origin/feat/libxposed-102..HEAD` 复查本批提交；
2. `node scripts/verify_all.cjs --static`（11 项静态门禁）；
3. 本批若有 Kotlin/测试改动，在批量点运行 `node scripts/verify_all.cjs --gradle`（或 `:app:testDebugUnitTest`）：CI 默认只跑静态门禁，构建与测试必须另行验证；
4. 推送开发分支（网络受限时用 `git -c http.curloptResolve=github.com:443:<ip> push`），不推 tag、不发正式版；
5. 确认 CI 静态门禁通过，记录 run id；若签名 job 因没有配置 Secrets 而跳过，必须如实标注，不能当作 R8 构建通过；
6. 远端分支与本地一致后继续本地开发。

## 正式版发布记录

- **v6.7.0**（2026-12-04）：commit `715504a`，versionCode 1032，Release APK SHA256 `06FBD171C2BBB598149B5B06EC98C40A132C7388F9927BCE2CFA0186DB7EA68D`，签名 `CN=lucky-cry, O=Hchat, C=CN`；
- 发布流程已统一为「一个发布 = 一个版本 = 一个标签」：标签名即版本，CI 不再自增；同名 Release 已存在会失败；
- 更新内容只保留提交标题以 `[功能]/[修复]/[优化]/[体验]` 开头的提交；技术提交不进入 Release notes；
- 曾误产生 `v6.6.9` 重复标签，已删除，只保留 `v6.7.0`。
- 6.7.0 功能已由用户真机验证通过（2026-12-04）；6.6.8 日志分析中的问题按用户要求暂时忽略、不修复。
- **v6.7.8**（2026-12-07）：commit `8ff22fe`，tag `v6.7.8`，versionCode 1040，CI run `47846536388` success，Release APK 6,355,124 字节，SHA256 `E91D04CA4F7F8A72B58686032D9393048D1FFD6B760FBAD59677BFB735FA0B20`；包含长按菜单布局、点击时间查看消息详情、工具栏返回修复、日志保留 2 天。
- **v6.7.9**（2026-12-08）：commit `a3a3a3f`，tag `v6.7.9`，versionCode 1041，CI run `48087662807` success（8m12s），Release APK 6,366,664 字节，SHA256 `F6CE4E9E7FDE57A084FECE15051028A85008B6DE37AB36AD09DD16D71B3E2B36`；包含多选撤回修复、视频转发兜底、菜单丢撤回修复、DexKit Tinker 兼容、邀请人/历史记录修复、新好友自动备注、步数自动上传重试；群聊归拢返回两次仍未修复（见 KNOWN_ISSUES）。
- **v6.7.10**（2026-12-19）：commit `e30b25c`，tag `v6.7.10`，versionCode 1042，CI run `50472462476` success（workflow_dispatch，ref v6.7.10），Release APK 6,374,540 字节，SHA256 `4EEAF2635817E50C6B1E889F5ACBA35D76399F8E364A7872F0970D5AC0C49860`；包含 8.0.81 适配（Tinker 热补丁 DexKit、防撤回、自动抢红包、会话优先级、僵尸粉、首页文字颜色、标签分组闪屏）、公众号标签聚合、聊天分组开关确认提示。发布时 GitHub 已自动禁用该 fork 的 Actions（tag push 未触发）；在 Actions 页面 re-enable 后以 workflow_dispatch --ref v6.7.10 触发成功。
- **v6.7.11**（2026-12-20）：commit `53a782d`，tag `v6.7.11`，versionCode 1043，CI run `50579379581` success（tag push 自动触发，7m51s），Release APK 6,378,416 字节，SHA256 `8170E27E7A552A9559BEDE7AE5CE7F32CEA84E3A561C3DC3B42EAD0A96712EC1`，签名 `CN=lucky-cry, O=Hchat, C=CN`；包含 8.0.81 适配修复（自动勾选原图新 picker、指定骰子猜拳 l8、链接解析视频发送 c5.qk、修改步数直调 sport.model.d）、视频转语音卡死修复（loading 关闭后等一帧再 showContacts）、缓存过期后第一次视频转语音弹窗提速（延迟 150ms 才显示 loading，load 快时直接 showContacts）；tag push 自动触发成功，无未触发问题。

## 二、生命周期契约

功能生命周期已经统一在骨架里，不再新建并行接口：

| 组件 | 位置 | 职责 |
| --- | --- | --- |
| `Feature` | `hooks/core/Feature.kt` | `onInit` / `install` / `isEnabled` / `onConfigChanged` / `onDestroy` |
| `BaseFeature` | `hooks/core/BaseFeature.kt` | 统一回收事件订阅、被跟踪订阅、设置 Provider，并把销毁异常收敛成日志 |
| `FeatureManager` | `hooks/core/FeatureManager.kt` | 先全部 `onInit`，再按开关 `install`；销毁时 `unhookAll` 后逆序 `onDestroy` |
| `FeatureRegistry` | `hooks/core/FeatureRegistry.kt` | 唯一注册入口，当前 96 个功能 |

现状：96 个注册功能中 94 个继承 `BaseFeature`，例外只有 `SettingsFeature`（直接实现 `Feature`）和 `WechatApiFeature`（Java），已在门禁白名单里。

硬约定：

1. 新功能必须继承 `BaseFeature`；直接实现 `Feature` 需要登记白名单并说明理由。
2. Hook 安装写在 `onFeatureInstall`，不要在 `onFeatureInit` 里挂钩子；`onFeatureInit` 只做设置 Provider 注册等无副作用准备。
3. 订阅一律走 `subscribe(...)` 或 `trackSubscription(...)`，由基类统一释放；不要自己 `new` 线程/定时器却不留取消路径。
4. 功能自己的全局可变状态（缓存、代次、锁）只能由该功能持有；跨线程写入必须加锁并在锁内复核代次，参见 4.2。
5. 安装失败只记录日志、不抛出：单个功能不能拖垮整条安装链；需要"装不上就降级"的功能自己返回可判定状态。

门禁会检查：注册类是否存在、是否继承 `BaseFeature`、`featureId` 是否重复（当前 93 个可解析 ID，无重复）。

## 三、硬规则

**硬规则（违反会失败）**

1. **DexKit 定位收敛**：`dexKitBridge().findMethod(...)` 只允许出现在定位器文件——`dexkit/**`（含 `dexkit/locators/**`）、`hooks/api/**/*Locator(s).kt`、`hooks/items/**/*Locator(s).kt`。功能包内的 `Feature/Runtime/投影` 代码一处都不允许；当前基线为 0，新增一处即失败。
2. **hooks 不依赖 UI 入口**：`hooks/items/**` 不得 import `MiuixSettingsPage` / `SettingsUI` / `*MiuixPages`。当前基线 2 处。
3. **测试脚本不硬编码工具链版本**：`scripts/*.cjs` 必须走 `scripts/lib/kotlin_test_env.cjs`，从 `build.gradle.kts` 读取 Kotlin 版本。当前基线 12 个脚本待迁移。

**没有行数要求**

文件行数**不在门禁里，也不作为拆分依据**。拆分只按职责边界；判断标准是"改一个行为只改一处、出问题能顺着日志找到入口"，不是"每个文件小于 N 行"。
需要合并时也照样合并：把只为减少行数而被搬到顶层的私有状态/常量/辅助函数收回原类，恢复封装。见第四节重构手册与 [DEBUGGING.md](DEBUGGING.md)。

### 设置默认值

- **所有功能与子设置的初始状态都是关闭**：新增设置默认值必须是 `false`；读取 `KEY_*` 布尔配置时默认传 `false`；配置模型/规则列表里新增条目的默认 `enabled` 也为 `false`。
- 功能入口（`Feature.isEnabled`）只负责安装门控；具体行为由各自设置开关决定，开关默认关闭时功能表现为"装了但不生效"。
- 审计口径：只统计用户可见开关的默认值（`DEFAULT_*` 常量、`getBoolean/optBoolean` 的默认参数、配置模型字段）；`loading` 等 UI 瞬时状态、工具调用的参数默认值不算设置。
- **日志开关统一走 `HLog`**：设置页 → "日志与异常" → "输出模块调试日志"。测试版（版本号含 `test` / debug 构建）默认开启，正式版默认关闭；关闭时 `HLog.log` 直接返回，不写缓冲、不写文件、不输出到 LSPosed 日志。新增日志一律用 `HLog.e("$TAG ...")`，不要自行 `Log.d` / `println`。

### 测试策略

- **新测试放 `app/src/test`**：JUnit 4 + Robolectric，本地用 `./gradlew :app:testDebugUnitTest` 跑（CI 不再默认执行）；纯逻辑（Policy/Gate/Matcher/Parser）优先抽成可测函数再写单测。
- **源码切片测试只减不增**：`scripts/run_*.cjs` 里"读取 `app/src/main/java` 源码再编译断言"的脚本属历史遗留（当前 3 个，记录在 `architecture-baseline.json` 的 `slicingScripts`；SNS 视频参数兼容已迁到 `app/src/test` 的 `SnsVideoRequestArgumentsTest`，对应切片脚本已删除），新增会被门禁拒绝；改动相关逻辑时优先迁移到 Gradle 单测。已示范：① 把 `ConversationGroupDocumentBridge` 从 UI 对话框文件抽成独立生产类后，对应脚本改为编译真实文件（7 → 6）；② 把 `MessageBlockRules` 从 Feature 中抽成独立对象后，回归迁移为 Robolectric 单测 `MessageBlockRulesTest`，删除切片脚本与测试桩（6 → 5）。
- **设备行为**按 [SMOKE_TEST.md](SMOKE_TEST.md) 冒烟，不依赖切片脚本。

### 冒烟与验证

每次改 Hook/定位/设置页后按 [SMOKE_TEST.md](SMOKE_TEST.md) 做设备冒烟；核心是通用检查（安装日志、locate.miss）+ 7 个头部功能。

### Gradle 单测覆盖（近期新增）

- 标签过滤与 SQL 重写（`ConversationTabFilterTest`）、标签配置归一化；
- 转账消息解析（`TransferMessageParserTest`）、自动收款拒绝规则（`TransferRejectPolicyTest`）、红包解析（`RedPacketParserTest`）、红包过滤规则（`RedPacketFilterTest`）、红包规则匹配/随机延迟/静默时段（`RedPacketRuleConfigTest`）；
- 自动回复：规则匹配（`AutoReplyRuleMatcherTest`）、编解码（`AutoReplySettingsCodecTest`）、限流（`AutoReplyReplyLimiterTest`）；
- 会话分组：快照汇总（`ConversationGroupSnapshotSupportTest`）、首页可见性（`ConversationGroupHomeVisibilityTest`）、父级规划（`ConversationGroupParentPolicyTest`）、根分组时间排序（`ConversationGroupReorderSupportTest`）、行摘要 digest 回退/类型推断（`ConversationGroupRowPreviewTest`）；
- 朋友圈记录解析（`MomentsPostRecordTest`）、朋友圈过滤判定（`MomentsFilterRulesTest`）；
- 消息详情：系统消息过滤与绑定令牌（`MessageDetailsSupportTest`）、标签格式化/@列表/相对时间（`HchatExtraMessageLabelFormatterTest`）；朋友圈上传尾巴预设（`MomentsUploadTailPresetsTest`）；
- 关键词通知规则编解码（`KeywordNotificationSettingsCodecTest`）、会话优先级排序（`ConversationPriorityOrderTest`）、输入框提示模板（`InputHintSettingsTest`）、定时任务计划时间/归一化（`ScheduledTaskSettingsTest`）；
- 定位器：发文本（`SendTextLocatorSupportTest`）、SNS 视频唯一性（`SnsVideoLocatorSupportTest`）、SNS 参数兼容（`SnsVideoRequestArgumentsTest`）、语音校验器（`DexFinderPredicatesVoiceTest`）。

### 源码切片测试（当前 3 个，只减不增）

| 脚本 | 实际覆盖 | 迁到 Gradle 的前置条件 |
|---|---|---|
| run_conversation_group_parent_runtime_tests.cjs | 分组父级写入/恢复实现在 Android 桩下的行为 | 把父级写入抽成可注入存储的类（与 ParentPolicy 一样纯化） |
| run_conversation_tabs_lifecycle_tests.cjs | 标签栏生命周期/位置计算（桩 View） | 生命周期状态机与 View 布局解耦后可单测 |
| run_sns_video_locator_runtime_tests.cjs | DexFinder 视频号上传定位与缓存恢复 | 同上，先抽定位器纯逻辑 |

迁移顺序建议：从"行为已纯化"的模块开始删除脚本，其余保持现状、只在新增覆盖时优先写 Gradle 单测。

已迁移：发文本定位（`SendTextLocatorSupport` + `SendTextLocatorSupportTest`）覆盖了原脚本的构造器选择/缓存版本逻辑，脚本已删除；剩余的 resolveAll 调用顺序由代码评审保证。

### 拆分合并原则

不为行数拆分；只有"单一使用者、没有独立职责"的微型文件才内联回属主（例：`LinkParseGallerySupport` 已并入 `WorkLinkMatcher.isVerifiedGalleryPlatform`，对应单测同步改名）。`*SettingsProvider` 是框架约定（每功能一个设置入口），不属于行数拆分，保留独立文件。

审计候选：`*Support.kt` 中少于 80 行且仅被一个文件引用的，优先评估内联。

### 死代码审计

`node scripts/audit_dead_code.cjs`：启发式列出"同文件只出现一次的 private 声明"，只提示不自动修改；删除前确认没有被反射/序列化使用。当前审计结果为 0，新增死代码后会重新出现提示。

### 模块索引

新增/移动功能入口、SettingsProvider 或设置页时，运行 `node scripts/gen_module_map.cjs` 重新生成 [MODULE_MAP.md](MODULE_MAP.md) 并一起提交；CI 会用 `--check` 校验索引是否最新。索引是排查入口（见 [DEBUGGING.md](DEBUGGING.md)），不要手改。

### 基线制度

- 基线文件：`scripts/architecture-baseline.json`；硬规则的基线（DexKit/UI/版本/切片测试）只允许**下调**。
- 需要更新基线时，必须是独立提交，并在提交信息里写清楚"为什么增加/为什么降低"。
- 新增代码触发的失败不要靠改基线绕过；先改代码，改不动再讨论。

## 四、重构手册

### 4.1 先定边界，再动代码

拆分的目标是"职责变化时只改一个文件"，不是"每个文件都小于 500 行"。一个功能包拆到下列职责清楚即可停：

- **installer**：定位、Hook 安装、代次/锁；
- **state**：需要跨调用保持一致的状态（缓存、快照、失败历史）；
- **actions**：一次性的业务动作；
- **support**：纯函数与格式转换。

按行数拆只会得到更多互相引用的碎片；反过来说，**发现某次拆分只是为了压行数、反而破坏了封装（私有状态/常量被提到顶层、调用方要补 import），就直接合并回去**，不用顾虑文件变大。

已合并的例子：`CustomNotificationSupport`、`MessageForwardSupport/Types`、`VoiceForwardSupport`、`ScriptPluginAgentWorkspaceSupport` 均收回到原 `Runtime/Hooker/Tools` 类，恢复 `private` 可见性与对象内状态所有权。

### 4.2 状态外移必须保留并发语义

反例（阶段 0 实际发生）：把 `captureConversationStorage` 搬出 `ConversationGroupRuntime` 时，`synchronized(lifecycleLock)` 和"代次仍有效"的判断一起丢了，`destroy()` 与查询 Hook 并发时会把旧 storage 写回。

规则：

- 跨线程状态只能由**一个**所有者写；搬走方法时，把"判定 + 赋值"一起搬，或把锁一起传出去；
- 不允许把"读快照 → 调用方赋值"当作等价重构；
- 拆分后的方法如果拿不到锁，改造成"返回值 + 调用方在锁内提交"。

### 4.3 一次拆分一次验证

顺序固定：`node scripts/check_architecture.cjs` → 相关 `scripts/run_*.cjs` → 编译（CI 或本地）→ 设备冒烟 → 提交。

提交信息写"搬了什么 + 行为不变 + 怎么验证"，不要只写"重构"。

### 4.4 拆分提交粒度

- 一个提交只搬一个职责，删改控制在 100 行左右；
- 不为拆分新增抽象（接口/回调）除非确实消除重复；
- 被搬走的方法如果测试脚本按名字切片，必须同一提交里更新脚本。

## 五、验证链

| 环节 | 命令/入口 | 说明 |
| --- | --- | --- |
| 架构门禁 | `node scripts/check_architecture.cjs` | 秒级，提交前必跑 |
| 分组回归 | `node scripts/run_conversation_group_*.cjs` | 5 个脚本，覆盖父级归拢、投影、游标、文件选择 |
| 编译 | CI `android-test.yml` / 本地 `:app:compileDebugKotlin` | 本地需 JDK 21 与 `HCAT_*` 占位变量 |
| 真机冒烟 | 见 4.1 | 每次改 Hook 安装/生命周期必做 |

### 5.1 设备冒烟清单（分组相关）

1. 首页分组行显示、排序、展开/收起；
2. 点击分组进入原生分组页再返回，不出现"非好友"页；
3. 父子归拢：新建/移出分组后重启微信，parentRef 正确；
4. 删除分组后虚拟行与联系人/头像行被清理；
5. 分享面板"最近会话"不串组；
6. 关闭功能后恢复原生 parentRef，且虚拟行全部消失。

### 5.2 日志约定

- 统一前缀 `[Hchat:<模块>]`，事件名稳定、可 grep；
- 关键路径至少记录：入口、关键 ID/参数、分支、最终结果；
- 失败分支必须带异常与关键参数；正式版保留少量关键失败日志。

## 六、度量基线（只记录事实，不设行数目标）

| 指标 | 当前 | 目标 |
| --- | --- | --- |
| DexKit 直调点 | 0 在功能包 | 保持 0，新增只在定位器 |
| hooks→UI 入口依赖 | 2 | 0 |
| 硬编码 Kotlin 版本的测试脚本 | 12 | 0 |
| 源码切片式测试脚本 | 7 | 只减不增 |
| 功能注册 / 可解析 featureId | 94 / 93 | 保持无重复 |

> 基线以 `scripts/check_architecture.cjs` 的输出为准；上表只用于阶段汇报。
> 文件行数只统计不设限。第三方 vendored 代码（`app/src/main/java/bsh/**`，BeanShell）仍在统计外。

## 七、阶段路线

| 阶段 | 内容 | 完成标准 |
| --- | --- | --- |
| 0 止血 | 修行为偏差、修测试链、推 CI | 5 个分组回归全绿、CI 有结果、工作区干净 |
| 1 定契约 | 本文档、门禁脚本、生命周期审视 | 门禁可跑、基线入库 |
| 2 定位层收敛 | 90 处 findMethod 归并到 `dexkit/locators` 与 `*Locator.kt` | 功能包内 0（已达），新增直调即失败 |
| 3 按边界整理 | 只在职责真实分界处拆分；不按行数 | 无行数指标；合并回破坏封装的拆分 |
| 4 验证体系 | 源码切片测试改造、CI 常态化、冒烟清单 | 切片测试为 0，push 即绿 |

## 八、禁止事项

- 不允许为了过门禁而调高基线；
- 不允许把"编译没跑过"写成"已完成"；
- 不允许把未经真机验证的 Hook 安装顺序当成已验证；
- 不允许提交设备日志、APK、keystore、账号信息（见 `.gitignore`）。
