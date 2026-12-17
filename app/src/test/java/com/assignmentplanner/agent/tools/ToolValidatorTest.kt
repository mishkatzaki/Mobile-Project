package com.assignmentplanner.agent.tools

import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.local.entity.Priority
import com.assignmentplanner.data.repository.PlannerRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.time.LocalDate

class ToolValidatorTest {

    private val calculus = Course(1, "Calculus 101")
    private val physics = Course(2, "Physics 201")
    private val homework = Assignment(
        id = 7, courseId = 1, title = "Math Homework",
        dueDate = LocalDate.of(2026, 12, 20), priority = Priority.MEDIUM
    )

    private val repository = mock<PlannerRepository> {
        on { getCourses() } doReturn flowOf(listOf(calculus, physics))
        on { getAssignment(any()) } doReturn flowOf<Assignment?>(null)
        on { getAssignment(7L) } doReturn flowOf<Assignment?>(homework)
    }
    private val validator = ToolValidator(repository)

    private fun args(block: JsonObjectBuilder.() -> Unit) = buildJsonObject(block)

    private fun assertInvalid(result: ValidationResult, vararg fragments: String) {
        assertTrue("Expected Invalid but was $result", result is ValidationResult.Invalid)
        val message = (result as ValidationResult.Invalid).message
        fragments.forEach {
            assertTrue("'$message' should mention '$it'", message.contains(it, ignoreCase = true))
        }
    }

    @Test
    fun create_resolvesCourseIgnoringCase_andAppliesDefaults() = runTest {
        val result = validator.validate(ToolNames.CREATE_ASSIGNMENT, args {
            put("title", "  Lab report ")
            put("course_name", "physics 201")
            put("due_date", "2026-12-18")
        })
        val command = (result as ValidationResult.Valid).command as ToolCommand.CreateAssignment
        assertEquals(2L, command.assignment.courseId)
        assertEquals("Lab report", command.assignment.title)
        assertEquals(Priority.MEDIUM, command.assignment.priority)
        assertEquals(LocalDate.of(2026, 12, 18), command.assignment.dueDate)
    }

    @Test
    fun create_unknownCourse_listsAvailableCourses() = runTest {
        val result = validator.validate(ToolNames.CREATE_ASSIGNMENT, args {
            put("title", "Essay"); put("course_name", "Biology"); put("due_date", "2026-12-18")
        })
        assertInvalid(result, "Unknown course", "Calculus 101", "Physics 201")
    }

    @Test
    fun create_badDateFormat_isRejected() = runTest {
        val result = validator.validate(ToolNames.CREATE_ASSIGNMENT, args {
            put("title", "Essay"); put("course_name", "Calculus 101"); put("due_date", "18/12/2026")
        })
        assertInvalid(result, "due_date", "yyyy-MM-dd")
    }

    @Test
    fun create_missingTitle_isRejected() = runTest {
        val result = validator.validate(ToolNames.CREATE_ASSIGNMENT, args {
            put("title", "   "); put("course_name", "Calculus 101"); put("due_date", "2026-12-18")
        })
        assertInvalid(result, "title is required")
    }

    @Test
    fun create_invalidPriority_isRejected() = runTest {
        val result = validator.validate(ToolNames.CREATE_ASSIGNMENT, args {
            put("title", "Essay"); put("course_name", "Calculus 101")
            put("due_date", "2026-12-18"); put("priority", "URGENT")
        })
        assertInvalid(result, "priority", "LOW, MEDIUM, HIGH")
    }

    @Test
    fun update_buildsUpdatedCopy_andKeepsOtherFields() = runTest {
        val result = validator.validate(ToolNames.UPDATE_ASSIGNMENT, args {
            put("assignment_id", 7); put("due_date", "2026-12-25"); put("priority", "high")
        })
        val command = (result as ValidationResult.Valid).command as ToolCommand.UpdateAssignment
        assertEquals(homework, command.before)
        assertEquals(LocalDate.of(2026, 12, 25), command.after.dueDate)
        assertEquals(Priority.HIGH, command.after.priority)
        assertEquals("Math Homework", command.after.title)
    }

    @Test
    fun update_unknownAssignment_isRejected() = runTest {
        val result = validator.validate(ToolNames.UPDATE_ASSIGNMENT, args {
            put("assignment_id", 99); put("title", "X")
        })
        assertInvalid(result, "No assignment with id 99", "get_assignments")
    }

    @Test
    fun update_withNoRealChange_isRejected() = runTest {
        val result = validator.validate(ToolNames.UPDATE_ASSIGNMENT, args {
            put("assignment_id", 7); put("title", "Math Homework")
        })
        assertInvalid(result, "Nothing to change")
    }

    @Test
    fun markCompleted_acceptsIdSentAsDouble_andDefaultsToTrue() = runTest {
        val result = validator.validate(ToolNames.MARK_ASSIGNMENT_COMPLETED, args {
            put("assignment_id", 7.0)
        })
        val command = (result as ValidationResult.Valid).command as ToolCommand.MarkCompleted
        assertEquals(7L, command.assignment.id)
        assertTrue(command.completed)
    }

    @Test
    fun getAssignments_invalidStatus_isRejected() = runTest {
        val result = validator.validate(ToolNames.GET_ASSIGNMENTS, args { put("status", "late") })
        assertInvalid(result, "status")
    }

    @Test
    fun getAssignments_dueAfterLaterThanDueBefore_isRejected() = runTest {
        val result = validator.validate(ToolNames.GET_ASSIGNMENTS, args {
            put("due_after", "2026-12-30"); put("due_before", "2026-12-20")
        })
        assertInvalid(result, "due_after")
    }

    @Test
    fun unknownTool_isRejected() = runTest {
        assertInvalid(validator.validate("delete_assignment", null), "Unknown tool")
    }
}