package com.saravana.assistant.llm

class FakeLlmClient : LlmClient {

    private val scriptedQueue = ArrayDeque<LlmDecision>()
    val recordedInputs = mutableListOf<String>()

    fun enqueue(decision: LlmDecision) {
        scriptedQueue.addLast(decision)
    }

    override suspend fun decide(
        userInput: String,
        availableTools: List<String>,
        history: List<String>
    ): LlmDecision {
        val trimmed = userInput.trim()
        recordedInputs.add(trimmed)

        if (scriptedQueue.isNotEmpty()) {
            return scriptedQueue.removeFirst()
        }

        return ruleBasedDecision(trimmed)
    }

    private fun ruleBasedDecision(input: String): LlmDecision {
        if (input.isEmpty()) {
            return LlmDecision.Reply("I don't understand that yet.")
        }

        if (BARE_CALL_REGEX.matches(input)) {
            return LlmDecision.ToolCall(
                toolName = "ask_user",
                args = mapOf("question" to "Who should I call?")
            )
        }

        val match = CALL_INTENT_REGEX.matchEntire(input)
        if (match != null) {
            val query = match.groupValues[1].trim()
            if (query.isNotEmpty()) {
                return LlmDecision.ToolCall(
                    toolName = "find_contact",
                    args = mapOf("query" to query)
                )
            }
        }

        return LlmDecision.Reply("I don't understand that yet.")
    }

    companion object {
        private val BARE_CALL_REGEX = Regex(
            "^(?:please\\s+)?(?:can\\s+you\\s+|could\\s+you\\s+|i\\s+want\\s+to\\s+)?(?:call|dial|phone|ring)(?:\\s+someone)?[.!?]*$",
            RegexOption.IGNORE_CASE
        )

        private val CALL_INTENT_REGEX = Regex(
            "^(?:please\\s+)?(?:can\\s+you\\s+|could\\s+you\\s+|i\\s+want\\s+to\\s+)?(?:call|dial|phone|ring)\\s+(.+?)[.!?]*$",
            RegexOption.IGNORE_CASE
        )
    }
}
