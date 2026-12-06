package com.saravana.assistant.task

import com.saravana.assistant.contacts.MIN_PHONETIC_SIMILARITY
import com.saravana.assistant.contacts.bestPhoneticSimilarity
import com.saravana.assistant.tools.Candidate

sealed class Resolution {
    data class Chosen(val candidate: Candidate) : Resolution()
    data class Confirm(val candidate: Candidate, val question: String) : Resolution()
    data object Cancelled : Resolution()
    data object Unclear : Resolution()
}

class AnswerResolver {

    companion object {
        private val CANCEL_PHRASES = setOf(
            "cancel",
            "cancel it",
            "never mind",
            "nevermind",
            "neither",
            "forget it"
        )

        private val CONFIRM_PHRASES = setOf(
            "yes",
            "yeah",
            "yep",
            "yup",
            "sure",
            "ok",
            "okay",
            "correct",
            "right",
            "that's right",
            "thats right",
            "yes please",
            "call",
            "dial",
            "do it"
        )

        private val DENY_PHRASES = setOf(
            "no",
            "nope",
            "nah",
            "wrong",
            "not that",
            "not that one"
        )

        private val POSITION_WORDS = mapOf(
            "first" to 0,
            "1st" to 0,
            "one" to 0,
            "second" to 1,
            "2nd" to 1,
            "two" to 1,
            "third" to 2,
            "3rd" to 2,
            "three" to 2,
            "fourth" to 3,
            "4th" to 3,
            "four" to 3,
            "fifth" to 4,
            "5th" to 4,
            "five" to 4
        )

        private val LEADING_FILLER_REGEX = Regex(
            "^(?:please\\s+)?(?:(?:select|choose|pick|call|dial|go\\s+with|i\\s+want|it\\s+is|it's)\\s+)*(?:(?:the|number|option|contact|no)\\s+)*"
        )
        private val TRAILING_FILLER_REGEX = Regex(
            "(?:\\s+(?:one|contact|number|option|please))+$"
        )
    }

    fun resolve(reply: String, candidates: List<Candidate>): Resolution {
        val normalized = reply.trim()
            .trimEnd('.', '!', '?')
            .trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return Resolution.Unclear

        if (normalized in CANCEL_PHRASES) {
            return Resolution.Cancelled
        }

        if (candidates.isEmpty()) return Resolution.Unclear

        if (candidates.size == 1) {
            if (normalized in CONFIRM_PHRASES) {
                return Resolution.Chosen(candidates.first())
            }
            if (normalized in DENY_PHRASES) {
                return Resolution.Cancelled
            }
        }

        val stripped = stripSelectionFillers(normalized)

        resolvePosition(stripped, candidates)?.let { return it }
        if (stripped != normalized) {
            resolvePosition(normalized, candidates)?.let { return it }
        }

        // Try matching name against filler-stripped phrase first, then full reply.
        if (stripped.isNotEmpty()) {
            resolveByName(stripped, candidates)?.let { return it }
        }
        if (stripped != normalized) {
            resolveByName(normalized, candidates)?.let { return it }
        }

        return Resolution.Unclear
    }

    private fun stripSelectionFillers(text: String): String {
        return text
            .replace(LEADING_FILLER_REGEX, "")
            .replace(TRAILING_FILLER_REGEX, "")
            .trim()
    }

    private fun resolvePosition(text: String, candidates: List<Candidate>): Resolution? {
        val numericPosition = text.toIntOrNull()
        if (numericPosition != null) {
            val index = numericPosition - 1
            return if (index in candidates.indices) {
                Resolution.Chosen(candidates[index])
            } else {
                Resolution.Unclear
            }
        }

        val wordIndex = POSITION_WORDS[text]
        if (wordIndex != null) {
            return if (wordIndex in candidates.indices) {
                Resolution.Chosen(candidates[wordIndex])
            } else {
                Resolution.Unclear
            }
        }

        return null
    }

    private fun resolveByName(query: String, candidates: List<Candidate>): Resolution? {
        // 1. Exact label match
        val exactMatches = candidates.filter { it.label.trim().lowercase() == query }
        if (exactMatches.size == 1) return Resolution.Chosen(exactMatches.first())
        if (exactMatches.size > 1) return Resolution.Unclear

        // 2. Word/token match within candidate label
        val tokenMatches = candidates.filter { candidate ->
            candidate.label.lowercase()
                .split(Regex("[^a-z0-9]+"))
                .any { token -> token.isNotEmpty() && token == query }
        }
        if (tokenMatches.size == 1) return Resolution.Chosen(tokenMatches.first())
        if (tokenMatches.size > 1) return Resolution.Unclear

        // For a single confirmation candidate ("Did you say X?"), do not auto-confirm
        // on a low-confidence substring or phonetic match (e.g. "Varun" != "Arun").
        if (candidates.size == 1) return null

        // 3. Unique substring match (require >= 2 chars to avoid accidental single-letter matches)
        if (query.length >= 2) {
            val substringMatches = candidates.filter { it.label.lowercase().contains(query) }
            if (substringMatches.size == 1) return Resolution.Chosen(substringMatches.first())
            if (substringMatches.size > 1) return Resolution.Unclear
        }

        // 4. Close-but-uncertain phonetic/mishearing match: never auto-pick, ask "Did you say X?"
        val phoneticMatches = candidates.filter {
            bestPhoneticSimilarity(it.label, query) >= MIN_PHONETIC_SIMILARITY
        }
        if (phoneticMatches.size == 1) {
            val candidate = phoneticMatches.first()
            return Resolution.Confirm(
                candidate = candidate,
                question = "Did you say ${candidate.label}?"
            )
        }
        if (phoneticMatches.size > 1) return Resolution.Unclear

        return null
    }
}
