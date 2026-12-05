package com.saravana.assistant.tools

data class Candidate(
    val id: Long,
    val label: String
)

sealed class ToolResult {
    data class Ok(val data: Map<String, Any?>) : ToolResult()
    data class Ambiguous(val candidates: List<Candidate>, val question: String) : ToolResult()
    data class NotFound(val message: String) : ToolResult()
}

interface Tool {
    val name: String
    suspend fun run(args: Map<String, Any?>): ToolResult
}
