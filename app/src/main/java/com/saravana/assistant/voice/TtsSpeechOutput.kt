package com.saravana.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

class TtsSpeechOutput(context: Context) : SpeechOutput {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var isFailed = false
    private var isShutdown = false
    private var pendingUtterance: Pair<String, (() -> Unit)?>? = null
    private val utteranceCallbacks = HashMap<String, () -> Unit>()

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

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                val callback = synchronized(this@TtsSpeechOutput) {
                    if (isShutdown || utteranceId == null) null else utteranceCallbacks.remove(utteranceId)
                }
                if (callback != null) {
                    mainHandler.post { callback() }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                synchronized(this@TtsSpeechOutput) {
                    if (utteranceId != null) utteranceCallbacks.remove(utteranceId)
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                synchronized(this@TtsSpeechOutput) {
                    if (utteranceId != null) utteranceCallbacks.remove(utteranceId)
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                synchronized(this@TtsSpeechOutput) {
                    if (utteranceId != null) utteranceCallbacks.remove(utteranceId)
                }
            }
        })

        isReady = true
        val queued = pendingUtterance
        pendingUtterance = null
        if (queued != null && queued.first.isNotBlank()) {
            speakInternal(engine, queued.first, queued.second)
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
    override fun speak(text: String, onDone: (() -> Unit)?) {
        if (text.isBlank() || isShutdown || isFailed) return
        val engine = tts ?: return
        if (!isReady) {
            pendingUtterance = text to onDone
            return
        }
        speakInternal(engine, text, onDone)
    }

    private fun speakInternal(engine: TextToSpeech, text: String, onDone: (() -> Unit)?) {
        val utteranceId = UUID.randomUUID().toString()
        utteranceCallbacks.clear()
        if (onDone != null) {
            utteranceCallbacks[utteranceId] = onDone
        }
        try {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (_: Throwable) {
            utteranceCallbacks.remove(utteranceId)
        }
    }

    @Synchronized
    override fun stop() {
        pendingUtterance = null
        utteranceCallbacks.clear()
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
        utteranceCallbacks.clear()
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
