package com.saravana.assistant.task

import com.saravana.assistant.tools.Candidate
import com.saravana.assistant.tools.FindContactTool
import com.saravana.assistant.tools.PlaceCallTool
import com.saravana.assistant.tools.ToolResult

sealed class TaskState {
    data object Idle : TaskState()
    data class WaitingForAnswer(
        val goal: String,
        val candidates: List<Candidate>,
        val question: String,
        val contactId: Long? = null,
        val contactName: String? = null
    ) : TaskState()
}

class TaskRunner(
    private val findContactTool: FindContactTool,
    private val placeCallTool: PlaceCallTool,
    private val answerResolver: AnswerResolver = AnswerResolver(),
    private val ensureContactsPermission: (suspend () -> Boolean)? = null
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

        val hasPermission = ensureContactsPermission?.invoke() ?: true
        if (!hasPermission) {
            return listOf("Contacts permission is required to look up contacts. Please allow Contacts permission and try again.")
        }

        return when (val result = findContactTool.run(mapOf("query" to query))) {
            is ToolResult.Ok -> {
                val contactId = result.data["id"] as? Long
                    ?: return listOf("I can't find $query. Who should I call?")
                val contactName = result.data["name"] as? String ?: query
                placeCallForContact(contactId, contactName)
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

    private suspend fun handleWaitingForAnswer(
        reply: String,
        current: TaskState.WaitingForAnswer
    ): List<String> {
        return when (val resolution = answerResolver.resolve(reply, current.candidates)) {
            is Resolution.Chosen -> {
                val candidate = resolution.candidate
                if (current.goal == "call_number" && current.contactId != null) {
                    placeCallForContact(
                        contactId = current.contactId,
                        contactName = current.contactName ?: "contact",
                        numberId = candidate.id
                    )
                } else {
                    placeCallForContact(
                        contactId = candidate.id,
                        contactName = candidate.label
                    )
                }
            }
            is Resolution.Confirm -> {
                state = current.copy(
                    candidates = listOf(resolution.candidate),
                    question = resolution.question
                )
                listOf(resolution.question)
            }
            is Resolution.Cancelled -> {
                state = TaskState.Idle
                listOf("Okay, cancelled.")
            }
            is Resolution.Unclear -> {
                if (CALL_COMMAND_REGEX.matches(reply)) {
                    state = TaskState.Idle
                    handleIdle(reply)
                } else {
                    listOf(current.question)
                }
            }
        }
    }

    private suspend fun placeCallForContact(
        contactId: Long,
        contactName: String,
        numberId: Long? = null
    ): List<String> {
        val args = if (numberId != null) {
            mapOf("contactId" to contactId, "numberId" to numberId)
        } else {
            mapOf("contactId" to contactId)
        }

        return when (val result = placeCallTool.run(args)) {
            is ToolResult.Ok -> {
                state = TaskState.Idle
                val number = result.data["number"]
                listOf("Opening dialer for $contactName ($number).")
            }
            is ToolResult.Ambiguous -> {
                state = TaskState.WaitingForAnswer(
                    goal = "call_number",
                    candidates = result.candidates,
                    question = result.question,
                    contactId = contactId,
                    contactName = contactName
                )
                listOf(result.question)
            }
            is ToolResult.NotFound -> {
                state = TaskState.Idle
                listOf("No phone number found for $contactName.")
            }
        }
    }
}
