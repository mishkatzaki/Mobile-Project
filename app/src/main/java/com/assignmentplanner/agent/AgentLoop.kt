package com.assignmentplanner.agent

import com.assignmentplanner.agent.llm.Content
import com.assignmentplanner.agent.llm.FunctionResponse
import com.assignmentplanner.agent.llm.GenerateContentRequest
import com.assignmentplanner.agent.llm.LlmClient
import com.assignmentplanner.agent.llm.Part
import com.assignmentplanner.agent.tools.ToolCommand
import com.assignmentplanner.agent.tools.ToolDefinitions
import com.assignmentplanner.agent.tools.ToolExecutor
import com.assignmentplanner.agent.tools.ToolNames
import com.assignmentplanner.agent.tools.ToolResult
import com.assignmentplanner.agent.tools.ToolValidator
import com.assignmentplanner.agent.tools.ValidationResult
import com.assignmentplanner.agent.tools.describe
import java.time.LocalDate
import java.util.UUID
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
/**
 * Think -> act -> observe loop: ask the model, run the tools it asks for, send the
 * results back, and repeat until it answers in plain text.
 */
class AgentLoop(
    private val llm: LlmClient,
    private val validator: ToolValidator,
    private val executor: ToolExecutor,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val maxSteps: Int = 6
) {

    /** [history] is the whole conversation so far; its last item is the new user message. */
    suspend fun run(history: List<Content>): AgentOutcome =
        drive(LoopState(history, emptyList(), steps = 0, batch = null))

    /** Continues after the user approved or declined the action in [pending]. */
    suspend fun resume(pending: PendingAction, approved: Boolean): AgentOutcome {
        val state = pending.state
        val batch = requireNotNull(state.batch) { "Pending action has no batch" }
        val call = batch.calls[batch.next]

        val result: ToolResult
        val action: ExecutedAction
        if (approved) {
            result = executor.execute(pending.command)
            action = ExecutedAction(call.name, result.message, result is ToolResult.Success,pending.command.assignmentIdForNavigation(result))
        } else {
            result = ToolResult.Failure(
                "The user declined this change and it was NOT made. Do not retry it; ask what they would like instead."
            )
            action = ExecutedAction(call.name, "Cancelled: ${pending.description}", success = false)
        }
        return drive(
            state.copy(
                actions = state.actions + action,
                batch = batch.copy(
                    responses = batch.responses + responsePart(call.name, result),
                    next = batch.next + 1
                )
            )
        )
    }

    private suspend fun drive(start: LoopState): AgentOutcome {
        var contents = start.contents
        var actions = start.actions
        var steps = start.steps
        var pendingBatch = start.batch

        while (true) {
            // 1) Ask the model, unless we are in the middle of a batch of tool calls.
            val batch: Batch = pendingBatch ?: run {
                if (steps >= maxSteps) return AgentOutcome.Done(GAVE_UP, actions)
                steps++
                val content = llm.generate(request(contents)).candidates?.firstOrNull()?.content
                    ?: throw AgentException(AgentError.BAD_MODEL_RESPONSE, "The model returned no answer.")
                val calls = content.parts.mapNotNull { it.functionCall }
                if (calls.isEmpty()) {
                    val text = content.parts.mapNotNull { it.text }.joinToString("").trim()
                    if (text.isEmpty()) {
                        throw AgentException(AgentError.BAD_MODEL_RESPONSE, "The model returned an empty reply.")
                    }
                    return AgentOutcome.Done(text, actions)
                }
                // Echo the model's turn back unchanged (this keeps thoughtSignature intact).
                contents = contents + content.copy(role = "model")
                Batch(calls, emptyList(), next = 0)
            }

            // 2) Run the tool calls one by one.
            var responses = batch.responses
            var index = batch.next
            while (index < batch.calls.size) {
                val call = batch.calls[index]
                when (val validation = validator.validate(call.name, call.args)) {
                    is ValidationResult.Invalid ->
                        responses = responses + responsePart(call.name, ToolResult.Failure(validation.message))

                    is ValidationResult.Valid -> {
                        val command = validation.command
                        if (call.name in ToolNames.NEEDS_CONFIRMATION) {
                            val pending = PendingAction(
                                id = UUID.randomUUID().toString(),
                                description = command.describe(),
                                command = command,
                                state = LoopState(contents, actions, steps, Batch(batch.calls, responses, index))
                            )
                            return AgentOutcome.NeedsConfirmation(pending, actions)
                        }
                        val result = executor.execute(command)
                        if (!command.isReadOnly()) {
                            actions = actions + ExecutedAction(call.name, result.message, result is ToolResult.Success, command.assignmentIdForNavigation(result))
                        }
                        responses = responses + responsePart(call.name, result)
                    }
                }
                index++
            }

            // 3) Send all results back in one turn and let the model continue.
            contents = contents + Content("user", responses)
            pendingBatch = null
        }
    }

    private fun request(contents: List<Content>) = GenerateContentRequest(
        contents = contents,
        systemInstruction = Content(parts = listOf(Part(text = AgentPrompt.system(today())))),
        tools = listOf(ToolDefinitions.tool)
    )

    private fun responsePart(toolName: String, result: ToolResult) =
        Part(functionResponse = FunctionResponse(toolName, result.toResponseJson()))

    private fun ToolCommand.isReadOnly() =
        this is ToolCommand.GetCourses || this is ToolCommand.GetAssignments

    private companion object {
        const val GAVE_UP = "I couldn't complete that request. Please try rephrasing it."
    }
    private fun ToolCommand.assignmentIdForNavigation(result: ToolResult): Long? {
        if (result !is ToolResult.Success) return null

        return when (this) {
            is ToolCommand.CreateAssignment ->
                (result.data["id"] as? JsonPrimitive)?.longOrNull

            is ToolCommand.UpdateAssignment ->
                before.id

            else -> null
        }
    }
}