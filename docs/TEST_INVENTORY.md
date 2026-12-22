# Gradle 测试清单（自动生成，勿手改）

本文件由 `node scripts/gen_test_inventory.cjs` 生成；新增/删除测试后运行 `node scripts/gen_test_inventory.cjs` 更新，CI 用 `--check` 校验。

统计口径：`app/src/test` 下的 `.kt`/`.java` 文件数与 `@Test` 文本出现次数（不执行测试）。

总计：99 个测试文件，509 个 `@Test`。

| 包路径 | 文件数 | @Test |
| --- | ---: | ---: |
| `com.tencent.mm.storage` | 1 | 0 |
| `h.Hchat` | 1 | 5 |
| `h.Hchat.dexkit` | 4 | 14 |
| `h.Hchat.hooks.api.sns` | 1 | 5 |
| `h.Hchat.hooks.items.antirecall` | 1 | 4 |
| `h.Hchat.hooks.items.automessageforward` | 1 | 4 |
| `h.Hchat.hooks.items.autoreply` | 4 | 24 |
| `h.Hchat.hooks.items.chattoolbar` | 3 | 16 |
| `h.Hchat.hooks.items.conversationgroup` | 10 | 51 |
| `h.Hchat.hooks.items.conversationpriority` | 1 | 3 |
| `h.Hchat.hooks.items.conversationtabs` | 1 | 14 |
| `h.Hchat.hooks.items.customfriendavatar` | 1 | 3 |
| `h.Hchat.hooks.items.groupleave` | 3 | 11 |
| `h.Hchat.hooks.items.hchatextra` | 3 | 13 |
| `h.Hchat.hooks.items.inputhint` | 1 | 5 |
| `h.Hchat.hooks.items.keywordnotify` | 1 | 5 |
| `h.Hchat.hooks.items.legacychatinput` | 1 | 3 |
| `h.Hchat.hooks.items.linkparse` | 12 | 29 |
| `h.Hchat.hooks.items.messageblock` | 2 | 18 |
| `h.Hchat.hooks.items.moments` | 4 | 17 |
| `h.Hchat.hooks.items.musicorder` | 1 | 11 |
| `h.Hchat.hooks.items.payment.core` | 2 | 6 |
| `h.Hchat.hooks.items.payment.detect` | 2 | 15 |
| `h.Hchat.hooks.items.payment.transfer` | 2 | 12 |
| `h.Hchat.hooks.items.scheduledtask` | 1 | 7 |
| `h.Hchat.hooks.items.script.agent` | 25 | 170 |
| `h.Hchat.hooks.items.voicecountdown` | 2 | 12 |
| `h.Hchat.media` | 2 | 6 |
| `h.Hchat.ui.miuix` | 4 | 17 |
| `h.Hchat.utils` | 2 | 9 |

新增测试请放 `app/src/test`（Gradle JUnit/Robolectric），不要新增读生产源码切片的脚本。
