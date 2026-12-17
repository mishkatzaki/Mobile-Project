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
import com.assignmentplanner.presentation.assistant.Reply
import com.assignmentplanner.presentation.assistant.Turn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.time.LocalDate

/** Runs one scripted step per call and keeps repeating the last one. */
private class RecordingLlm(private vararg val steps: () -> GenerateContentResponse) : LlmClient {
    val requests = mutableListOf<GenerateContentRequest>()

    override suspend fun generate(request: GenerateContentRequest): GenerateContentResponse {
        requests.add(request)
        return steps[minOf(requests.size - 1, steps.lastIndex)]()
    }
}

class AgentAssistantTest {

    private val calculus = Course(1, "Calculus 101")
    private val homework = Assignment(2, 1, "Math Homework", dueDate = LocalDate.of(2026, 12, 20))

    private val repository = mock<PlannerRepository> {
        on { getCourses() } doReturn flowOf(listOf(calculus))
        on { getAssignments() } doReturn flowOf(listOf(homework))
        on { getAssignment(any()) } doReturn flowOf<Assignment?>(null)
        on { getAssignment(2L) } doReturn flowOf<Assignment?>(homework)
        onBlocking { insertAssignment(any()) } doReturn 42L
    }

    private fun assistant(llm: LlmClient) = AgentAssistant(
        AgentLoop(llm, ToolValidator(repository), ToolExecutor(repository), today = { LocalDate.of(2026, 12, 17) })
    )

    private fun text(value: String) =
        GenerateContentResponse(listOf(Candidate(Content("model", listOf(Part(text = value))))))

    private fun call(name: String, args: JsonObject? = null) =
        GenerateContentResponse(
            listOf(Candidate(Content("model", listOf(Part(functionCall = FunctionCall(name, args))))))
        )

    private val updateArgs = buildJsonObject { put("assignment_id", 2); put("title", "New title") }

    @Test
    fun history_isSentAsAlternatingUserAndModelMessages() = runTest {
        val llm = RecordingLlm({ text("ok") })
        val history = listOf(
            Turn("hi", Reply(text = "Hello!", result = "✓ Added X")),
            Turn("add an essay")
        )
        assistant(llm).respond(history)

        val contents = llm.requests[0].contents
        assertEquals(listOf("user", "model", "user"), contents.map { it.role })
        assertEquals("Hello!\n✓ Added X", contents[1].parts[0].text)
        assertEquals("add an essay", contents[2].parts[0].text)
    }

    @Test
    fun doneOutcome_becomesReply_withExecutedActionsAsResult() = runTest {
        val args = buildJsonObject {
            put("title", "Essay"); put("course_name", "Calculus 101"); put("due_date", "2026-12-22")
        }
        val llm = RecordingLlm({ call(ToolNames.CREATE_ASSIGNMENT, args) }, { text("Added it.") })
        val reply = assistant(llm).respond(listOf(Turn("add essay")))

        assertEquals("Added it.", reply.text)
        assertTrue(reply.result!!.startsWith("✓"))
        assertTrue(reply.result!!.contains("Essay"))
        assertNull(reply.pendingConfirmation)
    }

    @Test
    fun update_returnsPendingConfirmation_andWritesNothing() = runTest {
        val llm = RecordingLlm({ call(ToolNames.UPDATE_ASSIGNMENT, updateArgs) }, { text("Renamed.") })
        val reply = assistant(llm).respond(listOf(Turn("rename my homework")))

        val pending = reply.pendingConfirmation
        assertNotNull(pending)
        assertTrue(pending!!.id.isNotBlank())
        assertTrue(pending.description.contains("Math Homework"))
        verify(repository, never()).updateAssignment(any())
    }

    @Test
    fun confirm_approved_executesAndReturnsTheFinalAnswer() = runTest {
        val llm = RecordingLlm({ call(ToolNames.UPDATE_ASSIGNMENT, updateArgs) }, { text("Renamed.") })
        val agent = assistant(llm)
        val pending = agent.respond(listOf(Turn("rename my homework"))).pendingConfirmation!!

        val reply = agent.confirm(pending.id, approved = true)

        verify(repository).updateAssignment(homework.copy(title = "New title"))
        assertEquals("Renamed.", reply.text)
        assertNull(reply.pendingConfirmation)
    }

    @Test
    fun confirm_unknownId_saysTheRequestIsGone() = runTest {
        val reply = assistant(RecordingLlm({ text("ok") })).confirm("does-not-exist", approved = true)
        assertTrue(reply.text.contains("no longer available"))
    }

    @Test
    fun rateLimit_becomesAFriendlyReply_insteadOfAnException() = runTest {
        val llm = RecordingLlm({ throw AgentException(AgentError.RATE_LIMIT, "429") })
        val reply = assistant(llm).respond(listOf(Turn("hello")))
        assertTrue(reply.text.contains("too many"))
    }

    @Test
    fun networkError_isRethrown_soTheScreenCanOfferRetry() = runTest {
        val llm = RecordingLlm({ throw AgentException(AgentError.NETWORK, "offline") })
        val error = runCatching { assistant(llm).respond(listOf(Turn("hello"))) }.exceptionOrNull()
        assertTrue(error is AgentException && error.error == AgentError.NETWORK)
    }

    @Test
    fun confirm_whenTheNetworkFails_keepsTheConfirmationOpen() = runTest {
        val llm = RecordingLlm(
            { call(ToolNames.UPDATE_ASSIGNMENT, updateArgs) },
            { throw AgentException(AgentError.NETWORK, "offline") }
        )
        val agent = assistant(llm)
        val pending = agent.respond(listOf(Turn("rename my homework"))).pendingConfirmation!!

        val reply = agent.confirm(pending.id, approved = true)

        assertEquals(pending.id, reply.pendingConfirmation?.id)
        assertTrue(reply.text.contains("internet"))
    }
}