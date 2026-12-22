# Google Play 微信 8.0.80 / 3204 适配记录

本记录对应新 fork `YooShare/Hchat-alt-entry` 的 `feat/libxposed-102` 分支，直接基于 `lucky-cry/Hchat-alt-entry`，以及当前工作区提供的合并 APK：

```text
E:\deepseek\hchat\微信_8.0.80(3204)_apks.apk
```

## 目标确认

- package：`com.tencent.mm`
- versionName：`8.0.80`
- versionCode：`3204`
- ABI：`arm64-v8a`
- DEX：18 个，DEX 037
- 分支基线：`01c65716f99b7d16c7fd32e9140c54951d022d31`

逆向证据使用 DexSQL MCP 读取，未使用其他工作区源码、配置或签名。

## 已处理的渠道差异

### 表情收藏上限

Play 3204 使用 `Lts/a0;->a()I`，国内版适配中存在 `tr.a0` 路径。功能门槛现在同时接受 3204/3220，并按运行时类名校验 `tr.a0` / `ts.a0`；缓存 key 已升级，避免复用旧 descriptor。

### 旧版聊天输入框

Play 3204 的配置读取链为：

```text
wd2.e#c(jf5.e):int
```

国内 3220 的旧链仍保留为 `tc2.e#c(ee5.e):int`。两个版本都只对 `RepairerConfigInputBarVoiceInput` 返回旧版配置值。

### 会话列表 footer

Play 3204 的 `ConversationRecyclerView` 中 `m1()V` 才是 footer 重算入口，`o1()Z` 是状态查询；调用逻辑现在要求零参数、`void` 返回，避免误调用 `o1()Z`。横向比较到 8.0.81 时，若方法名变化则选择同样满足零参数、`void` 的候选。

### VFS 媒体回退

Play 3204 的文件工具为 `com.tencent.mm.vfs.z6`，已在图片、视频、语音、实况照片、朋友圈媒体和原图复制回退中优先使用；旧 `w6/p6` 仍保留为兼容候选。

### AddMsg 缓存判据

不再把渠道特有的 `com.tencent.mm.storage.x7` 当作成功判据，改为遍历处理器的可执行方法，并校验其消息参数的 `e/f/h|m/g|i` 字段形状（不能校验处理器本身）。保留 `x7` 作为经过参数验证的候选。Play 3204 的 `dkAddMsg` 主入口有效；使用工作区国内 3220 APK 横向复查也找到 `messenger.foundation.a2` 的 `dkAddMsg/processAddMsg` 锚点，不能沿用旧文档中“所有 8.0.80 已删除锚点”的结论。

### 订阅号广告

Play 3204 的 MagicBrush 通道使用 `yy.*`：广告服务 `yy.p0`、基类 `yy.w1`、事件出口 `yy.i1#I1`、实例 `yy.b0/yy.c2#U9`、任务 `yy.m0/yy.v1`、卡片列表 `ry.b#Ij(int)`；国内 3220 的 `wx.*` 路径仍保留。两套通道按类存在性选择，不对正常品牌服务做全局拦截。

## 构建结果

本地使用当前工作区内独立下载的 Android SDK/Gradle 缓存完成 R8 Release 构建：

- versionName：`261223001`（日期 + 当日序号，作为新 fork 的初始版本号）
- versionCode：`100`
- APK：`dist/Hchat-261223001-r8.apk`
- R8：已启用（`minifyRelease`）
- 资源压缩：已启用（`shrinkResources`）
- APK Signature Scheme v2：验证通过
- SHA-256：`806DB8AD2F562B961B488BDF348BA60D49E5CE3FD81F7454FEB46E33EFA134BE`
- 该包使用当前工作区新建的本地测试证书，**不是上游正式签名**，不能覆盖安装不同证书的正式包。

## 验证边界

- DexSQL、编译、R8、APK 签名和静态门禁已验证。
- 未在 Android 设备、LSPosed/libxposed 环境中安装运行，因此 Hook 命中、页面行为和广告实际过滤仍属于未验证项。
- 8.0.78/3180 与 8.0.81/3240 仅用于 DexSQL 横向比较，不宣称本次 Play 3204 包对这些版本已适配。
- 此版本构建仍使用本工作区测试密钥；原项目正式密钥未提供，不能把该 APK 标为原签名正式包。
