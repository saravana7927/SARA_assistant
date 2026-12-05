package com.saravana.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.task.TaskRunner
import com.saravana.assistant.tools.FindContactTool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(
    val isUser: Boolean,
    val text: String
)

class AssistantViewModel(
    private val taskRunner: TaskRunner = TaskRunner(
        findContactTool = FindContactTool(FakeContactRepository())
    )
) : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    fun sendMessage(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        _messages.update { it + ChatMessage(isUser = true, text = trimmed) }

        viewModelScope.launch {
            val replies = taskRunner.handle(trimmed)
            val assistantMessages = replies.map { ChatMessage(isUser = false, text = it) }
            _messages.update { it + assistantMessages }
        }
    }
}
