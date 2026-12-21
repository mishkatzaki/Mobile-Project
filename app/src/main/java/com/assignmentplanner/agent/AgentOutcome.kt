package com.assignmentplanner.agent

import com.assignmentplanner.agent.llm.Content
import com.assignmentplanner.agent.llm.FunctionCall
import com.assignmentplanner.agent.llm.Part
import com.assignmentplanner.agent.tools.ToolCommand

/** A write action that ran (or was declined). Read-only lookups are not listed. */
data class ExecutedAction(val toolName: String, val summary: String, val success: Boolean, val assignmentId: Long? = null)

/** The tool calls of one model turn that are still being processed. */
data class Batch(val calls: List<FunctionCall>, val responses: List<Part>, val next: Int)

/** Everything the loop needs to continue later, after the user answers a confirmation. */
data class LoopState(
    val contents: List<Content>,
    val actions: List<ExecutedAction>,
    val steps: Int,
    val batch: Batch?
)

data class PendingAction(
    val id: String,
    val description: String,
    val command: ToolCommand,
    val state: LoopState
)

sealed interface AgentOutcome {
    data class Done(val text: String, val actions: List<ExecutedAction>) : AgentOutcome
    data class NeedsConfirmation(val pending: PendingAction, val actions: List<ExecutedAction>) : AgentOutcome
}