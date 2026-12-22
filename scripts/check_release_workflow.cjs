// 检查新 fork 的日期版本发布契约：静态门禁与签名构建隔离，正式版只接受 vYYMMDDNNN。
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');

function read(relativePath) {
    return fs.readFileSync(path.join(root, relativePath), 'utf8').replaceAll('\r\n', '\n');
}

function activeLines(raw) {
    // 注释可以解释历史约定，但不能改变实际工作流契约。
    return raw.split('\n').filter((line) => !line.trim().startsWith('#')).join('\n');
}

const releaseRaw = read('.github/workflows/android-single.yml');
const release = activeLines(releaseRaw);
const testRaw = read('.github/workflows/android-test.yml');
const test = activeLines(testRaw);
const appGradle = read('app/build.gradle.kts');

const failures = [];
function requireContains(label, text, needle) {
    if (!text.includes(needle)) failures.push(label + '（缺少: ' + needle + '）');
}
function requireNotContains(label, text, needle) {
    if (text.includes(needle)) failures.push(label + '（不应出现: ' + needle + '）');
}
function requireRegex(label, text, pattern) {
    if (!pattern.test(text)) failures.push(label + '（正则未匹配: ' + pattern + '）');
}

const dateTagGlob = "'v[0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]'";

// 正式版工作流：标签只负责选择提交，版本名和 versionCode 必须来自该提交的默认值。
requireContains('保留 workflow_dispatch 手动触发', release, 'workflow_dispatch:');
requireContains('push 触发块', release, 'push:');
requireContains('日期标签触发', release, dateTagGlob);
requireContains('日期标签直接取 ref', release, 'version_name="${tag#v}"');
requireContains('日期标签格式校验', release, "grep -Eq '^v[0-9]{9}$'");
requireContains('日期有效性校验', release, 'date -u -d "$date_input"');
requireContains('提交默认版本名校验', release, 'autoVersionName');
requireContains('提交默认版本 Code 校验', release, 'autoVersionCode');
requireContains('日期版本 Code 单调校验', release, 'git show "${candidate}:app/build.gradle.kts"');
requireContains('初始日期版本契约', release, '261223001');
requireContains('初始 versionCode 契约', release, 'versionCode=100');
requireContains('版本 Code 输出', release, 'version_code=${default_code}');
requireContains('R8 正式构建', release, '构建当前频道 APK（R8）');
requireContains('R8 构建命令', release, ':app:assembleRelease');
requireContains('重复 Release 检查', release, 'gh release view "$tag"');
requireContains('更新内容只保留功能层面提交', release, '(功能|修复|优化|体验)');
requireContains('发布目标指向本次提交', release, '--target "${GITHUB_SHA}"');
requireContains('已有日期标签才可手动重试', release, 'workflow_dispatch 请把 ref 选择为已有日期标签');
requireContains('签名配置独立 job', release, '  signing-config:');
requireContains('签名配置布尔输出', release, 'configured: ${{ steps.check.outputs.configured }}');
requireContains('缺密钥明确警告', release, '::warning::未配置签名 Secrets');
requireContains('缺密钥跳过发布', release, '跳过签名、R8 构建和 Release 发布');
requireContains('正式构建受签名配置保护', release, "needs.signing-config.outputs.configured == 'true'");
requireNotContains('不要用 semver 标签触发', release, "v[0-9]+.[0-9]+.[0-9]+");
requireNotContains('不要用旧的 1000+run 序列', release, 'HCAT_SINGLE_VERSION_CODE_BASE');
requireNotContains('不要自动递增 semver', release, 'bump_version');
requireNotContains('正式工作流不得关闭 R8', release, 'isMinifyEnabled = false');
requireNotContains('不要用 release/* 分支触发', release, 'release/**');

