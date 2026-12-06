package com.saravana.assistant.task

import com.saravana.assistant.tools.Candidate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AnswerResolverTest {

    private lateinit var resolver: AnswerResolver
    private val brothers = listOf(
        Candidate(1L, "Arun (Brother)"),
        Candidate(2L, "Karthik Anna")
    )

    @Before
    fun setUp() {
        resolver = AnswerResolver()
    }

    @Test
    fun `numeric positions pick matching candidate`() {
        assertEquals(Resolution.Chosen(brothers[0]), resolver.resolve("1", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("2", brothers))
    }

    @Test
    fun `ordinal words pick matching candidate`() {
        assertEquals(Resolution.Chosen(brothers[0]), resolver.resolve("first", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("second", brothers))
        assertEquals(Resolution.Chosen(brothers[0]), resolver.resolve("one", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("two", brothers))
    }

    @Test
    fun `spoken selection phrases pick matching candidate`() {
        assertEquals(Resolution.Chosen(brothers[0]), resolver.resolve("select first", brothers))
        assertEquals(Resolution.Chosen(brothers[0]), resolver.resolve("select the first one", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("choose number 2", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("pick second contact", brothers))
        assertEquals(Resolution.Chosen(brothers[0]), resolver.resolve("call the first one", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("select Karthik", brothers))
    }

    @Test
    fun `out of range position is Unclear`() {
        assertEquals(Resolution.Unclear, resolver.resolve("3", brothers))
        assertEquals(Resolution.Unclear, resolver.resolve("0", brothers))
        assertEquals(Resolution.Unclear, resolver.resolve("third", brothers))
    }

    @Test
    fun `full name or unique part picks matching candidate`() {
        assertEquals(Resolution.Chosen(brothers[0]), resolver.resolve("Arun", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("karthik", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("Karthik Anna", brothers))
        assertEquals(Resolution.Chosen(brothers[1]), resolver.resolve("anna", brothers))
    }

    @Test
    fun `cancel phrases return Cancelled`() {
        assertEquals(Resolution.Cancelled, resolver.resolve("cancel", brothers))
        assertEquals(Resolution.Cancelled, resolver.resolve("Never mind", brothers))
        assertEquals(Resolution.Cancelled, resolver.resolve("neither", brothers))
    }

    @Test
    fun `unknown or blank reply returns Unclear`() {
        assertEquals(Resolution.Unclear, resolver.resolve("banana", brothers))
        assertEquals(Resolution.Unclear, resolver.resolve("", brothers))
        assertEquals(Resolution.Unclear, resolver.resolve("   ", brothers))
    }

    @Test
    fun `reply matching multiple candidates returns Unclear`() {
        val johns = listOf(
            Candidate(10L, "John Smith"),
            Candidate(11L, "John Doe")
        )
        assertEquals(Resolution.Unclear, resolver.resolve("John", johns))
    }

    @Test
    fun `exact full label match beats partial match when unique`() {
        val johns = listOf(
            Candidate(3L, "John"),
            Candidate(4L, "John Doe")
        )
        assertEquals(Resolution.Chosen(johns[0]), resolver.resolve("John", johns))
    }

    @Test
    fun `phonetic mishearings ask Did you say instead of auto-picking and stay Unclear when ambiguous`() {
        assertEquals(
            Resolution.Confirm(brothers[1], "Did you say Karthik Anna?"),
            resolver.resolve("car thick", brothers)
        )
        assertEquals(
            Resolution.Confirm(brothers[0], "Did you say Arun (Brother)?"),
            resolver.resolve("a run", brothers)
        )

        val similarBrothers = listOf(
            Candidate(1L, "Karthik"),
            Candidate(2L, "Kartik")
        )
        assertEquals(Resolution.Unclear, resolver.resolve("car thick", similarBrothers))
        assertEquals(Resolution.Chosen(similarBrothers[0]), resolver.resolve("Karthik", similarBrothers))
        assertEquals(Resolution.Chosen(similarBrothers[1]), resolver.resolve("Kartik", similarBrothers))
    }

    @Test
    fun `single confirmation candidate accepts yes and no and rejects different name`() {
        val singleArun = listOf(Candidate(1L, "Arun"))

        assertEquals(Resolution.Chosen(singleArun[0]), resolver.resolve("yes", singleArun))
        assertEquals(Resolution.Chosen(singleArun[0]), resolver.resolve("yeah", singleArun))
        assertEquals(Resolution.Chosen(singleArun[0]), resolver.resolve("Arun", singleArun))
        assertEquals(Resolution.Cancelled, resolver.resolve("no", singleArun))
        assertEquals(Resolution.Cancelled, resolver.resolve("nope", singleArun))
        assertEquals(Resolution.Unclear, resolver.resolve("Varun", singleArun))
    }

    @Test
    fun `Arun vs Varun disambiguation stays Unclear on ambiguous phonetic reply`() {
        val arunAndVarun = listOf(
            Candidate(1L, "Arun"),
            Candidate(2L, "Varun")
        )
        assertEquals(Resolution.Chosen(arunAndVarun[0]), resolver.resolve("Arun", arunAndVarun))
        assertEquals(Resolution.Chosen(arunAndVarun[1]), resolver.resolve("Varun", arunAndVarun))
        assertEquals(Resolution.Unclear, resolver.resolve("a run", arunAndVarun))
    }
}
