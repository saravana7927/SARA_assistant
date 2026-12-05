package com.saravana.assistant.contacts

/**
 * Scores how well [displayName] matches [query], preserving the strict ordering:
 * exact (1.0) > prefix (0.85) > word-start (0.75) > contains (0.55) > no match (0.0).
 */
internal fun scoreDisplayName(displayName: String, query: String): Double {
    val normalizedQuery = query.trim().lowercase()
    val normalizedName = displayName.trim().lowercase()
    if (normalizedQuery.isEmpty() || normalizedName.isEmpty()) return 0.0

    return when {
        normalizedName == normalizedQuery -> 1.0
        normalizedName.startsWith(normalizedQuery) -> 0.85
        normalizedName.split(WORD_SEPARATOR_REGEX)
            .any { word -> word.isNotEmpty() && word.startsWith(normalizedQuery) } -> 0.75
        normalizedName.contains(normalizedQuery) -> 0.55
        else -> 0.0
    }
}

private val WORD_SEPARATOR_REGEX = Regex("[^\\p{L}\\p{N}]+")
