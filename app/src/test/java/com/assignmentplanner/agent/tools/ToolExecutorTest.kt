package com.assignmentplanner.agent.tools

import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.local.entity.Priority
import com.assignmentplanner.data.repository.PlannerRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.time.LocalDate

class ToolExecutorTest {

    private val calculus = Course(1, "Calculus 101")
    private val physics = Course(2, "Physics 201")

    private val a1 = Assignment(1, 1, "Quiz 1", dueDate = LocalDate.of(2026, 12, 10))
    private val a2 = Assignment(2, 1, "Math Homework", dueDate = LocalDate.of(2026, 12, 20), priority = Priority.HIGH)
    private val a3 = Assignment(3, 2, "Lab 3", dueDate = LocalDate.of(2026, 12, 15), isCompleted = true)
    private val a4 = Assignment(4, 2, "Lab 4", dueDate = LocalDate.of(2026, 12, 30))

    private val repository = mock<PlannerRepository> {
        on { getCourses() } doReturn flowOf(listOf(calculus, physics))
        on { getAssignments() } doReturn flowOf(listOf(a1, a2, a3, a4))
        on { getAssignment(any()) } doReturn flowOf<Assignment?>(null)
        on { getAssignment(2L) } doReturn flowOf<Assignment?>(a2)
        on { getAssignment(3L) } doReturn flowOf<Assignment?>(a3)
        onBlocking { insertAssignment(any()) } doReturn 42L
    }
    private val executor = ToolExecutor(repository)

    private fun ToolResult.success() = this as ToolResult.Success

    private fun ToolResult.assignmentIds() =
        success().data["assignments"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.long }

    @Test
    fun getCourses_returnsCourseNames() = runTest {
        val result = executor.execute(ToolCommand.GetCourses).success()
        val names = result.data["courses"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("Calculus 101", "Physics 201"), names)
    }

    @Test
    fun getAssignments_filtersByCourseAndStatus_sortedByDueDate() = runTest {
        val result = executor.execute(
            ToolCommand.GetAssignments(courseId = 1, status = StatusFilter.PENDING, dueBefore = null, dueAfter = null)
        )
        assertEquals(listOf(1L, 2L), result.assignmentIds())
    }

    @Test
    fun getAssignments_dueDateRange_isInclusiveAndSorted() = runTest {
        val result = executor.execute(
            ToolCommand.GetAssignments(
                courseId = null, status = StatusFilter.ALL,
                dueBefore = LocalDate.of(2026, 12, 25), dueAfter = LocalDate.of(2026, 12, 15)
            )
        )
        assertEquals(listOf(3L, 2L), result.assignmentIds())
    }

    @Test
    fun getAssignments_noMatches_saysSo() = runTest {
        val result = executor.execute(
            ToolCommand.GetAssignments(courseId = null, status = StatusFilter.COMPLETED,
                dueBefore = LocalDate.of(2026, 12, 1), dueAfter = null)
        ).success()
        assertEquals(0, result.data["count"]!!.jsonPrimitive.int)
        assertTrue(result.message.contains("No assignments"))
    }

    @Test
    fun create_insertsThroughRepository_andReturnsNewId() = runTest {
        val newAssignment = Assignment(courseId = 2, title = "Essay", dueDate = LocalDate.of(2026, 12, 22))
        val result = executor.execute(ToolCommand.CreateAssignment(newAssignment, "Physics 201")).success()
        verify(repository).insertAssignment(newAssignment)
        assertEquals(42L, result.data["id"]!!.jsonPrimitive.long)
        assertTrue(result.message.contains("Physics 201"))
    }

    @Test
    fun update_savesTheNewVersion() = runTest {
        val updated = a2.copy(title = "Math Homework (revised)")
        val result = executor.execute(ToolCommand.UpdateAssignment(a2, updated, newCourseName = null))
        assertTrue(result is ToolResult.Success)
        verify(repository).updateAssignment(updated)
    }

    @Test
    fun update_whenAssignmentWasDeleted_failsWithoutWriting() = runTest {
        val ghost = a2.copy(id = 99)
        val result = executor.execute(ToolCommand.UpdateAssignment(ghost, ghost.copy(title = "X"), null))
        assertTrue(result is ToolResult.Failure)
        verify(repository, never()).updateAssignment(any())
    }

    @Test
    fun markCompleted_savesCompletedCopy() = runTest {
        val result = executor.execute(ToolCommand.MarkCompleted(a2, completed = true))
        assertTrue(result is ToolResult.Success)
        verify(repository).updateAssignment(a2.copy(isCompleted = true))
    }

    @Test
    fun markCompleted_whenAlreadyCompleted_doesNotWrite() = runTest {
        val result = executor.execute(ToolCommand.MarkCompleted(a3, completed = true)).success()
        assertTrue(result.message.contains("already"))
        verify(repository, never()).updateAssignment(any())
    }

    @Test
    fun repositoryException_becomesFailure_insteadOfCrashing() = runTest {
        val broken = mock<PlannerRepository> {
            onBlocking { insertAssignment(any()) } doThrow RuntimeException("disk full")
        }
        val newAssignment = Assignment(courseId = 1, title = "Essay", dueDate = LocalDate.of(2026, 12, 22))
        val result = ToolExecutor(broken).execute(ToolCommand.CreateAssignment(newAssignment, "Calculus 101"))
        assertTrue(result is ToolResult.Failure)
        assertTrue(result.message.contains("disk full"))
    }
}