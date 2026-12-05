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
import com.saravana.assistant.tools.AndroidDialer
import com.saravana.assistant.tools.Dialer
import com.saravana.assistant.tools.FindContactTool
import com.saravana.assistant.tools.PlaceCallTool
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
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
    private val hasContactsPermission: () -> Boolean = { true },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _requestContactsPermission = MutableStateFlow(false)
    val requestContactsPermission: StateFlow<Boolean> = _requestContactsPermission.asStateFlow()

    private var pendingPermissionDeferred: CompletableDeferred<Boolean>? = null
    private val handleMutex = Mutex()

    private val taskRunner = TaskRunner(
        findContactTool = FindContactTool(contactRepository),
        placeCallTool = PlaceCallTool(contactRepository, dialer),
        ensureContactsPermission = ::ensureContactsPermission
    )

    fun sendMessage(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        _messages.update { it + ChatMessage(isUser = true, text = trimmed) }

        viewModelScope.launch {
            handleMutex.withLock {
                val replies = withContext(ioDispatcher) {
                    taskRunner.handle(trimmed)
                }
                val assistantMessages = replies.map { ChatMessage(isUser = false, text = it) }
                _messages.update { it + assistantMessages }
            }
        }
    }

    fun onContactsPermissionResult(granted: Boolean) {
        _requestContactsPermission.value = false
        pendingPermissionDeferred?.complete(granted)
        pendingPermissionDeferred = null
    }

    private suspend fun ensureContactsPermission(): Boolean {
        if (hasContactsPermission()) return true
        val deferred = CompletableDeferred<Boolean>()
        pendingPermissionDeferred = deferred
        _requestContactsPermission.value = true
        return deferred.await()
    }

    override fun onCleared() {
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
                    return AssistantViewModel(
                        contactRepository = repository,
                        dialer = dialer,
                        hasContactsPermission = {
                            ContextCompat.checkSelfPermission(
                                appContext,
                                Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                        }
                    ) as T
                }
            }
        }
    }
}
