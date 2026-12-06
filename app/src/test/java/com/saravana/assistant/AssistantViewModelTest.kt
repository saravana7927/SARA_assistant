package com.saravana.assistant

import androidx.lifecycle.ViewModelStore
import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.tools.Dialer
import com.saravana.assistant.voice.FakeSpeechInput
import com.saravana.assistant.voice.FakeSpeechOutput
import com.saravana.assistant.voice.InMemoryVoiceSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantViewModelTest {

    private fun createViewModel(
        speechOutput: FakeSpeechOutput = FakeSpeechOutput(),
        speechInput: FakeSpeechInput = FakeSpeechInput(),
        voiceSettingsStore: InMemoryVoiceSettingsStore = InMemoryVoiceSettingsStore(),
        hasAudioPermission: () -> Boolean = { true }
    ): AssistantViewModel {
        return AssistantViewModel(
            contactRepository = FakeContactRepository(),
            dialer = Dialer { },
            speechOutput = speechOutput,
            speechInput = speechInput,
            voiceSettingsStore = voiceSettingsStore,
            hasContactsPermission = { true },
            hasAudioPermission = hasAudioPermission,
            ioDispatcher = Dispatchers.Unconfined,
            customScope = CoroutineScope(Dispatchers.Unconfined)
        )
    }

    @Test
    fun `each TaskRunner reply is shown and spoken once`() {
        val speech = FakeSpeechOutput()
        val vm = createViewModel(speechOutput = speech)

        vm.sendMessage("call brother")
        assertEquals(
            listOf("Which one: Arun (Brother) or Karthik Anna?"),
            speech.spokenMessages
        )

        vm.sendMessage("2")
        assertEquals(
            listOf(
                "Which one: Arun (Brother) or Karthik Anna?",
                "Opening dialer for Karthik Anna (+91 98765 11111)."
            ),
            speech.spokenMessages
        )
        assertEquals(4, vm.messages.value.size)
        assertFalse(vm.isMuted.value)
    }

    @Test
    fun `when muted nothing is spoken and setting persists`() {
        val speech = FakeSpeechOutput()
        val store = InMemoryVoiceSettingsStore(initialMuted = false)
        val vm = createViewModel(speechOutput = speech, voiceSettingsStore = store)

        vm.setMuted(true)
        assertTrue(vm.isMuted.value)
        assertTrue(store.isMuted())
        assertEquals(1, speech.stopCount)

        vm.sendMessage("call brother")
        assertTrue(speech.spokenMessages.isEmpty())
        assertEquals(
            listOf("call brother", "Which one: Arun (Brother) or Karthik Anna?"),
            vm.messages.value.map { it.text }
        )

        vm.setMuted(false)
        assertFalse(store.isMuted())
        vm.sendMessage("2")
        assertEquals(
            listOf("Opening dialer for Karthik Anna (+91 98765 11111)."),
            speech.spokenMessages
        )
    }

    @Test
    fun `new input calls stop before speaking new reply`() {
        val speech = FakeSpeechOutput()
        val vm = createViewModel(speechOutput = speech)

        assertEquals(0, speech.stopCount)
        vm.sendMessage("hello")
        assertEquals(1, speech.stopCount)

        vm.sendMessage("call zzz")
        assertEquals(2, speech.stopCount)
        assertEquals(
            listOf(
                "I don't understand that yet.",
                "I can't find zzz. Who should I call?"
            ),
            speech.spokenMessages
        )
    }

    @Test
    fun `voice partial text updates live and final text reaches TaskRunner`() {
        val speechOut = FakeSpeechOutput()
        val speechIn = FakeSpeechInput()
        val vm = createViewModel(speechOutput = speechOut, speechInput = speechIn)

        vm.onMicClick()
        assertTrue(vm.isListening.value)
        assertEquals(1, speechIn.startCount)
        assertEquals(1, speechOut.stopCount)

        speechIn.emitPartial("call bro")
        assertEquals("call bro", vm.partialText.value)

        // Tap mic again to stop
        vm.onMicClick()
        assertEquals(1, speechIn.stopCount)

        speechIn.emitFinal("call brother")
        assertFalse(vm.isListening.value)
        assertEquals("", vm.partialText.value)
        assertEquals(
            listOf("call brother", "Which one: Arun (Brother) or Karthik Anna?"),
            vm.messages.value.map { it.text }
        )
        assertEquals(
            listOf("Which one: Arun (Brother) or Karthik Anna?"),
            speechOut.spokenMessages
        )
    }

    @Test
    fun `denied audio permission shows clear message and text input keeps working`() {
        val speechOut = FakeSpeechOutput()
        val speechIn = FakeSpeechInput()
        val vm = createViewModel(
            speechOutput = speechOut,
            speechInput = speechIn,
            hasAudioPermission = { false }
        )

        vm.onMicClick()
        assertTrue(vm.requestAudioPermission.value)
        assertEquals(0, speechIn.startCount)

        vm.onAudioPermissionResult(false)
        assertFalse(vm.requestAudioPermission.value)
        assertFalse(vm.isListening.value)
        assertEquals(0, speechIn.startCount)
        assertTrue(vm.messages.value.single().text.contains("Microphone permission"))

        vm.sendMessage("hello")
        assertEquals(
            listOf(
                "Microphone permission is required for voice input. You can still type your message below.",
                "hello",
                "I don't understand that yet."
            ),
            vm.messages.value.map { it.text }
        )
    }

    @Test
    fun `onCleared shuts down speech output and speech input`() {
        val speechOut = FakeSpeechOutput()
        val speechIn = FakeSpeechInput()
        val vm = createViewModel(speechOutput = speechOut, speechInput = speechIn)
        val store = ViewModelStore()
        store.put("assistant", vm)

        assertEquals(0, speechOut.shutdownCount)
        assertEquals(0, speechIn.shutdownCount)
        store.clear()
        assertEquals(1, speechOut.shutdownCount)
        assertEquals(1, speechIn.shutdownCount)
    }

    @Test
    fun `speech status message is shown without stopping listening`() {
        val speechOut = FakeSpeechOutput()
        val speechIn = FakeSpeechInput()
        val vm = createViewModel(speechOutput = speechOut, speechInput = speechIn)

        vm.onMicClick()
        assertTrue(vm.isListening.value)

        speechIn.emitStatus("Offline speech pack not installed")
        assertTrue(vm.isListening.value)
        assertEquals(
            listOf("Offline speech pack not installed"),
            vm.messages.value.map { it.text }
        )
    }

    @Test
    fun `mic auto-reopens after TTS finishes a voice-initiated question and not on Idle or typed input`() {
        val speechOut = FakeSpeechOutput()
        val speechIn = FakeSpeechInput()
        val vm = createViewModel(speechOutput = speechOut, speechInput = speechIn)

        // Voice-initiated ambiguous query -> WaitingForAnswer
        vm.onMicClick()
        assertEquals(1, speechIn.startCount)
        speechIn.emitFinal("call brother")
        assertFalse(vm.isListening.value)

        // Mic stays closed until TTS finishes speaking the question
        speechOut.completeLastUtterance()
        assertTrue(vm.isListening.value)
        assertEquals(2, speechIn.startCount)

        // Voice-initiated answer -> Idle (dialer opens) -> mic must NOT reopen
        speechIn.emitFinal("2")
        assertFalse(vm.isListening.value)
        speechOut.completeLastUtterance()
        assertFalse(vm.isListening.value)
        assertEquals(2, speechIn.startCount)

        // Typed ambiguous query -> mic must NOT auto-reopen
        vm.sendMessage("call brother")
        speechOut.completeLastUtterance()
        assertFalse(vm.isListening.value)
        assertEquals(2, speechIn.startCount)
    }

    @Test
    fun `stopping speech cancels pending mic auto-reopen`() {
        val speechOut = FakeSpeechOutput()
        val speechIn = FakeSpeechInput()
        val vm = createViewModel(speechOutput = speechOut, speechInput = speechIn)

        vm.onMicClick()
        speechIn.emitFinal("call brother")
        vm.stopSpeech()

        speechOut.completeLastUtterance()
        assertFalse(vm.isListening.value)
        assertEquals(1, speechIn.startCount)
    }
}
