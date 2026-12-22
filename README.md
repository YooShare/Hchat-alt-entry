# Hchat alt-entry

Hchat 是面向已解锁 Android 设备、LSPosed 和微信的功能扩展模块。此仓库为 `YooShare/Hchat-alt-entry` 的新 fork 初始版本：模块版本 `261223001`（versionCode `100`），目标微信 Google Play 8.0.80（versionCode `3204`，arm64-v8a）；另保留国内版 8.0.80（3220）的适配路径。微信运行时行为仍需真机验证。

## 给新贡献者

不熟悉 Android、Hook 或 GitHub 也可以从这份教程开始：

**[AI Coding 完整教程：Termux + Codex + DexClub MCP + Hchat](docs/AI_CODING_TUTORIAL.md)**

贡献流程、PR 规范和安全要求已合并到 **[AI Coding 完整教程](docs/AI_CODING_TUTORIAL.md)**。

## 目录速览

```text
app/src/main/java/h/Hchat/
├── hooks/api/       可复用的微信 API
├── hooks/items/     各个独立功能
├── hooks/core/      功能注册、Hook 注册和调度
├── dexkit/          DexKit 定位与缓存
├── event/           模块内部事件
├── ui/              设置页面和 Miuix UI
└── utils/           反射、日志和通用工具

app/src/main/java/bsh/       BeanShell 脚本引擎
app/src/main/jniLibs/        ARM 32/64 位 native 库
app/libs/                    项目需要的本地 AAR
docs/                        功能、API、Agent 和开发文档
skills/                      Codex skill 源码
.github/workflows/           GitHub Actions 构建流程
server/plugin-market/        在线插件市场后端
```

## 快速开始

```sh
git clone --branch feat/libxposed-102 --single-branch \
  https://github.com/YooShare/Hchat-alt-entry.git
cd Hchat-alt-entry
git status --short --branch
```

开始改代码前先阅读：

1. `AGENTS.md`
2. `docs/AI_CODING_TUTORIAL.md`
3. `docs/FEATURE_FRAMEWORK.md`
4. `docs/DEBUGGING.md`（功能日志与排查路径）
5. `docs/MAINTAINABILITY.md`（可维护性契约、门禁与回归）
6. `docs/LOG_TAGS.md`（日志 TAG → 源码索引，按日志排查）
7. `docs/KNOWN_ISSUES.md`（当前未完成/待验证事项）
8. `docs/WECHAT_APIS.md` 或 `docs/SCRIPT_PLUGIN_API.md`
9. `docs/WECHAT_8080_PLAY3204_ADAPTATION.md`（Google Play 微信 8.0.80 / 3204 适配证据）

## 工作流约定（维护者）

- **本地优先**：默认只在本地修改并本地提交，不自动 push、不自动触发 GitHub Actions、不自动打包；需要推送/打包时由维护者明确发起。
- 推送前本地至少跑 `node scripts/verify_all.cjs`（16 项静态/切片检查），并按需跑 `node scripts/verify_all.cjs --gradle`；只想跑不编译的静态门禁时用 `node scripts/verify_all.cjs --static`。单项命令见 `docs/MAINTAINABILITY.md` 的门禁清单。
- 普通 push/PR 只自动执行不需要签名的静态门禁。手动 R8 构建和标签发布需要另行授权；未配置签名 Secrets 时明确提示并跳过签名构建，不能自动生成或更换密钥。
- 日期版本格式为 `YYMMDDNNN`（NNN=001…999），初始版 `261223001 / versionCode 100`；每次发布提交新的版本名并将 versionCode 递增，CI 不另算版本号。
- 正式版通过 **推送标签** 触发：在确认的提交上 `git tag v261223001 && git push origin v261223001`（通用格式 `vYYMMDDNNN`）；**标签名就是发布版本**，必须与该提交的默认版本一致。同名 Release 已存在会失败；更新内容只展示 `[功能]/[修复]/[优化]/[体验]` 开头的提交；不要为每次发布新建 `release/*` 分支。

## 构建

仓库当前使用 Gradle Wrapper 9.7.1、Android Gradle Plugin 9.4.1、Kotlin 2.4.20、Compose 1.12.0、JDK 21 编译源码；当前 `compileSdk` 和 `targetSdk` 是 37，`minSdk` 是 27。

正式版发布流程见 `docs/RELEASE_CHECKLIST.md`（日期标签触发、发布前后检查）。Release 开启 R8 和资源压缩。当前 fork 沿用本次本地生成的固定密钥，证书 SHA-256 为 `31c2b3464ae33cae4abcfe5d6c97cbc71328be56430200bb2ba2ba2b2d8fafd0`，不是上游正式证书；不得提交私钥。GitHub 构建只有配置同一密钥的 Secrets 后才能生成同签名 APK。

构建环境参考 [AI Coding 完整教程](docs/AI_CODING_TUTORIAL.md)；当前 fork 的签名与日期发布规范以发布检查清单为准。`versionCode 100` 低于先前本地试制包的 `1044`，Android 会将直接覆盖安装视为降级，请先备份配置，不要为安装盲目卸载。

## 脚本插件

脚本插件运行在微信的 `Hchat/脚本插件/` 目录中。完整公开接口见：

- `docs/SCRIPT_PLUGIN_API.md`
- `app/src/main/assets/script_plugin_agent_guide.md`

脚本插件默认不要自动启用；需要 Hook 微信混淆类时，必须先获得当前版本的逆向证据。

## 初始版本界面

模块内已移除使用说明/反馈入口、首次帮助弹窗和旧模块历史版本列表。首次使用协议、配置导入导出、调试日志以及插件市场自身的版本列表不受影响。更新检查只读取本 fork 自 `261223001` 起的日期版本，不导向上游旧 6.x 发布。

## 安全提醒

本项目会加载 Xposed Hook、脚本和部分 native 代码。只安装可信 APK、脚本和 `.so`；不要把微信聊天数据库、账号凭据、服务器密码、签名证书或 API key 发给 AI、贴到 Issue 或提交到 Git。
