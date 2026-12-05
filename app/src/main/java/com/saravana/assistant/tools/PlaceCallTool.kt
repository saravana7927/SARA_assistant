package com.saravana.assistant.tools

import com.saravana.assistant.contacts.ContactRepository

fun interface Dialer {
    fun dial(phoneNumber: String)
}

class PlaceCallTool(
    private val contactRepository: ContactRepository,
    private val dialer: Dialer
) : Tool {

    override val name: String = "place_call"

    override suspend fun run(args: Map<String, Any?>): ToolResult {
        val rawContactId = args["contactId"] ?: args["id"]
        val contactId = rawContactId as? Long
            ?: return ToolResult.NotFound("Invalid or missing contactId: expected Long")

        val hasNumberId = args.containsKey("numberId") && args["numberId"] != null
        val numberId = if (hasNumberId) {
            args["numberId"] as? Long
                ?: return ToolResult.NotFound("Invalid numberId: expected Long")
        } else {
            null
        }

        val numbers = contactRepository.getPhoneNumbers(contactId)
        if (numbers.isEmpty()) {
            return ToolResult.NotFound("No phone number found for contact $contactId")
        }

        if (numberId != null) {
            val selected = numbers.firstOrNull { it.id == numberId }
                ?: return ToolResult.NotFound("Phone number $numberId not found for contact $contactId")
            dialer.dial(selected.number)
            return ToolResult.Ok(
                mapOf(
                    "contactId" to contactId,
                    "numberId" to selected.id,
                    "number" to selected.number
                )
            )
        }

        if (numbers.size == 1) {
            val only = numbers.first()
            dialer.dial(only.number)
            return ToolResult.Ok(
                mapOf(
                    "contactId" to contactId,
                    "numberId" to only.id,
                    "number" to only.number
                )
            )
        }

        val candidates = numbers.map { Candidate(id = it.id, label = it.displayLabel()) }
        return ToolResult.Ambiguous(
            candidates = candidates,
            question = formatNumberQuestion(candidates)
        )
    }

    private fun formatNumberQuestion(candidates: List<Candidate>): String {
        return when (candidates.size) {
            0 -> "Which number should I dial?"
            1 -> "Did you mean ${candidates[0].label}?"
            2 -> "Which number: ${candidates[0].label} or ${candidates[1].label}?"
            else -> {
                val prefix = candidates.dropLast(1).joinToString(", ") { it.label }
                "Which number: $prefix or ${candidates.last().label}?"
            }
        }
    }
}
