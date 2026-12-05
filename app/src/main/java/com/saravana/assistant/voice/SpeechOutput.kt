package com.saravana.assistant.voice

interface SpeechOutput {
    fun speak(text: String)
    fun stop()
    fun shutdown()
}
