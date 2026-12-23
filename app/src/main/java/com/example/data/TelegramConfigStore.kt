package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig

class TelegramConfigStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): TelegramConfig {
        val envToken = sanitizeEnvValue(safeBuildConfig { BuildConfig.TELEGRAM_BOT_TOKEN })
        val envChannel = sanitizeEnvValue(safeBuildConfig { BuildConfig.TELEGRAM_CHANNEL_ID })
        val envChat = sanitizeEnvValue(safeBuildConfig { BuildConfig.TELEGRAM_CHAT_ID })

        val token = prefs.getString(KEY_BOT_TOKEN, null)?.trim().takeUnless { it.isNullOrEmpty() }
            ?: envToken
        val channelId = prefs.getString(KEY_CHANNEL_ID, null)?.trim().takeUnless { it.isNullOrEmpty() }
            ?: envChannel.ifBlank { DEFAULT_CHANNEL_ID }
        val chatId = prefs.getString(KEY_CHAT_ID, null)?.trim().takeUnless { it.isNullOrEmpty() }
            ?: envChat

        return TelegramConfig(
            botToken = token,
            channelId = channelId,
            chatId = chatId,
            sendChatLogs = prefs.getBoolean(KEY_SEND_CHAT_LOGS, true),
            fallbackToLinkOnBlock = prefs.getBoolean(KEY_FALLBACK_LINK, true),
        )
    }

    fun save(config: TelegramConfig) {
        prefs.edit()
            .putString(KEY_BOT_TOKEN, config.botToken.trim())
            .putString(KEY_CHANNEL_ID, config.channelId.trim())
            .putString(KEY_CHAT_ID, config.chatId.trim())
            .putBoolean(KEY_SEND_CHAT_LOGS, config.sendChatLogs)
            .putBoolean(KEY_FALLBACK_LINK, config.fallbackToLinkOnBlock)
            .apply()
    }

    fun isUsingEnvToken(): Boolean {
        val saved = prefs.getString(KEY_BOT_TOKEN, null)?.trim()
        val envToken = sanitizeEnvValue(safeBuildConfig { BuildConfig.TELEGRAM_BOT_TOKEN })
        return saved.isNullOrEmpty() && envToken.isNotBlank()
    }

    private fun safeBuildConfig(block: () -> String): String {
        return try {
            block()
        } catch (_: Throwable) {
            ""
        }
    }

    private fun sanitizeEnvValue(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val upper = trimmed.uppercase()
        if (upper.startsWith("MY_") || upper.startsWith("YOUR_") || upper.contains("PLACEHOLDER")) {
            return ""
        }
        return trimmed
    }

    companion object {
        private const val PREFS_NAME = "telebrowse_telegram_prefs"
        private const val KEY_BOT_TOKEN = "bot_token"
        private const val KEY_CHANNEL_ID = "channel_id"
        private const val KEY_CHAT_ID = "chat_id"
        private const val KEY_SEND_CHAT_LOGS = "send_chat_logs"
        private const val KEY_FALLBACK_LINK = "fallback_link"
        private const val DEFAULT_CHANNEL_ID = "-1003612328716"
    }
}
