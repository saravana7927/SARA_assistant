package com.saravana.assistant.task

import com.saravana.assistant.llm.FakeLlmClient
import com.saravana.assistant.llm.LlmClient
import com.saravana.assistant.llm.LlmDecision
import com.saravana.assistant.tools.AskUserTool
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
    private val ensureContactsPermission: (suspend () -> Boolean)? = null,
    private val askUserTool: AskUserTool = AskUserTool(),
    private val llmClient: LlmClient = FakeLlmClient()
) {
    var state: TaskState = TaskState.Idle
        private set

    private val availableTools = listOf(
        findContactTool.name,
        placeCallTool.name,
        askUserTool.name
    )

    suspend fun handle(input: String): List<String> {
        val trimmed = input.trim()

        return when (val current = state) {
            is TaskState.Idle -> handleIdle(trimmed)
            is TaskState.WaitingForAnswer -> handleWaitingForAnswer(trimmed, current)
        }
    }

    private suspend fun handleIdle(input: String): List<String> {
        if (input.isEmpty()) {
            return listOf("I don't understand that yet.")
        }

        val decision = llmClient.decide(input, availableTools)
        return executeDecision(decision)
    }

    private suspend fun executeDecision(decision: LlmDecision): List<String> {
        return when (decision) {
            is LlmDecision.Reply -> {
                listOf(decision.text.trim().ifEmpty { "I don't understand that yet." })
            }
            is LlmDecision.ToolCall -> when (decision.toolName) {
                findContactTool.name -> handleFindContact(decision.args)
                placeCallTool.name -> handleDirectPlaceCall(decision.args)
                askUserTool.name -> handleAskUser(decision.args)
                else -> listOf("I don't understand that yet.")
            }
        }
    }

    private suspend fun handleFindContact(args: Map<String, Any?>): List<String> {
        val query = ((args["query"] ?: args["name"]) as? String)?.trim().orEmpty()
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

    private suspend fun handleDirectPlaceCall(args: Map<String, Any?>): List<String> {
        val hasPermission = ensureContactsPermission?.invoke() ?: true
        if (!hasPermission) {
            return listOf("Contacts permission is required to look up contacts. Please allow Contacts permission and try again.")
        }

        val contactId = (args["contactId"] ?: args["id"]) as? Long
        val numberId = args["numberId"] as? Long
        val result = placeCallTool.run(args)
        return when (result) {
            is ToolResult.Ok -> {
                state = TaskState.Idle
                val number = result.data["number"]
                listOf("Opening dialer ($number).")
            }
            is ToolResult.Ambiguous -> {
                state = TaskState.WaitingForAnswer(
                    goal = "call_number",
                    candidates = result.candidates,
                    question = result.question,
                    contactId = contactId,
                    contactName = args["contactName"] as? String
                )
                listOf(result.question)
            }
            is ToolResult.NotFound -> {
                state = TaskState.Idle
                if (contactId == null || (args.containsKey("numberId") && numberId == null)) {
                    listOf("I need a resolved contact before placing a call. Who should I call?")
                } else {
                    listOf("No phone number found for that contact.")
                }
            }
        }
    }

    private suspend fun handleAskUser(args: Map<String, Any?>): List<String> {
        return when (val result = askUserTool.run(args)) {
            is ToolResult.Ok -> {
                val question = result.data["question"] as? String
                    ?: return listOf("I don't understand that yet.")
                @Suppress("UNCHECKED_CAST")
                val candidates = (result.data["candidates"] as? List<Candidate>).orEmpty()
                state = TaskState.WaitingForAnswer(
                    goal = "ask_user",
                    candidates = candidates,
                    question = question
                )
                listOf(question)
            }
            is ToolResult.Ambiguous,
            is ToolResult.NotFound -> listOf("I don't understand that yet.")
        }
    }

    private suspend fun handleWaitingForAnswer(
        reply: String,
        current: TaskState.WaitingForAnswer
    ): List<String> {
        if (current.goal == "ask_user" && current.candidates.isEmpty()) {
            if (answerResolver.resolve(reply, emptyList()) is Resolution.Cancelled) {
                state = TaskState.Idle
                return listOf("Okay, cancelled.")
            }
            if (reply.isEmpty()) {
                return listOf(current.question)
            }
            state = TaskState.Idle
            val nextDecision = llmClient.decide(reply, availableTools)
            return if (nextDecision is LlmDecision.ToolCall) {
                executeDecision(nextDecision)
            } else {
                handleFindContact(mapOf("query" to reply))
            }
        }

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
                val newDecision = llmClient.decide(reply, availableTools)
                if (newDecision is LlmDecision.ToolCall && newDecision.toolName == findContactTool.name) {
                    state = TaskState.Idle
                    executeDecision(newDecision)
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
