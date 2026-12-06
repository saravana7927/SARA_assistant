package com.saravana.assistant.voice

class FakeSpeechInput : SpeechInput {
    private var listener: SpeechInputListener? = null

    var startCount: Int = 0
        private set
    var stopCount: Int = 0
        private set
    var shutdownCount: Int = 0
        private set
    var isListening: Boolean = false
        private set

    override fun setListener(listener: SpeechInputListener?) {
        this.listener = listener
    }

    override fun start() {
        startCount++
        isListening = true
        listener?.onListeningChanged(true)
    }

    override fun stop() {
        stopCount++
        isListening = false
        listener?.onListeningChanged(false)
    }

    override fun shutdown() {
        shutdownCount++
        isListening = false
    }

    fun emitPartial(text: String) {
        listener?.onPartialText(text)
    }

    fun emitStatus(message: String) {
        listener?.onStatus(message)
    }

    fun emitFinal(text: String) {
        isListening = false
        listener?.onListeningChanged(false)
        listener?.onFinalText(text)
    }

    fun emitError(message: String) {
        isListening = false
        listener?.onListeningChanged(false)
        listener?.onError(message)
    }
}
