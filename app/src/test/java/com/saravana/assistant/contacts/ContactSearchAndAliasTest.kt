package com.saravana.assistant.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSearchAndAliasTest {

    @Test
    fun `scoring orders exact greater than prefix greater than word-start greater than contains`() {
        val exact = scoreDisplayName("Ann", "ann")
        val prefix = scoreDisplayName("Annalakshmi", "ann")
        val wordStart = scoreDisplayName("Karthik Anna", "ann")
        val contains = scoreDisplayName("Kannan", "ann")
        val none = scoreDisplayName("Bob", "ann")

        assertTrue(exact > prefix)
        assertTrue(prefix > wordStart)
        assertTrue(wordStart > contains)
        assertEquals(0.0, none, 0.0)
    }

    @Test
    fun `search is case-insensitive and returns all plausible matches`() {
        val contacts = listOf(
            Contact(1L, "Alice Smith"),
            Contact(2L, "Alicia Jones"),
            Contact(3L, "Bob Ali")
        )
        val repo = FakeContactRepository(contacts = contacts, aliases = emptyMap())

        val results = repo.search("ALI")

        assertEquals(listOf(1L, 2L, 3L), results.map { it.id })
        assertTrue(results[0].score == results[1].score) // both prefix
        assertTrue(results[1].score > results[2].score) // prefix > word-start
    }

    @Test
    fun `alias store maps alias to contacts without auto-learning on search`() {
        val aliasStore = InMemoryAliasStore()
        aliasStore.setAlias("brother", listOf(10L, 20L))

        val contacts = listOf(
            Contact(10L, "Arun"),
            Contact(20L, "Karthik"),
            Contact(30L, "Priya")
        )
        val repo = FakeContactRepository(contacts = contacts, aliasStore = aliasStore)

        val brotherMatches = repo.search("Brother")
        assertEquals(listOf(10L, 20L), brotherMatches.map { it.id })

        // Searching an unknown alias should not auto-learn anything
        val unknownMatches = repo.search("mom")
        assertTrue(unknownMatches.isEmpty())
        assertTrue(aliasStore.getContactIds("mom").isEmpty())
    }
}
