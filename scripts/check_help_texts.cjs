// 检查旧“使用说明及反馈”入口与首次弹窗已从当前 UI 移除。
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const files = [
    path.join(root, 'app', 'src', 'main', 'java', 'h', 'Hchat', 'ui', 'miuix', 'HelpMiuixPages.kt'),
    path.join(root, 'app', 'src', 'main', 'java', 'h', 'Hchat', 'ui', 'miuix', 'MainSettingsPageMiuix.kt'),
    path.join(root, 'app', 'src', 'main', 'java', 'h', 'Hchat', 'ui', 'miuix', 'MiuixSettingsPage.kt'),
    path.join(root, 'app', 'src', 'main', 'java', 'h', 'Hchat', 'ui', 'miuix', 'AboutMiuixPages.kt')
];

const failures = [];
for (const file of files) {
    const text = fs.readFileSync(file, 'utf8');
    for (const needle of ['HelpEntryCard', 'FirstUseHelpDialog', 'first_use_help_shown', '使用说明与反馈', '历史版本']) {
        if (text.includes(needle)) failures.push(path.relative(root, file) + ' 仍包含旧 UI: ' + needle);
    }
}

if (failures.length > 0) {
    console.error('初始版本 UI 清理检查失败：');
    for (const failure of failures) console.error('  - ' + failure);
    process.exit(1);
}
console.log('初始版本 UI 检查通过（使用说明/反馈入口与历史版本列表已移除）');
