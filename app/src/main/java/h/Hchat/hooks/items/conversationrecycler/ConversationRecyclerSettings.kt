package h.Hchat.hooks.items.conversationrecycler

import android.content.Context
import android.content.SharedPreferences
import h.Hchat.preferences.ConfigStore

object ConversationRecyclerSettings {
    const val KEY_ENABLE = "enable"
    const val DEFAULT_ENABLE = false

    fun prefs(context: Context): SharedPreferences =
        ConfigStore(context).getFeaturePrefs(ConversationRecyclerFeature.ID)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLE, DEFAULT_ENABLE)
}
