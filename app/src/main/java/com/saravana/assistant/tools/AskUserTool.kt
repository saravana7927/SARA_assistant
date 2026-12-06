package com.saravana.assistant.tools

class AskUserTool : Tool {

    override val name: String = "ask_user"

    override suspend fun run(args: Map<String, Any?>): ToolResult {
        val question = (args["question"] as? String)?.trim().orEmpty()
        if (question.isEmpty()) {
            return ToolResult.NotFound("Question is missing or empty")
        }

        val candidates = (args["candidates"] as? List<*>)
            ?.filterIsInstance<Candidate>()
            .orEmpty()

        return ToolResult.Ok(
            mapOf(
                "question" to question,
                "candidates" to candidates
            )
        )
    }
}
