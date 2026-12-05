package com.saravana.assistant.contacts

data class PhoneNumber(
    val id: Long,
    val number: String,
    val label: String? = null
) {
    fun displayLabel(): String {
        val trimmedLabel = label?.trim().orEmpty()
        return if (trimmedLabel.isNotEmpty()) "$number ($trimmedLabel)" else number
    }
}

data class ContactMatch(
    val id: Long,
    val name: String,
    val score: Double
)

interface ContactRepository {
    fun search(query: String): List<ContactMatch>
    fun getPhoneNumbers(contactId: Long): List<PhoneNumber>
}
