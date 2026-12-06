package com.saravana.assistant.llm

sealed class LlmDecision {
    data class ToolCall(
        val toolName: String,
        val args: Map<String, Any?>
    ) : LlmDecision()

    data class Reply(val text: String) : LlmDecision()
}

interface LlmClient {
    suspend fun decide(
        userInput: String,
        availableTools: List<String>,
        history: List<String> = emptyList()
    ): LlmDecision
}
