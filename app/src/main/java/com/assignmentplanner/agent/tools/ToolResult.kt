package com.assignmentplanner.agent.tools

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Outcome of running a tool. It is sent back to the LLM as the function response. */
sealed interface ToolResult {
    val message: String
    fun toResponseJson(): JsonObject

    data class Success(
        override val message: String,
        val data: JsonObject = JsonObject(emptyMap())
    ) : ToolResult {
        override fun toResponseJson(): JsonObject = buildJsonObject {
            put("status", "success")
            put("message", message)
            if (data.isNotEmpty()) put("data", data)
        }
    }

    data class Failure(override val message: String) : ToolResult {
        override fun toResponseJson(): JsonObject = buildJsonObject {
            put("status", "error")
            put("message", message)
        }
    }
}