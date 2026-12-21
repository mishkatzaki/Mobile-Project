package com.assignmentplanner.agent

import com.assignmentplanner.agent.llm.Content
import com.assignmentplanner.agent.llm.Part
import com.assignmentplanner.presentation.assistant.AssistantService
import com.assignmentplanner.presentation.assistant.PendingConfirmation
import com.assignmentplanner.presentation.assistant.Reply
import com.assignmentplanner.presentation.assistant.Turn

/** Adapter: lets the assistant screen talk to the agent loop. */
class AgentAssistant(private val loop: AgentLoop) : AssistantService {

    // Actions waiting for the user's Confirm / Cancel, by id.
    private val waiting = mutableMapOf<String, PendingAction>()

    override suspend fun respond(history: List<Turn>): Reply = try {
        toReply(loop.run(history.takeLast(MAX_TURNS).toContents()))
    } catch (e: AgentException) {
        // Network problems are rethrown so the screen's Retry button handles them.
        if (e.error == AgentError.NETWORK || e.error == AgentError.TIMEOUT) throw e
        Reply(e.userMessage())
    }

    override suspend fun confirm(id: String, approved: Boolean): Reply {
        val action = waiting[id] ?: return Reply("That request is no longer available. Please ask again.")
        return try {
            toReply(loop.resume(action, approved)).also { waiting.remove(id) }
        } catch (e: AgentException) {
            // Keep the confirmation open so the user can press Confirm again.
            Reply(e.userMessage(), pendingConfirmation = PendingConfirmation(id, action.description))
        }
    }

    private fun toReply(outcome: AgentOutcome): Reply = when (outcome) {
        is AgentOutcome.Done -> Reply(text = outcome.text, result = outcome.actions.asResultText(), openAssignmentId = outcome.actions
            .lastOrNull { it.success && it.assignmentId != null }
            ?.assignmentId)
        is AgentOutcome.NeedsConfirmation -> {
            val pending = outcome.pending
            waiting[pending.id] = pending
            Reply(
                text = "I need your confirmation before I make this change.",
                result = outcome.actions.asResultText(),
                pendingConfirmation = PendingConfirmation(pending.id, pending.description)
            )
        }
    }

    private fun List<Turn>.toContents(): List<Content> = flatMap { turn ->
        buildList {
            add(Content("user", listOf(Part(text = turn.request))))
            turn.reply?.let { reply ->
                val text = listOfNotNull(reply.text, reply.result).joinToString("\n")
                add(Content("model", listOf(Part(text = text))))
            }
        }
    }

    private fun List<ExecutedAction>.asResultText(): String? =
        joinToString("\n") { (if (it.success) "✓ " else "✗ ") + it.summary }.takeIf { it.isNotEmpty() }

    private fun AgentException.userMessage(): String = when (error) {
        AgentError.NETWORK -> "I couldn't reach the AI service. Check your internet connection and try again."
        AgentError.TIMEOUT -> "The AI service took too long to answer. Please try again."
        AgentError.RATE_LIMIT -> "I'm getting too many requests right now. Please wait a minute and try again."
        AgentError.INVALID_API_KEY -> "The assistant isn't set up correctly: the Gemini API key is missing or invalid."
        AgentError.BAD_MODEL_RESPONSE -> "I got an unexpected answer from the AI service. Please try again."
        AgentError.UNKNOWN -> "Something went wrong while contacting the AI service."
    }

    private companion object {
        const val MAX_TURNS = 10 // keeps the request size bounded
    }
}