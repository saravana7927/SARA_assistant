package com.saravana.assistant.voice

class FakeSpeechOutput : SpeechOutput {
    val spokenMessages = mutableListOf<String>()
    var stopCount: Int = 0
        private set
    var shutdownCount: Int = 0
        private set
    private var lastOnDone: (() -> Unit)? = null

    override fun speak(text: String, onDone: (() -> Unit)?) {
        spokenMessages.add(text)
        lastOnDone = onDone
    }

    fun completeLastUtterance() {
        val callback = lastOnDone
        lastOnDone = null
        callback?.invoke()
    }

    override fun stop() {
        stopCount++
        lastOnDone = null
    }

    override fun shutdown() {
        shutdownCount++
        lastOnDone = null
    }
}
