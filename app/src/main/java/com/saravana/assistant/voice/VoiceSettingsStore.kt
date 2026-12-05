package com.saravana.assistant.voice

import android.content.Context

interface VoiceSettingsStore {
    fun isMuted(): Boolean
    fun setMuted(muted: Boolean)
}

class InMemoryVoiceSettingsStore(
    initialMuted: Boolean = false
) : VoiceSettingsStore {
    private var muted = initialMuted

    override fun isMuted(): Boolean = muted

    override fun setMuted(muted: Boolean) {
        this.muted = muted
    }
}

class SharedPreferencesVoiceSettingsStore(
    context: Context,
    prefsName: String = "assistant_voice_settings"
) : VoiceSettingsStore {

    private val prefs = context.applicationContext
        .getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun isMuted(): Boolean = prefs.getBoolean(KEY_MUTED, false)

    override fun setMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_MUTED, muted).apply()
    }

    companion object {
        private const val KEY_MUTED = "tts_muted"
    }
}
