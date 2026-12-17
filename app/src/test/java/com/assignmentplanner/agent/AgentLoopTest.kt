package com.assignmentplanner.agent

import com.assignmentplanner.agent.llm.Candidate
import com.assignmentplanner.agent.llm.Content
import com.assignmentplanner.agent.llm.FunctionCall
import com.assignmentplanner.agent.llm.GenerateContentRequest
import com.assignmentplanner.agent.llm.GenerateContentResponse
import com.assignmentplanner.agent.llm.LlmClient
import com.assignmentplanner.agent.llm.Part
import com.assignmentplanner.agent.tools.ToolExecutor
import com.assignmentplanner.agent.tools.ToolNames
import com.assignmentplanner.agent.tools.ToolValidator
import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.repository.PlannerRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.time.LocalDate

/** Returns the scripted responses in order and keeps repeating the last one. */
private class FakeLlm(private vararg val responses: GenerateContentResponse) : LlmClient {
    val requests = mutableListOf<GenerateContentRequest>()

    override suspend fun generate(request: GenerateContentRequest): GenerateContentResponse {
        requests.add(request)
        return responses[minOf(requests.size - 1, responses.lastIndex)]
    }
}

class AgentLoopTest {

    private val calculus = Course(1, "Calculus 101")
    private val homework = Assignment(2, 1, "Math Homework", dueDate = LocalDate.of(2026, 12, 20))

    private val repository = mock<PlannerRepository> {
        on { getCourses() } doReturn flowOf(listOf(calculus))
        on { getAssignments() } doReturn flowOf(listOf(homework))
        on { getAssignment(any()) } doReturn flowOf<Assignment?>(null)
        on { getAssignment(2L) } doReturn flowOf<Assignment?>(homework)
        onBlocking { insertAssignment(any()) } doReturn 42L
    }

    private val history = listOf(Content("user", listOf(Part(text = "hello"))))

    private fun loop(llm: LlmClient, maxSteps: Int = 6) = AgentLoop(
        llm = llm,
        validator = ToolValidator(repository),
        executor = ToolExecutor(repository),
        today = { LocalDate.of(2026, 12, 17) },
        maxSteps = maxSteps
    )

    private fun text(value: String) =
        GenerateContentResponse(listOf(Candidate(Content("model", listOf(Part(text = value))))))

    private fun call(name: String, args: JsonObject? = null, signature: String? = null) =
        GenerateContentResponse(
            listOf(Candidate(Content("model", listOf(
                Part(functionCall = FunctionCall(name, args), thoughtSignature = signature)
            ))))
        )

    /** The tool result the loop sent to the model in the last request. */
    private fun FakeLlm.lastToolResult() = requests.last().contents.last().parts.first().functionResponse!!

    @Test
    fun plainAnswer_isReturnedWithoutCallingTools() = runTest {
        val llm = FakeLlm(text("Hi there!"))
        val outcome = loop(llm).run(history) as AgentOutcome.Done
        assertEquals("Hi there!", outcome.text)
        assertTrue(outcome.actions.isEmpty())
        assertEquals(1, llm.requests.size)
        assertTrue(llm.requests[0].systemInstruction!!.parts[0].text!!.contains("2026-12-17"))
    }

    @Test
    fun readOnlyTool_resultIsSentBackToTheModel_andNotListedAsAction() = runTest {
        val llm = FakeLlm(call(ToolNames.GET_ASSIGNMENTS), text("You have one assignment."))
        val outcome = loop(llm).run(history) as AgentOutcome.Done
        assertEquals("You have one assignment.", outcome.text)
        assertTrue(outcome.actions.isEmpty())
        assertEquals(ToolNames.GET_ASSIGNMENTS, llm.lastToolResult().name)
        assertEquals("success", llm.lastToolResult().response["status"]!!.jsonPrimitive.content)
    }

    @Test
    fun createAssignment_runsThroughRepository_andIsReported() = runTest {
        val args = buildJsonObject {
            put("title", "Essay"); put("course_name", "calculus 101"); put("due_date", "2026-12-22")
        }
        val llm = FakeLlm(call(ToolNames.CREATE_ASSIGNMENT, args), text("Done, I added it."))
        val outcome = loop(llm).run(history) as AgentOutcome.Done

        verify(repository).insertAssignment(
            Assignment(courseId = 1, title = "Essay", dueDate = LocalDate.of(2026, 12, 22))
        )
        assertEquals(1, outcome.actions.size)
        assertEquals(ToolNames.CREATE_ASSIGNMENT, outcome.actions[0].toolName)
        assertTrue(outcome.actions[0].success)
    }

