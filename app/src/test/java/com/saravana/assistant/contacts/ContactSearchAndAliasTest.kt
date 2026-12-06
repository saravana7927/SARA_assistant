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

    @Test
    fun `phonetic and fuzzy matching resolves misheard speech-to-text names`() {
        val contacts = listOf(
            Contact(1L, "Arun (Brother)"),
            Contact(2L, "Karthik Anna"),
            Contact(3L, "Priya"),
            Contact(4L, "Saravana")
        )
        val repo = FakeContactRepository(contacts = contacts, aliases = emptyMap())

        assertEquals(listOf(2L), repo.search("car thick").map { it.id })
        assertEquals(listOf(1L), repo.search("a run").map { it.id })
        assertEquals(listOf(3L), repo.search("pre ya").map { it.id })
        assertEquals(listOf(4L), repo.search("sarah vana").map { it.id })
        assertTrue(repo.search("banana").isEmpty())
        assertTrue(repo.search("zzz").isEmpty())
    }

    @Test
    fun `literal match strictly beats phonetic match`() {
        val exact = scoreDisplayName("Ann", "ann")
        val prefix = scoreDisplayName("Annalakshmi", "ann")
        val wordStart = scoreDisplayName("Karthik Anna", "ann")
        val contains = scoreDisplayName("Kannan", "ann")
        val phonetic = scoreDisplayName("Karthik Anna", "car thick")

        assertTrue(exact > prefix)
        assertTrue(prefix > wordStart)
        assertTrue(wordStart > contains)
        assertTrue(contains > phonetic)
        assertTrue(phonetic >= 0.50)
    }

    @Test
    fun `Arun and Varun and Karthik and Kartik score as phonetic or low-confidence matches`() {
        val arunVsVarun = scoreDisplayName("Arun", "Varun")
        val karthikVsKartik = scoreDisplayName("Karthik", "Kartik")

        assertTrue("Expected Arun vs Varun phonetic score in 0.50..0.54, got $arunVsVarun", arunVsVarun in 0.50..0.55)
        assertTrue("Expected Karthik vs Kartik phonetic score in 0.50..0.54, got $karthikVsKartik", karthikVsKartik in 0.50..0.55)
        assertEquals(0.0, scoreDisplayName("John", "Kohn"), 0.0)
    }

    @Test
    fun `biasing strings include aliases, display names, and name parts, deduplicated and capped`() {
        val repo = FakeContactRepository(
            contacts = listOf(
                Contact(1L, "Arun (Brother)"),
                Contact(2L, "Karthik Anna"),
                Contact(3L, "Varun")
            ),
            aliases = mapOf("brother" to listOf(1L, 2L), "mom" to listOf(3L))
        )

        val allBiasing = repo.getBiasingStrings(maxStrings = 20)
        assertTrue("brother" in allBiasing)
        assertTrue("mom" in allBiasing)
        assertTrue("Arun (Brother)" in allBiasing)
        assertTrue("Karthik Anna" in allBiasing)
        assertTrue("Varun" in allBiasing)
        assertTrue("Arun" in allBiasing)
        assertTrue("Karthik" in allBiasing)
        assertTrue("Anna" in allBiasing)
        assertEquals(allBiasing.map { it.lowercase() }.distinct().size, allBiasing.size)

        val capped = repo.getBiasingStrings(maxStrings = 4)
        assertEquals(4, capped.size)
    }
}
