package com.saravana.assistant.task

import com.saravana.assistant.tools.Candidate
import com.saravana.assistant.tools.FindContactTool
import com.saravana.assistant.tools.ToolResult

sealed class TaskState {
    data object Idle : TaskState()
    data class WaitingForAnswer(
        val goal: String,
        val candidates: List<Candidate>,
        val question: String
    ) : TaskState()
}

class TaskRunner(
    private val findContactTool: FindContactTool,
    private val answerResolver: AnswerResolver = AnswerResolver()
) {
    var state: TaskState = TaskState.Idle
        private set

    companion object {
        private val CALL_COMMAND_REGEX = Regex("^call\\s+(.+)$", RegexOption.IGNORE_CASE)
    }

    suspend fun handle(input: String): List<String> {
        val trimmed = input.trim()

        return when (val current = state) {
            is TaskState.Idle -> handleIdle(trimmed)
            is TaskState.WaitingForAnswer -> handleWaitingForAnswer(trimmed, current)
        }
    }

    private suspend fun handleIdle(input: String): List<String> {
        val match = CALL_COMMAND_REGEX.matchEntire(input)
            ?: return listOf("I don't understand that yet.")

        val query = match.groupValues[1].trim()
        if (query.isEmpty()) {
            return listOf("I don't understand that yet.")
        }

        return when (val result = findContactTool.run(mapOf("query" to query))) {
            is ToolResult.Ok -> {
                val id = result.data["id"]
                val name = result.data["name"]
                listOf("Would call $name ($id)")
            }
            is ToolResult.Ambiguous -> {
                state = TaskState.WaitingForAnswer(
                    goal = "call",
                    candidates = result.candidates,
                    question = result.question
                )
                listOf(result.question)
            }
            is ToolResult.NotFound -> {
                listOf("I can't find $query. Who should I call?")
            }
        }
    }

    private fun handleWaitingForAnswer(
        reply: String,
        current: TaskState.WaitingForAnswer
    ): List<String> {
        return when (val resolution = answerResolver.resolve(reply, current.candidates)) {
            is Resolution.Chosen -> {
                state = TaskState.Idle
                val candidate = resolution.candidate
                listOf("Would call ${candidate.label} (${candidate.id})")
            }
            is Resolution.Cancelled -> {
                state = TaskState.Idle
                listOf("Okay, cancelled.")
            }
            is Resolution.Unclear -> {
                listOf(current.question)
            }
        }
    }
}
