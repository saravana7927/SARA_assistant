package com.saravana.assistant.contacts

data class Contact(
    val id: Long,
    val name: String
)

class FakeContactRepository(
    private val contacts: List<Contact> = DEFAULT_CONTACTS,
    private val aliases: Map<String, List<Long>> = DEFAULT_ALIASES
) : ContactRepository {

    companion object {
        val DEFAULT_CONTACTS = listOf(
            Contact(1L, "Arun (Brother)"),
            Contact(2L, "Karthik Anna"),
            Contact(3L, "John"),
            Contact(4L, "John Doe")
        )

        val DEFAULT_ALIASES = mapOf(
            "brother" to listOf(1L, 2L)
        )
    }

    override fun search(query: String): List<ContactMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val lowerQuery = trimmed.lowercase()
        val aliasIds = aliases[lowerQuery].orEmpty()

        val matches = mutableListOf<ContactMatch>()
        for (contact in contacts) {
            val lowerName = contact.name.lowercase()
            val isAlias = contact.id in aliasIds

            val score = when {
                isAlias -> 1.0
                lowerName == lowerQuery -> 1.0
                lowerName.split(" ", "(", ")", "-", "_").any { it.equals(lowerQuery, ignoreCase = true) } -> 0.7
                lowerName.startsWith(lowerQuery) -> 0.7
                lowerName.contains(lowerQuery) -> 0.4
                else -> 0.0
            }

            if (score > 0.0) {
                matches.add(ContactMatch(contact.id, contact.name, score))
            }
        }

        return matches.sortedByDescending { it.score }
    }
}
