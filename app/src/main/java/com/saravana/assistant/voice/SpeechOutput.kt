package com.saravana.assistant.voice

interface SpeechOutput {
    fun speak(text: String, onDone: (() -> Unit)? = null)
    fun stop()
    fun shutdown()
}
