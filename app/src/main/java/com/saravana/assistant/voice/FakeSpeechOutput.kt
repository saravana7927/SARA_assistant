package com.saravana.assistant.voice

class FakeSpeechOutput : SpeechOutput {
    val spokenMessages = mutableListOf<String>()
    var stopCount: Int = 0
        private set
    var shutdownCount: Int = 0
        private set

    override fun speak(text: String) {
        spokenMessages.add(text)
    }

    override fun stop() {
        stopCount++
    }

    override fun shutdown() {
        shutdownCount++
    }
}
