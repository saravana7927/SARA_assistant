package com.saravana.assistant.tools

import com.saravana.assistant.contacts.ContactRepository

class FindContactTool(
    private val contactRepository: ContactRepository
) : Tool {

    override val name: String = "find_contact"

    override suspend fun run(args: Map<String, Any?>): ToolResult {
        val query = (args["query"] ?: args["name"]) as? String
        if (query.isNullOrBlank()) {
            return ToolResult.NotFound("Query is missing or empty")
        }

        val matches = contactRepository.search(query)
        if (matches.isEmpty()) {
            return ToolResult.NotFound("No contact found for '$query'")
        }

        val topScore = matches.first().score
        // Consider matches with score close to the top score as plausible matches.
        // A lower-scoring partial match (e.g. 0.7) will not compete with an exact match (1.0).
        val plausibleMatches = matches.filter { it.score >= topScore - 0.05 && it.score >= 0.5 }

        return when {
            plausibleMatches.isEmpty() -> {
                ToolResult.NotFound("No confident match found for '$query'")
            }
            plausibleMatches.size == 1 -> {
                val match = plausibleMatches.first()
                if (match.score >= MIN_CONFIDENT_SCORE) {
                    ToolResult.Ok(
                        mapOf(
                            "id" to match.id,
                            "name" to match.name
                        )
                    )
                } else {
                    val candidate = Candidate(id = match.id, label = match.name)
                    ToolResult.Ambiguous(
                        candidates = listOf(candidate),
                        question = formatQuestion(listOf(candidate))
                    )
                }
            }
            else -> {
                val candidates = plausibleMatches.map { Candidate(id = it.id, label = it.name) }
                val question = formatQuestion(candidates)
                ToolResult.Ambiguous(candidates = candidates, question = question)
            }
        }
    }

    private fun formatQuestion(candidates: List<Candidate>): String {
        return when (candidates.size) {
            0 -> "Which contact did you mean?"
            1 -> "Did you say ${candidates[0].label}?"
            2 -> "Which one: ${candidates[0].label} or ${candidates[1].label}?"
            else -> {
                val prefix = candidates.dropLast(1).joinToString(", ") { it.label }
                "Which one: $prefix or ${candidates.last().label}?"
            }
        }
    }

    companion object {
        // Exact (1.0), alias (1.0), prefix (0.85), word-start (0.75) are confident;
        // substring-contains (0.60) and phonetic/fuzzy (0.50..0.54) require confirmation.
        private const val MIN_CONFIDENT_SCORE = 0.75
    }
}
