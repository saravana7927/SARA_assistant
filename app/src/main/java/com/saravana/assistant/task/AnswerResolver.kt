package com.saravana.assistant.task

import com.saravana.assistant.tools.Candidate

sealed class Resolution {
    data class Chosen(val candidate: Candidate) : Resolution()
    data object Cancelled : Resolution()
    data object Unclear : Resolution()
}

class AnswerResolver {

    companion object {
        private val CANCEL_PHRASES = setOf(
            "cancel",
            "never mind",
            "nevermind",
            "neither"
        )

        private val ORDINAL_WORDS = mapOf(
            "first" to 0,
            "1st" to 0,
            "the first" to 0,
            "first one" to 0,
            "1st one" to 0,
            "second" to 1,
            "2nd" to 1,
            "the second" to 1,
            "second one" to 1,
            "2nd one" to 1,
            "third" to 2,
            "3rd" to 2,
            "the third" to 2,
            "third one" to 2,
            "3rd one" to 2,
            "fourth" to 3,
            "4th" to 3,
            "fifth" to 4,
            "5th" to 4
        )
    }

    fun resolve(reply: String, candidates: List<Candidate>): Resolution {
        val normalized = reply.trim().trimEnd('.', '!', '?').trim().lowercase()
        if (normalized.isEmpty()) return Resolution.Unclear

        if (normalized in CANCEL_PHRASES) {
            return Resolution.Cancelled
        }

        if (candidates.isEmpty()) return Resolution.Unclear

        // Positional resolution ("1", "2", "first", "second", etc.)
        val numericPosition = normalized.toIntOrNull()
        if (numericPosition != null) {
            val index = numericPosition - 1
            return if (index in candidates.indices) {
                Resolution.Chosen(candidates[index])
            } else {
                Resolution.Unclear
            }
        }

        val ordinalIndex = ORDINAL_WORDS[normalized]
        if (ordinalIndex != null) {
            return if (ordinalIndex in candidates.indices) {
                Resolution.Chosen(candidates[ordinalIndex])
            } else {
                Resolution.Unclear
            }
        }

        // 1. Exact label match
        val exactMatches = candidates.filter { it.label.trim().lowercase() == normalized }
        if (exactMatches.size == 1) return Resolution.Chosen(exactMatches.first())
        if (exactMatches.size > 1) return Resolution.Unclear

        // 2. Word/token match within candidate label
        val tokenMatches = candidates.filter { candidate ->
            candidate.label.lowercase()
                .split(Regex("[^a-z0-9]+"))
                .any { token -> token.isNotEmpty() && token == normalized }
        }
        if (tokenMatches.size == 1) return Resolution.Chosen(tokenMatches.first())
        if (tokenMatches.size > 1) return Resolution.Unclear

        // 3. Unique substring match (require >= 2 chars to avoid accidental single-letter matches)
        if (normalized.length >= 2) {
            val substringMatches = candidates.filter { it.label.lowercase().contains(normalized) }
            if (substringMatches.size == 1) return Resolution.Chosen(substringMatches.first())
        }

        return Resolution.Unclear
    }
}
