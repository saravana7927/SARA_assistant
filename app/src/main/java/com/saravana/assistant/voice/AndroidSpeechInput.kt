package com.saravana.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

class AndroidSpeechInput(
    context: Context,
    private val biasingStringsProvider: () -> List<String> = { emptyList() }
) : SpeechInput {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var listener: SpeechInputListener? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var isShutdown = false
    private var isListening = false
    private var manualStop = false
    private var sessionToken = 0L
    private var offlinePackNoticeShown = false

    override fun setListener(listener: SpeechInputListener?) {
        this.listener = listener
    }

    override fun start() {
        runOnMain {
            if (isShutdown) return@runOnMain
            startOnMain()
        }
    }

    override fun stop() {
        runOnMain {
            if (isShutdown) return@runOnMain
            manualStop = true
            isListening = false
            sessionToken++
            val current = speechRecognizer
            if (current == null) {
                listener?.onListeningChanged(false)
                return@runOnMain
            }
            try {
                current.stopListening()
            } catch (_: Throwable) {
                destroyRecognizer()
                listener?.onListeningChanged(false)
            }
        }
    }

    override fun shutdown() {
        listener = null
        runOnMain {
            isShutdown = true
            isListening = false
            sessionToken++
            destroyRecognizer()
        }
    }

    private fun startOnMain() {
        destroyRecognizer()
        manualStop = false
        val token = ++sessionToken
        val intent = buildRecognitionIntent()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        ) {
            val onDeviceRecognizer = try {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } catch (t: Throwable) {
                Log.w(TAG, "[on-device] Failed to create on-device recognizer, falling back", t)
                startFallbackRecognizer(intent)
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                checkSupportAndStartOnDevice(onDeviceRecognizer, intent, token)
            } else {
                startWithRecognizer(onDeviceRecognizer, intent, MODE_ON_DEVICE)
            }
        } else {
            startFallbackRecognizer(intent)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun checkSupportAndStartOnDevice(
        onDeviceRecognizer: SpeechRecognizer,
        intent: Intent,
        token: Long
    ) {
        speechRecognizer = onDeviceRecognizer
        try {
            onDeviceRecognizer.checkRecognitionSupport(
                intent,
                ContextCompat.getMainExecutor(appContext),
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        if (isShutdown || token != sessionToken || manualStop) {
                            destroyIfSame(onDeviceRecognizer)
                            return
                        }
                        val enInInstalled = recognitionSupport.installedOnDeviceLanguages.any { lang ->
                            lang.equals(LANGUAGE_EN_IN, ignoreCase = true) ||
                                lang.equals("en_IN", ignoreCase = true)
                        }
                        if (enInInstalled) {
                            startWithRecognizer(onDeviceRecognizer, intent, MODE_ON_DEVICE)
                        } else {
                            Log.w(
                                TAG,
                                "[$MODE_ON_DEVICE] Offline speech pack not installed for $LANGUAGE_EN_IN " +
                                    "(installed=${recognitionSupport.installedOnDeviceLanguages}, " +
                                    "pending=${recognitionSupport.pendingOnDeviceLanguages}, " +
                                    "supported=${recognitionSupport.supportedOnDeviceLanguages}); falling back"
                            )
                            destroyIfSame(onDeviceRecognizer)
                            notifyOfflinePackMissingOnce()
                            startFallbackRecognizer(intent)
                        }
                    }

                    override fun onError(error: Int) {
                        if (isShutdown || token != sessionToken || manualStop) {
                            destroyIfSame(onDeviceRecognizer)
                            return
                        }
                        Log.w(
                            TAG,
                            "[$MODE_ON_DEVICE] checkRecognitionSupport failed ($error); falling back"
                        )
                        destroyIfSame(onDeviceRecognizer)
                        notifyOfflinePackMissingOnce()
                        startFallbackRecognizer(intent)
                    }
                }
            )
        } catch (t: Throwable) {
            Log.w(TAG, "[$MODE_ON_DEVICE] checkRecognitionSupport threw, falling back", t)
            destroyIfSame(onDeviceRecognizer)
            startFallbackRecognizer(intent)
        }
    }

    private fun notifyOfflinePackMissingOnce() {
        if (!offlinePackNoticeShown) {
            offlinePackNoticeShown = true
            listener?.onStatus(MSG_OFFLINE_PACK_NOT_INSTALLED)
        }
    }

    private fun startFallbackRecognizer(intent: Intent) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            isListening = false
            listener?.onListeningChanged(false)
            listener?.onError("Speech recognition service is not available on this device.")
            return
        }

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (t: Throwable) {
            isListening = false
            listener?.onListeningChanged(false)
            listener?.onError(t.message ?: "Unable to start speech recognizer.")
            return
        }

        startWithRecognizer(recognizer, intent, MODE_FALLBACK)
    }

    private fun startWithRecognizer(
        recognizer: SpeechRecognizer,
        intent: Intent,
        mode: String
    ) {
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(SessionListener(mode))
        try {
            isListening = true
            listener?.onListeningChanged(true)
            Log.i(TAG, "[$mode] Listening started (lang=$LANGUAGE_EN_IN)")
            recognizer.startListening(intent)
        } catch (t: Throwable) {
            isListening = false
            destroyRecognizer()
            listener?.onListeningChanged(false)
            listener?.onError(t.message ?: "Failed to start microphone listening.")
        }
    }

    private fun buildRecognitionIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE_EN_IN)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val biasingStrings = biasingStringsProvider()
                if (biasingStrings.isNotEmpty()) {
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_BIASING_STRINGS,
                        ArrayList(biasingStrings)
                    )
                }
            }
        }
    }

    private fun destroyIfSame(recognizer: SpeechRecognizer) {
        if (speechRecognizer === recognizer) {
            destroyRecognizer()
        } else {
            try {
                recognizer.destroy()
            } catch (_: Throwable) {
                // Ignore destroy failures.
            }
        }
    }

    private fun destroyRecognizer() {
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            try {
                current.cancel()
            } catch (_: Throwable) {
                // Ignore cancel failures.
            }
            try {
                current.destroy()
            } catch (_: Throwable) {
                // Ignore destroy failures.
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private inner class SessionListener(
        private val mode: String
    ) : RecognitionListener {
        private var finished = false
        private var lastPartial: String = ""

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (finished) return
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                lastPartial = partial
                listener?.onPartialText(partial)
            }
        }

        override fun onResults(results: Bundle?) {
            if (finished) return
            finished = true
            isListening = false

            val finalText = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
                .ifEmpty { lastPartial }

            destroyRecognizer()
            listener?.onListeningChanged(false)
            if (finalText.isNotEmpty()) {
                Log.i(TAG, "[$mode] Recognized: \"$finalText\"")
                listener?.onFinalText(finalText)
            }
        }

        override fun onError(error: Int) {
            if (finished) return
            finished = true
            isListening = false

            val fallbackPartial = lastPartial
            destroyRecognizer()
            listener?.onListeningChanged(false)

            if (manualStop && fallbackPartial.isNotEmpty()) {
                Log.i(TAG, "[$mode] Recognized: \"$fallbackPartial\"")
                listener?.onFinalText(fallbackPartial)
                return
            }

            if (manualStop && (error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_CLIENT)
            ) {
                return
            }

            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that. Tap Mic or type below."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Microphone permission is required for voice input."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Speech recognition needs internet or an offline voice pack."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    "Speech recognizer is busy. Please try again."
                else -> "Speech recognition error ($error). You can keep using text."
            }
            Log.w(TAG, "[$mode] Error ($error): $message")
            listener?.onError(message)
        }
    }

    companion object {
        private const val TAG = "STT"
        private const val LANGUAGE_EN_IN = "en-IN"
        private const val MODE_ON_DEVICE = "on-device"
        private const val MODE_FALLBACK = "fallback"
        private const val MSG_OFFLINE_PACK_NOT_INSTALLED = "Offline speech pack not installed"
    }
}
