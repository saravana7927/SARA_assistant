package com.saravana.assistant.tools

import com.saravana.assistant.contacts.FakeContactRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FindContactToolTest {

    private lateinit var tool: FindContactTool

    @Before
    fun setUp() {
        val repository = FakeContactRepository()
        tool = FindContactTool(repository)
    }

    @Test
    fun `no match returns NotFound`() = runBlocking {
        val result = tool.run(mapOf("query" to "NonExistentPerson"))
        assertTrue("Expected NotFound, got $result", result is ToolResult.NotFound)
    }

    @Test
    fun `one match returns Ok with contact id and name`() = runBlocking {
        val result = tool.run(mapOf("query" to "Karthik Anna"))
        assertTrue("Expected Ok, got $result", result is ToolResult.Ok)
        val ok = result as ToolResult.Ok
        assertEquals(2L, ok.data["id"])
        assertEquals("Karthik Anna", ok.data["name"])
    }

    @Test
    fun `two brothers must be Ambiguous with candidates and question`() = runBlocking {
        val result = tool.run(mapOf("query" to "brother"))
        assertTrue("Expected Ambiguous, got $result", result is ToolResult.Ambiguous)
        val ambiguous = result as ToolResult.Ambiguous
        assertEquals(2, ambiguous.candidates.size)
        assertEquals(listOf(1L, 2L), ambiguous.candidates.map { it.id })
        assertEquals("Which one: Arun (Brother) or Karthik Anna?", ambiguous.question)
    }

    @Test
    fun `exact-name match beats a partial one`() = runBlocking {
        val result = tool.run(mapOf("query" to "John"))
        assertTrue("Expected Ok, got $result", result is ToolResult.Ok)
        val ok = result as ToolResult.Ok
        assertEquals(3L, ok.data["id"])
        assertEquals("John", ok.data["name"])
    }
}
