package com.saravana.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.saravana.assistant.contacts.AndroidContactRepository
import com.saravana.assistant.contacts.ContactRepository
import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.contacts.SharedPreferencesAliasStore
import com.saravana.assistant.task.TaskRunner
import com.saravana.assistant.task.TaskState
import com.saravana.assistant.tools.AndroidDialer
import com.saravana.assistant.tools.Dialer
import com.saravana.assistant.tools.FindContactTool
import com.saravana.assistant.tools.PlaceCallTool
import com.saravana.assistant.voice.AndroidSpeechInput
import com.saravana.assistant.voice.FakeSpeechInput
import com.saravana.assistant.voice.FakeSpeechOutput
import com.saravana.assistant.voice.InMemoryVoiceSettingsStore
import com.saravana.assistant.voice.SharedPreferencesVoiceSettingsStore
import com.saravana.assistant.voice.SpeechInput
import com.saravana.assistant.voice.SpeechInputListener
import com.saravana.assistant.voice.SpeechOutput
import com.saravana.assistant.voice.TtsSpeechOutput
import com.saravana.assistant.voice.VoiceSettingsStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ChatMessage(
    val isUser: Boolean,
    val text: String
)

class AssistantViewModel(
    contactRepository: ContactRepository = FakeContactRepository(),
    dialer: Dialer = Dialer { },
    private val speechOutput: SpeechOutput = FakeSpeechOutput(),
    private val speechInput: SpeechInput = FakeSpeechInput(),
    private val voiceSettingsStore: VoiceSettingsStore = InMemoryVoiceSettingsStore(),
    private val hasContactsPermission: () -> Boolean = { true },
    private val hasAudioPermission: () -> Boolean = { true },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    customScope: CoroutineScope? = null
) : ViewModel() {

    private val scope: CoroutineScope = customScope ?: viewModelScope

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isMuted = MutableStateFlow(voiceSettingsStore.isMuted())
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _requestContactsPermission = MutableStateFlow(false)
    val requestContactsPermission: StateFlow<Boolean> = _requestContactsPermission.asStateFlow()

    private val _requestAudioPermission = MutableStateFlow(false)
    val requestAudioPermission: StateFlow<Boolean> = _requestAudioPermission.asStateFlow()

    private var pendingPermissionDeferred: CompletableDeferred<Boolean>? = null
    private var lastInputWasVoice: Boolean = false
    private val handleMutex = Mutex()

    private val taskRunner = TaskRunner(
        findContactTool = FindContactTool(contactRepository),
        placeCallTool = PlaceCallTool(contactRepository, dialer),
        ensureContactsPermission = ::ensureContactsPermission
    )

    init {
        speechInput.setListener(object : SpeechInputListener {
            override fun onPartialText(text: String) {
                _partialText.value = text
            }

            override fun onFinalText(text: String) {
                _isListening.value = false
                _partialText.value = ""
                val trimmed = text.trim()
                if (trimmed.isNotEmpty()) {
                    lastInputWasVoice = true
                    submitUserInput(trimmed)
                }
            }

            override fun onError(message: String) {
                _isListening.value = false
                _partialText.value = ""
                val text = message.trim().ifEmpty { "Voice input failed. You can keep using text." }
                _messages.update { it + ChatMessage(isUser = false, text = text) }
            }

            override fun onStatus(message: String) {
                val text = message.trim()
                if (text.isNotEmpty()) {
                    _messages.update { it + ChatMessage(isUser = false, text = text) }
                }
            }

            override fun onListeningChanged(isListening: Boolean) {
                _isListening.value = isListening
                if (!isListening) {
                    _partialText.value = ""
                }
            }
        })
    }

    fun sendMessage(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        if (_isListening.value) {
            speechInput.stop()
            _isListening.value = false
            _partialText.value = ""
        }
        lastInputWasVoice = false
        submitUserInput(trimmed)
    }

    private fun submitUserInput(trimmed: String) {
        speechOutput.stop()
        _messages.update { it + ChatMessage(isUser = true, text = trimmed) }

        scope.launch {
            handleMutex.withLock {
                val replies = withContext(ioDispatcher) {
                    taskRunner.handle(trimmed)
                }
                val assistantMessages = replies.map { ChatMessage(isUser = false, text = it) }
                _messages.update { it + assistantMessages }
                if (!_isMuted.value) {
                    val shouldAutoReopenMic = lastInputWasVoice &&
                        taskRunner.state is TaskState.WaitingForAnswer &&
                        hasAudioPermission()
                    replies.forEachIndexed { index, reply ->
                        val isLast = index == replies.lastIndex
                        val onDone: (() -> Unit)? = if (isLast && shouldAutoReopenMic) {
                            { startListeningInternal() }
                        } else {
                            null
                        }
                        speechOutput.speak(reply, onDone = onDone)
                    }
                }
            }
        }
    }

    fun onMicClick() {
        if (_isListening.value) {
            speechInput.stop()
            _isListening.value = false
            return
        }

        if (hasAudioPermission()) {
            startListeningInternal()
        } else {
            speechOutput.stop()
            _requestAudioPermission.value = true
        }
    }

    private fun startListeningInternal() {
        if (_isListening.value) return
        speechOutput.stop()
        _partialText.value = ""
        _isListening.value = true
        speechInput.start()
    }

    fun setMuted(muted: Boolean) {
        voiceSettingsStore.setMuted(muted)
        _isMuted.value = muted
        if (muted) {
            speechOutput.stop()
        }
    }

    fun stopSpeech() {
        speechOutput.stop()
    }

    fun stopListening() {
        if (_isListening.value) {
            speechInput.stop()
            _isListening.value = false
            _partialText.value = ""
        }
    }

    fun onContactsPermissionResult(granted: Boolean) {
        _requestContactsPermission.value = false
        pendingPermissionDeferred?.complete(granted)
        pendingPermissionDeferred = null
    }

    fun onAudioPermissionResult(granted: Boolean) {
        _requestAudioPermission.value = false
        if (granted) {
            startListeningInternal()
        } else {
            _messages.update {
                it + ChatMessage(
                    isUser = false,
                    text = "Microphone permission is required for voice input. You can still type your message below."
                )
            }
        }
    }

    private suspend fun ensureContactsPermission(): Boolean {
        if (hasContactsPermission()) return true
        val deferred = CompletableDeferred<Boolean>()
        pendingPermissionDeferred = deferred
        _requestContactsPermission.value = true
        return deferred.await()
    }

    override fun onCleared() {
        speechInput.setListener(null)
        speechInput.shutdown()
        speechOutput.shutdown()
        pendingPermissionDeferred?.complete(false)
        pendingPermissionDeferred = null
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val aliasStore = SharedPreferencesAliasStore(appContext)
                    val repository = AndroidContactRepository(appContext, aliasStore)
                    val dialer = AndroidDialer(appContext)
                    val speechOutput = TtsSpeechOutput(appContext)
                    val speechInput = AndroidSpeechInput(
                        context = appContext,
                        biasingStringsProvider = { repository.getBiasingStrings() }
                    )
                    val voiceSettingsStore = SharedPreferencesVoiceSettingsStore(appContext)
                    return AssistantViewModel(
                        contactRepository = repository,
                        dialer = dialer,
                        speechOutput = speechOutput,
                        speechInput = speechInput,
                        voiceSettingsStore = voiceSettingsStore,
                        hasContactsPermission = {
                            ContextCompat.checkSelfPermission(
                                appContext,
                                Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                        },
                        hasAudioPermission = {
                            ContextCompat.checkSelfPermission(
                                appContext,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                        }
                    ) as T
                }
            }
        }
    }
}
