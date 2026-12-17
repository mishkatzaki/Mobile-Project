
package com.assignmentplanner.agent.tools

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.assignmentplanner.data.local.AppDatabase
import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.local.entity.Priority
import com.assignmentplanner.data.repository.RoomPlannerRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AgentToolsRoomIntegrationTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: RoomPlannerRepository
    private lateinit var validator: ToolValidator
    private lateinit var executor: ToolExecutor

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()

        repository = RoomPlannerRepository(
            courseDao = database.courseDao(),
            assignmentDao = database.assignmentDao()
        )

        validator = ToolValidator(repository)
        executor = ToolExecutor(repository)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun executeTool(
        toolName: String,
        args: kotlinx.serialization.json.JsonObject
    ): ToolResult {
        val validation = validator.validate(toolName, args)

        assertTrue(
            "Expected valid arguments, got: $validation",
            validation is ValidationResult.Valid
        )

        return executor.execute(
            (validation as ValidationResult.Valid).command
        )
    }

    @Test
    fun createAssignment_persistsThroughAgentTools() = runTest {
        repository.insertCourse(Course(name = "Mobile Development"))

        val result = executeTool(
            ToolNames.CREATE_ASSIGNMENT,
            buildJsonObject {
                put("title", "Agent Integration Test")
                put("course_name", "Mobile Development")
                put("description", "Created through agent tools")
                put("due_date", "2026-12-25")
                put("priority", "HIGH")
            }
        )

        assertTrue(result is ToolResult.Success)

        val assignments = repository.getAssignments().first()

        assertEquals(1, assignments.size)
        assertEquals("Agent Integration Test", assignments[0].title)
        assertEquals("Created through agent tools", assignments[0].description)
        assertEquals(LocalDate.of(2026, 12, 25), assignments[0].dueDate)
        assertEquals(Priority.HIGH, assignments[0].priority)
    }

    @Test
    fun getAssignments_filtersPersistedAssignments() = runTest {
        val courseId = repository.insertCourse(
            Course(name = "Database Systems")
        )

        repository.insertAssignment(
            Assignment(
                courseId = courseId,
                title = "Pending Assignment",
                dueDate = LocalDate.of(2026, 12, 20),
                isCompleted = false
            )
        )

        repository.insertAssignment(
            Assignment(
                courseId = courseId,
                title = "Completed Assignment",
                dueDate = LocalDate.of(2026, 12, 22),
                isCompleted = true
            )
        )

        val result = executeTool(
            ToolNames.GET_ASSIGNMENTS,
            buildJsonObject {
                put("course_name", "Database Systems")
                put("status", "PENDING")
            }
        )

        assertTrue(result is ToolResult.Success)

        val success = result as ToolResult.Success

        assertEquals("1", success.data["count"].toString())
        assertTrue(
            success.data["assignments"].toString()
                .contains("Pending Assignment")
        )
        assertFalse(
            success.data["assignments"].toString()
                .contains("Completed Assignment")
        )
    }

    @Test
    fun updateAssignment_persistsChangesThroughAgentTools() = runTest {
        val courseId = repository.insertCourse(
            Course(name = "Software Engineering")
        )

        val assignmentId = repository.insertAssignment(
            Assignment(
                courseId = courseId,
                title = "Original Title",
                dueDate = LocalDate.of(2026, 12, 20)
            )
        )

        val result = executeTool(
            ToolNames.UPDATE_ASSIGNMENT,
            buildJsonObject {
                put("assignment_id", assignmentId)
                put("title", "Updated Through Agent")
                put("priority", "HIGH")
            }
        )

        assertTrue(result is ToolResult.Success)

        val updated = repository.getAssignment(assignmentId).first()

        assertEquals("Updated Through Agent", updated?.title)
        assertEquals(Priority.HIGH, updated?.priority)
    }

    @Test
    fun markAssignmentCompleted_persistsCompletionStatus() = runTest {
        val courseId = repository.insertCourse(
            Course(name = "Mobile Development")
        )

        val assignmentId = repository.insertAssignment(
            Assignment(
                courseId = courseId,
                title = "Completion Test",
                dueDate = LocalDate.of(2026, 12, 25)
            )
        )

        val result = executeTool(
            ToolNames.MARK_ASSIGNMENT_COMPLETED,
            buildJsonObject {
                put("assignment_id", assignmentId)
                put("completed", true)
            }
        )

        assertTrue(result is ToolResult.Success)

        val updated = repository.getAssignment(assignmentId).first()

        assertTrue(updated?.isCompleted == true)
    }

    @Test
    fun invalidCourse_doesNotCreateAssignment() = runTest {
        repository.insertCourse(Course(name = "Valid Course"))

        val validation = validator.validate(
            ToolNames.CREATE_ASSIGNMENT,
            buildJsonObject {
                put("title", "Invalid Assignment")
                put("course_name", "Unknown Course")
                put("due_date", "2026-12-25")
            }
        )

        assertTrue(validation is ValidationResult.Invalid)

        val assignments = repository.getAssignments().first()

        assertTrue(assignments.isEmpty())
    }

    @Test
    fun invalidDate_doesNotCreateAssignment() = runTest {
        repository.insertCourse(Course(name = "Valid Course"))

        val validation = validator.validate(
            ToolNames.CREATE_ASSIGNMENT,
            buildJsonObject {
                put("title", "Invalid Date Assignment")
                put("course_name", "Valid Course")
                put("due_date", "not-a-date")
            }
        )

        assertTrue(validation is ValidationResult.Invalid)

        val assignments = repository.getAssignments().first()

        assertTrue(assignments.isEmpty())
    }
}