// 普通 push/PR：只跑静态门禁；任何签名或 Gradle job 都必须是手动且有完整 Secrets。
requireContains('测试工作流保留 push', test, 'push:');
requireContains('测试工作流保留 pull_request', test, 'pull_request:');
requireContains('测试静态门禁 job', test, '  checks:');
requireContains('测试签名配置 job', test, '  signing-config:');
requireContains('测试缺密钥明确警告', test, '::warning::未配置签名 Secrets');
requireContains('测试手动构建条件', test, "github.event_name == 'workflow_dispatch'");
requireContains('测试构建受签名配置保护', test, "needs.signing-config.outputs.configured == 'true'");
requireContains('测试构建仍明确无 R8', test, 'isMinifyEnabled = false');
requireContains('测试构建仍关闭资源压缩', test, 'isShrinkResources = false');
requireNotContains('测试工作流不得推送 Release', test, 'gh release create');

const checksStart = test.indexOf('  checks:');
const signingStart = test.indexOf('  signing-config:');
if (checksStart < 0 || signingStart < 0 || signingStart <= checksStart) {
    failures.push('push/PR 静态门禁与签名 job 的顺序不可识别');
} else {
    const checksSection = test.slice(checksStart, signingStart);
    requireNotContains('push/PR 静态门禁不得配置 JDK', checksSection, 'setup-java');
    requireNotContains('push/PR 静态门禁不得配置 Gradle', checksSection, 'setup-gradle');
    requireNotContains('push/PR 静态门禁不得运行 assemble', checksSection, 'assembleRelease');
}

// 当前提交必须保留新 fork 的初始版本契约；未来递增版本仍须保持 YYMMDDNNN 与正整数 Code。
const nameMatch = appGradle.match(/autoVersionName[\s\S]*?\?:\s*"([^"]+)"/);
const codeMatch = appGradle.match(/autoVersionCode[\s\S]*?\?:\s*([0-9]+)/);
if (!nameMatch || !/^[0-9]{9}$/.test(nameMatch[1])) {
    failures.push('app/build.gradle.kts 默认 versionName 必须是 YYMMDDNNN');
}
if (!codeMatch || !/^[1-9][0-9]*$/.test(codeMatch[1]) || Number(codeMatch[1]) > 2147483647) {
    failures.push('app/build.gradle.kts 默认 versionCode 必须是有效正整数');
}
if (nameMatch && codeMatch && nameMatch[1] === '261223001' && codeMatch[1] !== '100') {
    failures.push('初始 versionName=261223001 必须对应 versionCode=100');
}

function readDoc(relativePath) {
    return read(relativePath);
}
const agents = readDoc('AGENTS.md');
const readme = readDoc('README.md');
const checklist = readDoc('docs/RELEASE_CHECKLIST.md');
if (!agents.includes('推送正式版标签')) failures.push('AGENTS.md 未说明推送正式版标签');
if (!agents.includes('不要为每次发布新建或推送 `release/*` 分支')) failures.push('AGENTS.md 未禁止 release/* 分支发布');
if (!readme.includes('git push origin vYYMMDDNNN') && !readme.includes('git push origin v261223001')) {
    failures.push('README.md 未说明日期标签发布命令');
}
if (!agents.includes('docs/RELEASE_CHECKLIST.md')) failures.push('AGENTS.md 未引用发布检查清单');
if (!checklist.includes('标签名就是发布版本')) failures.push('RELEASE_CHECKLIST.md 未说明标签名就是发布版本');
if (!checklist.includes('vYYMMDDNNN')) failures.push('RELEASE_CHECKLIST.md 未说明日期标签格式');
if (!checklist.includes('261223001') || !checklist.includes('versionCode=100')) {
    failures.push('RELEASE_CHECKLIST.md 未说明初始 261223001/100');
}
if (!checklist.includes('HCAT_STORE_PASSWORD') || !checklist.includes('HCAT_KEY_ALIAS') || !checklist.includes('HCAT_KEY_PASSWORD')) {
    failures.push('RELEASE_CHECKLIST.md 未列出签名 Secrets 名称');
}
if (!checklist.includes('静态门禁') || !checklist.includes('R8')) {
    failures.push('RELEASE_CHECKLIST.md 未说明静态门禁与 R8 构建');
}

if (failures.length > 0) {
    console.error('正式版工作流检查失败：');
    for (const failure of failures) console.error('  - ' + failure);
    process.exit(1);
}
console.log('正式版工作流检查通过（日期标签、提交版本 Code 单调、静态门禁与签名构建隔离）');
