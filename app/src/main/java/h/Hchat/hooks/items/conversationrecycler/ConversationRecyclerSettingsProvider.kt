package h.Hchat.hooks.items.conversationrecycler

import h.Hchat.ui.FeatureSettingsProvider
import h.Hchat.ui.SimpleFeatureSettingsProvider

class ConversationRecyclerSettingsProvider : SimpleFeatureSettingsProvider(
    ConversationRecyclerFeature.ID,
    "会话列表 使用 RecyclerView",
    "使用微信内置的 RecyclerView 会话列表实验（clicfg_conv_recycler_view），需重启微信生效",
    FeatureSettingsProvider.CATEGORY_ENTERTAINMENT
)
