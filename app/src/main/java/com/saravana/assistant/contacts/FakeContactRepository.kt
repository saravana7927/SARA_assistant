package com.saravana.assistant.contacts

data class Contact(
    val id: Long,
    val name: String,
    val phoneNumbers: List<PhoneNumber> = emptyList()
)

class FakeContactRepository(
    private val contacts: List<Contact> = DEFAULT_CONTACTS,
    aliases: Map<String, List<Long>> = DEFAULT_ALIASES,
    private val aliasStore: AliasStore = InMemoryAliasStore(aliases)
) : ContactRepository {

    companion object {
        val DEFAULT_CONTACTS = listOf(
            Contact(
                id = 1L,
                name = "Arun (Brother)",
                phoneNumbers = listOf(PhoneNumber(101L, "+91 98765 43210", "Mobile"))
            ),
            Contact(
                id = 2L,
                name = "Karthik Anna",
                phoneNumbers = listOf(PhoneNumber(102L, "+91 98765 11111", "Mobile"))
            ),
            Contact(
                id = 3L,
                name = "John",
                phoneNumbers = listOf(PhoneNumber(103L, "+1 555 0101", "Mobile"))
            ),
            Contact(
                id = 4L,
                name = "John Doe",
                phoneNumbers = listOf(PhoneNumber(104L, "+1 555 0102", "Work"))
            )
        )

        val DEFAULT_ALIASES = mapOf(
            "brother" to listOf(1L, 2L)
        )
    }

    override fun search(query: String): List<ContactMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val aliasIds = aliasStore.getContactIds(trimmed).toSet()

        val matches = mutableListOf<ContactMatch>()
        for (contact in contacts) {
            val aliasScore = if (contact.id in aliasIds) 1.0 else 0.0
            val nameScore = scoreDisplayName(contact.name, trimmed)
            val score = maxOf(aliasScore, nameScore)

            if (score > 0.0) {
                matches.add(ContactMatch(contact.id, contact.name, score))
            }
        }

        return matches.sortedWith(
            compareByDescending<ContactMatch> { it.score }.thenBy { it.name.lowercase() }
        )
    }

    override fun getPhoneNumbers(contactId: Long): List<PhoneNumber> {
        return contacts.firstOrNull { it.id == contactId }?.phoneNumbers.orEmpty()
    }

    override fun getBiasingStrings(maxStrings: Int): List<String> {
        return buildBiasingStrings(
            displayNames = contacts.map { it.name },
            aliases = aliasStore.getAll().keys,
            maxCount = maxStrings
        )
    }
}
