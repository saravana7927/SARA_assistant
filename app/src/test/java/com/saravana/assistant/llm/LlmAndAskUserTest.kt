package com.saravana.assistant.llm

import com.saravana.assistant.contacts.Contact
import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.contacts.PhoneNumber
import com.saravana.assistant.task.TaskRunner
import com.saravana.assistant.task.TaskState
import com.saravana.assistant.tools.AskUserTool
import com.saravana.assistant.tools.Candidate
import com.saravana.assistant.tools.Dialer
import com.saravana.assistant.tools.FindContactTool
import com.saravana.assistant.tools.PlaceCallTool
import com.saravana.assistant.tools.ToolResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmAndAskUserTest {

    private class FakeDialer : Dialer {
        val dialedNumbers = mutableListOf<String>()
        override fun dial(phoneNumber: String) {
            dialedNumbers.add(phoneNumber)
        }
    }

    @Test
    fun `AskUserTool returns Ok for valid question and NotFound for blank`() = runBlocking {
        val tool = AskUserTool()
        val ok = tool.run(
            mapOf(
                "question" to "Who should I call?",
                "candidates" to listOf(Candidate(1L, "Arun"))
            )
        )
        assertTrue(ok is ToolResult.Ok)
        assertEquals("Who should I call?", (ok as ToolResult.Ok).data["question"])

        val missing = tool.run(mapOf("question" to "   "))
        assertTrue(missing is ToolResult.NotFound)
    }

    @Test
    fun `FakeLlmClient parses natural language call intents and bare call`() = runBlocking {
        val llm = FakeLlmClient()
        val tools = listOf("find_contact", "place_call", "ask_user")

        assertEquals(
            LlmDecision.ToolCall("find_contact", mapOf("query" to "Karthik Anna")),
            llm.decide("Please call Karthik Anna!", tools)
        )
        assertEquals(
            LlmDecision.ToolCall("find_contact", mapOf("query" to "brother")),
            llm.decide("can you dial brother?", tools)
        )
        assertEquals(
            LlmDecision.ToolCall("ask_user", mapOf("question" to "Who should I call?")),
            llm.decide("call", tools)
        )
    }

    @Test
    fun `bare call uses ask_user tool and resolves on next turn`() = runBlocking {
        val repo = FakeContactRepository()
        val dialer = FakeDialer()
        val runner = TaskRunner(
            findContactTool = FindContactTool(repo),
            placeCallTool = PlaceCallTool(repo, dialer),
            llmClient = FakeLlmClient()
        )

        val ask = runner.handle("call")
        assertEquals(listOf("Who should I call?"), ask)
        assertTrue(runner.state is TaskState.WaitingForAnswer)
        assertTrue(dialer.dialedNumbers.isEmpty())

        val done = runner.handle("Karthik Anna")
        assertEquals(listOf("Opening dialer for Karthik Anna (+91 98765 11111)."), done)
        assertEquals(listOf("+91 98765 11111"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `scripted LLM trying place_call with raw name is rejected in code`() = runBlocking {
        val repo = FakeContactRepository()
        val dialer = FakeDialer()
        val llm = FakeLlmClient().apply {
            enqueue(LlmDecision.ToolCall("place_call", mapOf("name" to "Arun")))
        }
        val runner = TaskRunner(
            findContactTool = FindContactTool(repo),
            placeCallTool = PlaceCallTool(repo, dialer),
            llmClient = llm
        )

        val reply = runner.handle("call Arun")
        assertEquals(listOf("I need a resolved contact before placing a call. Who should I call?"), reply)
        assertTrue(dialer.dialedNumbers.isEmpty())
        assertEquals(TaskState.Idle, runner.state)
    }

    @Test
    fun `scripted LLM calling place_call with Long id still enforces number ambiguity in code`() = runBlocking {
        val contacts = listOf(
            Contact(
                id = 5L,
                name = "Priya",
                phoneNumbers = listOf(
                    PhoneNumber(501L, "+91 90000 11111", "Mobile"),
                    PhoneNumber(502L, "+91 90000 22222", "Work")
                )
            )
        )
        val repo = FakeContactRepository(contacts = contacts, aliases = emptyMap())
        val dialer = FakeDialer()
        val llm = FakeLlmClient().apply {
            enqueue(LlmDecision.ToolCall("place_call", mapOf("contactId" to 5L, "contactName" to "Priya")))
        }
        val runner = TaskRunner(
            findContactTool = FindContactTool(repo),
            placeCallTool = PlaceCallTool(repo, dialer),
            llmClient = llm
        )

        val ask = runner.handle("call Priya")
        assertEquals(
            listOf("Which number: +91 90000 11111 (Mobile) or +91 90000 22222 (Work)?"),
            ask
        )
        assertTrue(runner.state is TaskState.WaitingForAnswer)
        assertTrue(dialer.dialedNumbers.isEmpty())

        val done = runner.handle("Work")
        assertEquals(listOf("Opening dialer for Priya (+91 90000 22222)."), done)
        assertEquals(listOf("+91 90000 22222"), dialer.dialedNumbers)
        assertEquals(TaskState.Idle, runner.state)
    }
}
