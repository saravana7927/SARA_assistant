package com.saravana.assistant.tools

import com.saravana.assistant.contacts.Contact
import com.saravana.assistant.contacts.FakeContactRepository
import com.saravana.assistant.contacts.PhoneNumber
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceCallToolTest {

    private class FakeDialer : Dialer {
        val dialedNumbers = mutableListOf<String>()
        override fun dial(phoneNumber: String) {
            dialedNumbers.add(phoneNumber)
        }
    }

    private val testContacts = listOf(
        Contact(
            id = 1L,
            name = "Arun",
            phoneNumbers = listOf(PhoneNumber(101L, "+91 98765 43210", "Mobile"))
        ),
        Contact(
            id = 2L,
            name = "Priya",
            phoneNumbers = listOf(
                PhoneNumber(201L, "+91 90000 11111", "Mobile"),
                PhoneNumber(202L, "+91 90000 22222", "Work")
            )
        ),
        Contact(
            id = 3L,
            name = "Empty Contact",
            phoneNumbers = emptyList()
        )
    )

    @Test
    fun `single number dials and returns Ok`() = runBlocking {
        val dialer = FakeDialer()
        val tool = PlaceCallTool(FakeContactRepository(contacts = testContacts), dialer)

        val result = tool.run(mapOf("contactId" to 1L))

        assertTrue("Expected Ok, got $result", result is ToolResult.Ok)
        val ok = result as ToolResult.Ok
        assertEquals(1L, ok.data["contactId"])
        assertEquals("+91 98765 43210", ok.data["number"])
        assertEquals(listOf("+91 98765 43210"), dialer.dialedNumbers)
    }

    @Test
    fun `multiple numbers returns Ambiguous with candidates and does not dial`() = runBlocking {
        val dialer = FakeDialer()
        val tool = PlaceCallTool(FakeContactRepository(contacts = testContacts), dialer)

        val result = tool.run(mapOf("contactId" to 2L))

        assertTrue("Expected Ambiguous, got $result", result is ToolResult.Ambiguous)
        val ambiguous = result as ToolResult.Ambiguous
        assertEquals(2, ambiguous.candidates.size)
        assertEquals(listOf(201L, 202L), ambiguous.candidates.map { it.id })
        assertEquals(
            listOf("+91 90000 11111 (Mobile)", "+91 90000 22222 (Work)"),
            ambiguous.candidates.map { it.label }
        )
        assertTrue(dialer.dialedNumbers.isEmpty())
    }

    @Test
    fun `multiple numbers resolved with numberId dials chosen number`() = runBlocking {
        val dialer = FakeDialer()
        val tool = PlaceCallTool(FakeContactRepository(contacts = testContacts), dialer)

        val result = tool.run(mapOf("contactId" to 2L, "numberId" to 202L))

        assertTrue("Expected Ok, got $result", result is ToolResult.Ok)
        assertEquals(listOf("+91 90000 22222"), dialer.dialedNumbers)
    }

    @Test
    fun `no number returns NotFound and does not dial`() = runBlocking {
        val dialer = FakeDialer()
        val tool = PlaceCallTool(FakeContactRepository(contacts = testContacts), dialer)

        val result = tool.run(mapOf("contactId" to 3L))

        assertTrue("Expected NotFound, got $result", result is ToolResult.NotFound)
        assertTrue(dialer.dialedNumbers.isEmpty())
    }

    @Test
    fun `rejects non-Long id and raw name without dialing`() = runBlocking {
        val dialer = FakeDialer()
        val tool = PlaceCallTool(FakeContactRepository(contacts = testContacts), dialer)

        val stringIdResult = tool.run(mapOf("contactId" to "1"))
        val intIdResult = tool.run(mapOf("contactId" to 1))
        val nameOnlyResult = tool.run(mapOf("name" to "Arun"))
        val nonLongNumberIdResult = tool.run(mapOf("contactId" to 2L, "numberId" to "201"))

        assertTrue(stringIdResult is ToolResult.NotFound)
        assertTrue(intIdResult is ToolResult.NotFound)
        assertTrue(nameOnlyResult is ToolResult.NotFound)
        assertTrue(nonLongNumberIdResult is ToolResult.NotFound)
        assertTrue(dialer.dialedNumbers.isEmpty())
    }
}
