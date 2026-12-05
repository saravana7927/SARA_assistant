package com.saravana.assistant.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.UUID

class TtsSpeechOutput(context: Context) : SpeechOutput {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var isFailed = false
    private var isShutdown = false
    private var pendingUtterance: String? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                onTtsInit(status)
            }
        } catch (_: Throwable) {
            isFailed = true
            tts = null
        }
    }

    @Synchronized
    private fun onTtsInit(status: Int) {
        if (isShutdown) return
        if (status != TextToSpeech.SUCCESS) {
            isFailed = true
            pendingUtterance = null
            return
        }

        val engine = tts ?: run {
            isFailed = true
            pendingUtterance = null
            return
        }

        val defaultLocale = Locale.getDefault()
        val preferredLocale = if (defaultLocale.language == Locale.ENGLISH.language) {
            defaultLocale
        } else {
            Locale.US
        }

        var result = trySetLanguage(engine, preferredLocale)
        if (isLanguageUnavailable(result) && preferredLocale != Locale.US) {
            result = trySetLanguage(engine, Locale.US)
        }

        if (isLanguageUnavailable(result)) {
            isFailed = true
            pendingUtterance = null
            return
        }

        isReady = true
        val queued = pendingUtterance
        pendingUtterance = null
        if (!queued.isNullOrBlank()) {
            speakInternal(engine, queued)
        }
    }

    private fun trySetLanguage(engine: TextToSpeech, locale: Locale): Int {
        return try {
            engine.setLanguage(locale)
        } catch (_: Throwable) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun isLanguageUnavailable(result: Int): Boolean {
        return result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED ||
            result < 0
    }

    @Synchronized
    override fun speak(text: String) {
        if (text.isBlank() || isShutdown || isFailed) return
        val engine = tts ?: return
        if (!isReady) {
            pendingUtterance = text
            return
        }
        speakInternal(engine, text)
    }

    private fun speakInternal(engine: TextToSpeech, text: String) {
        try {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        } catch (_: Throwable) {
            // Fail silently so the text UI stays usable if TTS is unavailable.
        }
    }

    @Synchronized
    override fun stop() {
        pendingUtterance = null
        if (isShutdown) return
        try {
            tts?.stop()
        } catch (_: Throwable) {
            // Ignore TTS stop failures.
        }
    }

    @Synchronized
    override fun shutdown() {
        isShutdown = true
        isReady = false
        pendingUtterance = null
        val engine = tts
        tts = null
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (_: Throwable) {
            // Ignore TTS shutdown failures.
        }
    }
}
