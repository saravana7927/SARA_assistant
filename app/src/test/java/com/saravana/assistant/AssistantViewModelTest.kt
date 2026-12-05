package com.saravana.assistant

import androidx.lifecycle.ViewModelStore
import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.tools.Dialer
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
        voiceSettingsStore: InMemoryVoiceSettingsStore = InMemoryVoiceSettingsStore()
    ): AssistantViewModel {
        return AssistantViewModel(
            contactRepository = FakeContactRepository(),
            dialer = Dialer { },
            speechOutput = speechOutput,
            voiceSettingsStore = voiceSettingsStore,
            hasContactsPermission = { true },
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
    fun `onCleared shuts down speech output`() {
        val speech = FakeSpeechOutput()
        val vm = createViewModel(speechOutput = speech)
        val store = ViewModelStore()
        store.put("assistant", vm)

        assertEquals(0, speech.shutdownCount)
        store.clear()
        assertEquals(1, speech.shutdownCount)
    }
}
