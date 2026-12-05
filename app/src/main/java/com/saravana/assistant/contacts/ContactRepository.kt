package com.saravana.assistant.contacts

data class ContactMatch(
    val id: Long,
    val name: String,
    val score: Double
)

interface ContactRepository {
    fun search(query: String): List<ContactMatch>
}
