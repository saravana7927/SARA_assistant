package com.saravana.assistant.voice

interface SpeechInputListener {
    fun onPartialText(text: String)
    fun onFinalText(text: String)
    fun onError(message: String)
    fun onStatus(message: String) {}
    fun onListeningChanged(isListening: Boolean) {}
}

interface SpeechInput {
    fun setListener(listener: SpeechInputListener?)
    fun start()
    fun stop()
    fun shutdown()
}
