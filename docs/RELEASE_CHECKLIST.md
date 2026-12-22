# 正式版发布检查清单

适用于 `.github/workflows/android-single.yml`（维护者使用）。原则：**未经维护者明确同意，不得打 tag、发布正式版或上传正式 APK**。当前 fork 使用日期版本；首次版本为 `261223001` / `versionCode=100`。

## 0. 前置条件

- [ ] 若本次改过 `.github/workflows/*.yml`：做一次工作流语法自检
  - YAML 可解析：`python -c "import yaml; yaml.safe_load(open('.github/workflows/android-single.yml', encoding='utf-8'))"`
  - 所有 `run:` 脚本通过 `bash -n`（例如用 Git Bash 提取后逐个检查）；
  - 注意：语法校验不等于实际标签、签名或 Release 验证。

- [ ] 目标 commit 已在 `feat/libxposed-102` 上，工作区干净（`git status --short` 为空）；
- [ ] 本地静态门禁通过：`node scripts/verify_all.cjs --static`；
- [ ] 发布门禁通过：`node scripts/check_release_workflow.cjs`；
- [ ] 单元测试通过（用户明确要求构建时）：`node scripts/verify_all.cjs --gradle`；
- [ ] 若本次改动了微信 Hook：已在目标微信 8.0.80（3220）真机验证核心路径，未验证项写入 `docs/KNOWN_ISSUES.md`；
- [ ] 已提交的默认版本名是 `YYMMDDNNN`，其中 `NNN` 为 `001`–`999`；首版必须为 `261223001`；
- [ ] 已提交的默认 `versionCode` 为有效正整数，首版为 `100`，以后每个新版本严格递增；同一提交重建不另编号；
- [ ] 标签名就是发布版本：标签必须是 `vYYMMDDNNN`，并与该提交 `app/build.gradle.kts` 的默认 `versionName` 一致；
- [ ] 面向用户的提交标题已用 `[功能]` / `[修复]` / `[优化]` / `[体验]` 开头（Release notes 只展示这些；技术提交不展示）；
- [ ] 更新日志（Release notes）只写功能层面：面向用户描述修复/新增，不写类名、方法名、门禁、重构、日志等技术细节。

## 0.5 签名与构建权限

- [ ] 当前 fork 继续使用已核验的本地签名；不要提交 keystore、私钥或密码，也不要把上游签名描述当成当前 fork 证书；
- [ ] 云端同签名构建只有在维护者明确配置以下**全部** Actions Secrets 后才允许：
  - `HCAT_KEYSTORE_BASE64`
  - `HCAT_STORE_PASSWORD`
  - `HCAT_KEY_ALIAS`
  - `HCAT_KEY_PASSWORD`
- [ ] 普通 push/PR 只运行无密钥静态门禁，不运行 Gradle、签名或 APK 上传；
- [ ] `workflow_dispatch` 的 APK 构建保持 R8 与资源压缩，仅在四项签名 Secrets 全部存在时执行；缺少任一项时工作流必须明确 warning 并跳过签名/构建/发布，不生成替代证书，也不能把跳过说成成功；
- [ ] 首个日期标签若没有云端 Secrets，可使用已核验的本地签名 R8 APK 按单独授权流程上传首个 Release；这不等同于云端构建成功，且不应为上传而提交私钥。

## 1. 预览更新内容（可选但推荐）

```sh
node scripts/preview_release_notes.cjs v261223001
```

只列出提交标题以 `[功能]/[修复]/[优化]/[体验]` 开头的提交；没有匹配时会显示“稳定性与体验改进”。确认内容面向用户后，再打 tag。

## 2. 打 tag（唯一发布入口）

首个版本：

```sh
git tag v261223001
git push origin v261223001
```

后续日期版本使用同样的 `vYYMMDDNNN` 格式，例如 `v261224001`：

```sh
git tag vYYMMDDNNN
git push origin vYYMMDDNNN
```

- 不要新建 `release/*` 分支；
- tag 必须指向已验证的 commit，且默认 `versionName` 必须与 tag 去掉 `v` 后完全一致；
- `versionCode` 必须来自该提交的默认值并大于所有历史日期标签的 Code；不能用 `1000+GITHUB_RUN_NUMBER` 或其它运行号自动计算；
- 同一提交重建不另编号；tag 已存在或同名 Release 已存在时先确认是否重复发布；
- `workflow_dispatch` 只用于重试已有日期标签，不自动递增或创建新版本；
- `android-single.yml` 会在签名 Secrets 齐全时构建 R8/资源压缩 APK 并创建同名 GitHub Release。

## 3. 观察 CI

- [ ] Actions 中静态门禁成功；
- [ ] 若缺少签名 Secrets：确认日志出现 warning，签名、R8、发布 job 被跳过，且没有替代证书或伪成功产物；
- [ ] 若签名 Secrets 齐全：确认 `android-single` 的 R8/资源压缩构建成功，artifact 名为 `Hchat-alt-entry-release-signed.apk`，并创建同名 Release；
- [ ] 首个 Release 使用本地 APK 单独上传时，记录上传方式、APK SHA256 和来源；不要把它描述为云端构建产物；
- [ ] 确认 APK 的 versionName/versionCode 与本次日期标签和提交默认值一致；
- [ ] 确认签名指纹与当前 fork 已核验的本地签名一致；不要以原仓库签名作为验收条件。

## 4. 交付前自检

- [ ] 从 Release 下载 `Hchat-alt-entry-release-signed.apk` 到测试机安装（当前初始 Code 100 低于旧本地试制包时，安装降级、卸载或清除数据须另获用户确认）；
- [ ] 打开微信 → 设置 → 关于，版本号显示正确；
- [ ] 抽查本次改动对应的功能路径；
- [ ] 检查模块日志无崩溃/关键失败；
- [ ] 需要回滚时：先确认影响，再删除 GitHub Release 与远端 tag（`git push origin :refs/tags/vYYMMDDNNN`），修复后递增 versionCode/版本名重新发布。

## 5. 发布后

- [ ] 更新 `docs/KNOWN_ISSUES.md` 中本次修复项状态；
- [ ] 确认 GitHub Release 与标签已创建且资产包含 `Hchat-alt-entry-release-signed.apk`（客户端更新检查读取当前 fork 的日期版本）；
- [ ] 记录本次发布 commit、tag、versionCode、APK SHA256 及 CI run id（如有）到维护记录；本地上传没有 CI run 时明确写“本地产物”。

## 常见问题

| 现象 | 处理 |
| --- | --- |
| tag 推上去 CI 没触发 | 检查 tag 是否严格匹配 `vYYMMDDNNN`，以及 `on.push.tags` 是否被改坏（`node scripts/check_release_workflow.cjs`） |
| workflow_dispatch 无法准备发布 | ref 必须选择已有的 `vYYMMDDNNN` 日期标签；它不会自动创建或递增版本 |
| 缺少签名 Secrets | 静态门禁仍应执行；工作流明确 warning 并跳过签名/R8/Release，不生成替代证书。首个版本可按授权流程单独上传已核验的本地签名 APK |
| versionName/versionCode 不一致 | 在同一提交更新 `app/build.gradle.kts` 默认值，使 versionName 等于 tag 去掉 `v`，versionCode 严格大于历史日期标签后再打 tag |
| 同名 Release 已存在 | 工作流会报错退出；确认是否重复发布，必要时删除旧 Release/tag 后重新准备新日期版本 |
| 正式包安装提示降级 | 当前新 fork 初始 Code=100，旧本地试制包可能更高；先备份配置，卸载/清除数据或降级安装另获用户确认 |
