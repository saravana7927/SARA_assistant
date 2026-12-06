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

    @Test
    fun `low-confidence phonetic match Karthik vs Kartik returns Ambiguous Did you say`() = runBlocking {
        val repo = FakeContactRepository(
            contacts = listOf(com.saravana.assistant.contacts.Contact(1L, "Karthik")),
            aliases = emptyMap()
        )
        val result = FindContactTool(repo).run(mapOf("query" to "Kartik"))

        assertTrue("Expected Ambiguous, got $result", result is ToolResult.Ambiguous)
        val ambiguous = result as ToolResult.Ambiguous
        assertEquals(listOf(1L), ambiguous.candidates.map { it.id })
        assertEquals("Did you say Karthik?", ambiguous.question)
    }

    @Test
    fun `low-confidence Arun vs Varun returns Ambiguous Did you say and never auto-dials`() = runBlocking {
        val repoOnlyArun = FakeContactRepository(
            contacts = listOf(com.saravana.assistant.contacts.Contact(1L, "Arun")),
            aliases = emptyMap()
        )
        val varunForArun = FindContactTool(repoOnlyArun).run(mapOf("query" to "Varun"))
        assertTrue("Expected Ambiguous, got $varunForArun", varunForArun is ToolResult.Ambiguous)
        assertEquals("Did you say Arun?", (varunForArun as ToolResult.Ambiguous).question)

        val repoOnlyVarun = FakeContactRepository(
            contacts = listOf(com.saravana.assistant.contacts.Contact(2L, "Varun")),
            aliases = emptyMap()
        )
        val arunForVarun = FindContactTool(repoOnlyVarun).run(mapOf("query" to "Arun"))
        assertTrue("Expected Ambiguous, got $arunForVarun", arunForVarun is ToolResult.Ambiguous)
        assertEquals("Did you say Varun?", (arunForVarun as ToolResult.Ambiguous).question)
    }

    @Test
    fun `exact match Arun wins over Varun when both exist`() = runBlocking {
        val repoBoth = FakeContactRepository(
            contacts = listOf(
                com.saravana.assistant.contacts.Contact(1L, "Arun"),
                com.saravana.assistant.contacts.Contact(2L, "Varun")
            ),
            aliases = emptyMap()
        )
        val arunResult = FindContactTool(repoBoth).run(mapOf("query" to "Arun"))
        assertTrue(arunResult is ToolResult.Ok)
        assertEquals(1L, (arunResult as ToolResult.Ok).data["id"])

        val kartikBoth = FakeContactRepository(
            contacts = listOf(
                com.saravana.assistant.contacts.Contact(3L, "Karthik"),
                com.saravana.assistant.contacts.Contact(4L, "Kartik")
            ),
            aliases = emptyMap()
        )
        val kartikResult = FindContactTool(kartikBoth).run(mapOf("query" to "Kartik"))
        assertTrue(kartikResult is ToolResult.Ok)
        assertEquals(4L, (kartikResult as ToolResult.Ok).data["id"])
    }
}
