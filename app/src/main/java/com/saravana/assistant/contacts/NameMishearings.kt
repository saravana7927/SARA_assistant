package com.saravana.assistant.contacts

/**
 * Small, explicit table of common speech-to-text mishearings (e.g. en-IN / Indian names).
 * Used only for low-confidence suggestions ("Did you say X?"), never for auto-picking.
 */
internal object NameMishearings {

    private val EQUIVALENT_FORMS: Map<String, Set<String>> = mapOf(
        "arun" to setOf("a run", "varun", "harun"),
        "varun" to setOf("arun", "barun"),
        "karthik" to setOf("kartik", "car thick", "karthick", "kartick"),
        "kartik" to setOf("karthik", "car thick", "karthick"),
        "priya" to setOf("pre ya", "pria"),
        "saravana" to setOf("sarah vana", "sarvana", "sharavana")
    )

    fun isKnownMishearing(targetWord: String, query: String): Boolean {
        val normTarget = normalize(targetWord)
        val normQuery = normalize(query)
        if (normTarget.isEmpty() || normQuery.isEmpty() || normTarget == normQuery) return false

        val compactQuery = normQuery.replace(" ", "")
        val forms = EQUIVALENT_FORMS[normTarget] ?: return false
        return normQuery in forms || compactQuery in forms
    }

    private fun normalize(text: String): String {
        return text.trim().lowercase().replace(Regex("\\s+"), " ")
    }
}
