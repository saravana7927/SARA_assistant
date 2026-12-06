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
    fun getBiasingStrings(maxStrings: Int = DEFAULT_MAX_BIASING_STRINGS): List<String> = emptyList()

    companion object {
        const val DEFAULT_MAX_BIASING_STRINGS = 100
    }
}

internal fun buildBiasingStrings(
    displayNames: Iterable<String>,
    aliases: Iterable<String>,
    maxCount: Int
): List<String> {
    if (maxCount <= 0) return emptyList()
    val result = ArrayList<String>(minOf(maxCount, 64))
    val seenLower = HashSet<String>()

    fun tryAdd(raw: String) {
        if (result.size >= maxCount) return
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val key = trimmed.lowercase()
        if (seenLower.add(key)) {
            result.add(trimmed)
        }
    }

    aliases.forEach { tryAdd(it) }
    displayNames.forEach { tryAdd(it) }
    for (name in displayNames) {
        if (result.size >= maxCount) break
        name.split(BIASING_PART_SEPARATOR)
            .filter { it.length >= 2 }
            .forEach { tryAdd(it) }
    }

    return result
}

private val BIASING_PART_SEPARATOR = Regex("[^\\p{L}\\p{N}]+")