    @Test
    fun invalidArguments_goBackToTheModel_andNothingIsWritten() = runTest {
        val args = buildJsonObject {
            put("title", "Essay"); put("course_name", "Biology"); put("due_date", "2026-12-22")
        }
        val llm = FakeLlm(call(ToolNames.CREATE_ASSIGNMENT, args), text("Which course do you mean?"))
        val outcome = loop(llm).run(history) as AgentOutcome.Done

        verify(repository, never()).insertAssignment(any())
        assertEquals("error", llm.lastToolResult().response["status"]!!.jsonPrimitive.content)
        assertTrue(llm.lastToolResult().response["message"]!!.jsonPrimitive.content.contains("Unknown course"))
        assertTrue(outcome.actions.isEmpty())
    }

    @Test
    fun update_pausesForConfirmation_andWritesNothingYet() = runTest {
        val args = buildJsonObject { put("assignment_id", 2); put("title", "New title") }
        val llm = FakeLlm(call(ToolNames.UPDATE_ASSIGNMENT, args), text("Updated."))
        val outcome = loop(llm).run(history) as AgentOutcome.NeedsConfirmation

        assertTrue(outcome.pending.description.contains("Math Homework"))
        verify(repository, never()).updateAssignment(any())
        assertEquals(1, llm.requests.size)
    }

    @Test
    fun update_afterApproval_isExecuted_andModelContinues() = runTest {
        val args = buildJsonObject { put("assignment_id", 2); put("title", "New title") }
        val llm = FakeLlm(call(ToolNames.UPDATE_ASSIGNMENT, args), text("I renamed it."))
        val agent = loop(llm)
        val pending = (agent.run(history) as AgentOutcome.NeedsConfirmation).pending

        val outcome = agent.resume(pending, approved = true) as AgentOutcome.Done

        verify(repository).updateAssignment(homework.copy(title = "New title"))
        assertEquals("I renamed it.", outcome.text)
        assertTrue(outcome.actions.single().success)
    }

    @Test
    fun update_afterDecline_isNotExecuted_andModelIsToldSo() = runTest {
        val args = buildJsonObject { put("assignment_id", 2); put("title", "New title") }
        val llm = FakeLlm(call(ToolNames.UPDATE_ASSIGNMENT, args), text("Okay, I left it as is."))
        val agent = loop(llm)
        val pending = (agent.run(history) as AgentOutcome.NeedsConfirmation).pending

        val outcome = agent.resume(pending, approved = false) as AgentOutcome.Done

        verify(repository, never()).updateAssignment(any())
        assertTrue(llm.lastToolResult().response["message"]!!.jsonPrimitive.content.contains("declined"))
        assertEquals(false, outcome.actions.single().success)
    }

    @Test
    fun modelTurn_isEchoedBackWithItsThoughtSignature() = runTest {
        val llm = FakeLlm(call(ToolNames.GET_COURSES, signature = "sig-123"), text("ok"))
        loop(llm).run(history)

        val echoed = llm.requests[1].contents[1]
        assertEquals("model", echoed.role)
        assertEquals("sig-123", echoed.parts.first().thoughtSignature)
    }

    @Test
    fun endlessToolCalls_stopAtMaxSteps() = runTest {
        val llm = FakeLlm(call(ToolNames.GET_COURSES))
        val outcome = loop(llm, maxSteps = 3).run(history) as AgentOutcome.Done
        assertEquals(3, llm.requests.size)
        assertTrue(outcome.text.contains("couldn't"))
    }

    @Test
    fun emptyModelResponse_throwsBadModelResponse() = runTest {
        val llm = FakeLlm(GenerateContentResponse(candidates = null))
        val error = runCatching { loop(llm).run(history) }.exceptionOrNull()
        assertTrue(error is AgentException && error.error == AgentError.BAD_MODEL_RESPONSE)
    }
}