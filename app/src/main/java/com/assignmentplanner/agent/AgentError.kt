package com.assignmentplanner.agent

enum class AgentError { NETWORK, TIMEOUT, RATE_LIMIT, INVALID_API_KEY, BAD_MODEL_RESPONSE, UNKNOWN }

class AgentException(
    val error: AgentError,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)