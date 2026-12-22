# 脚本目录说明（scripts/）

本文件是 `scripts/` 的清单与用途说明，由 `scripts/check_scripts_documented.cjs` 校验：**新增/删除脚本时必须同步更新本文件**，避免脚本无人知道用途。

约定：

- 新测试优先写 Gradle 单测（`app/src/test`）；
- 不新增“读生产源码切片再编译”的脚本；切片脚本只允许减少；
- 门禁脚本由 CI 和 `verify_all.cjs` 调用，修改时保持退出码语义（失败非 0）。

## 门禁与回归（CI / verify_all 使用）

| 脚本 | 用途 |
| --- | --- |
| `scripts/verify_all.cjs` | 一键回归；`--static` 只跑静态门禁，`--gradle` 连 Gradle 单测 |
| `scripts/check_architecture.cjs` | 架构门禁：DexKit 直调、UI 反向依赖、切片脚本数量、功能基类 |
| `scripts/gen_module_map.cjs` | 生成/校验模块地图（`--check`） |
| `scripts/check_doc_logs.cjs` | 校验 DEBUGGING 功能级日志关键字仍存在于源码，且 §4 章节编号从 4.1 连续 |
| `scripts/check_doc_links.cjs` | 校验 README/AGENTS/docs 里的相对 Markdown 链接与 `scripts/*` 引用都指向真实文件 |
| `scripts/check_release_workflow.cjs` | 校验日期标签与提交版本一致、versionCode 单调递增、R8/签名 job 与 push/PR 静态门禁隔离，以及功能层面发布说明；CI 版本准备复用此检查器 |
| `scripts/check_help_texts.cjs` | 校验使用说明/反馈入口、首次帮助弹窗与旧模块历史版本 UI 已移除 |
| `scripts/check_feature_registration.cjs` | 校验每个 `*Feature` 类都注册且无重复/悬空 |
| `scripts/check_settings_entry.cjs` | 校验每个 SettingsProvider 都有设置入口 |
| `scripts/check_scripts_documented.cjs` | 校验本文件覆盖 scripts/ 下全部文件（`scripts/*` 通配占位不算具体脚本） |
| `scripts/gen_test_inventory.cjs` | 生成/校验 `docs/TEST_INVENTORY.md`（测试文件与 @Test 统计，并校验测试文件包名与目录一致） |
| `scripts/check_maintainability_baseline.cjs` | 校验 `docs/MAINTAINABILITY.md` 的源码/功能/测试数字与当前状态一致 |
| `scripts/gen_log_tags.cjs` | 生成/校验 `docs/LOG_TAGS.md`（`[Hchat:*]` 字面量 + Feature `const val ID` 动态 TAG → 源码文件索引；并校验每个已注册 Feature 的 ID 已收录） |
| `scripts/audit_dead_code.cjs` | 提示未使用的 private 声明（人工确认后清理） |
| `scripts/architecture-baseline.json` | 上述门禁的基线数据（基线变更必须人工审查） |

## 切片测试（只允许减少；不新增）

这些脚本读取生产源码片段再编译，属于历史遗留，只由 `verify_all.cjs` 完整模式调用：

| 脚本 | 覆盖 |
| --- | --- |
| `scripts/run_conversation_group_parent_runtime_tests.cjs` | 会话分组父级持久化/应用链 |
| `scripts/run_conversation_tabs_lifecycle_tests.cjs` | 标签栏生命周期/挂载几何 |
| `scripts/run_sns_video_locator_runtime_tests.cjs` | SNS 视频定位与缓存 |

## 历史 pinned Kotlin 脚本（不再新增，逐步迁移到 Gradle）

以下为历史遗留的 JVM 手动测试脚本（其中硬编码 Kotlin 版本的会被 `check_architecture` 记入 `architecture-baseline.json` 的 `pinnedKotlin`，其余手动保留）。可手动运行，但不由 `verify_all` 调用；新回归请加到 `app/src/test`，不要再扩展这些脚本：

| 脚本 | 覆盖 |
| --- | --- |
| `scripts/run_conversation_group_file_tests.cjs` | 分组文件选择器 |
| `scripts/run_conversation_group_home_tests.cjs` | 分组首页投影 |
| `scripts/run_conversation_group_official_tests.cjs` | 官方会话游标合并 |
| `scripts/run_conversation_group_parent_tests.cjs` | 父级策略纯逻辑 |
| `scripts/run_conversation_tabs_tests.cjs` | 标签筛选 |
| `scripts/run_floating_icon_tests.cjs` | 悬浮图标异步加载 |
| `scripts/run_message_details_predraw_tests.cjs` | 消息详情预绘制队列 |
| `scripts/run_message_parser_tests.cjs` | 消息 AddMsg 解析 |
| `scripts/run_message_type_labels_tests.cjs` | 消息类型文案 |
| `scripts/run_redpacket_logging_tests.cjs` | 红包日志 |
| `scripts/run_redpacket_parser_tests.cjs` | 红包解析 |
| `scripts/run_redpacket_silent_tests.cjs` | 红包静默处理 |
| `scripts/run_script_agent_compaction_tests.cjs` | Agent 上下文压缩 |
| `scripts/run_script_agent_diagnostics_tests.cjs` | 插件诊断读取 |
| `scripts/run_script_agent_mcp_tests.cjs` | MCP 客户端 |
| `scripts/run_script_agent_reasoning_tests.cjs` | Agent 推理/设置 |
| `scripts/run_script_agent_skills_tests.cjs` | Skills 存储 |
| `scripts/run_script_agent_validation_tests.cjs` | Agent 校验器 |
| `scripts/run_script_lifecycle_tests.cjs` | 脚本生命周期 |

## 逆向辅助（手动执行）

| 脚本 | 用途 |
| --- | --- |
| `scripts/check_wechat_anchors.py` | 检查微信字符串锚点是否存在 |
| `scripts/dex_class_methods.py` | 按类导出方法/字段 |
| `scripts/dex_string_refs.py` | 查询字符串引用 |

## 构建/发布辅助（手动执行）

| 脚本 | 用途 |
| --- | --- |
| `scripts/build_crash_native.sh` | 构建崩溃捕获 native 库 |
| `scripts/build_dexkit_memory_aar.py` | 构建 DexKit 内存 AAR |
| `scripts/download_release_apk.sh` | 下载 Release APK 到 `dist/` |
| `scripts/preview_release_notes.cjs` | 预览下一次正式版的更新内容（只保留功能层面提交） |

## 变更规则

1. 新增门禁脚本：加入 `verify_all.cjs`（静态模式或完整模式）与 CI，并更新本文件与 `docs/MAINTAINABILITY.md`；
2. 新增切片脚本：不允许（门禁会失败）；请写 Gradle 单测；
3. 删除脚本：同步删除本文件条目、`architecture-baseline.json`/CI 引用，并跑 `node scripts/check_scripts_documented.cjs`。
