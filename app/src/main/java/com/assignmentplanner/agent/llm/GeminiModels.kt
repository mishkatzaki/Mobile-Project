package com.assignmentplanner.agent.llm

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class GenerateContentRequest(
    val contents: List<Content>,
    val systemInstruction: Content? = null,
    val tools: List<Tool>? = null
)

@Serializable
data class Content(val role: String? = null, val parts: List<Part>)

@Serializable
data class Part(
    val text: String? = null,
    val functionCall: FunctionCall? = null,
    val functionResponse: FunctionResponse? = null,
    val thoughtSignature: String? = null   // must be echoed back to the model unchanged
)

@Serializable
data class FunctionCall(val name: String, val args: JsonObject? = null)

@Serializable
data class FunctionResponse(val name: String, val response: JsonObject)

@Serializable
data class Tool(val functionDeclarations: List<FunctionDeclaration>)

@Serializable
data class FunctionDeclaration(
    val name: String,
    val description: String,
    val parameters: JsonObject? = null
)

@Serializable
data class GenerateContentResponse(val candidates: List<Candidate>? = null)

@Serializable
data class Candidate(val content: Content? = null, val finishReason: String? = null)