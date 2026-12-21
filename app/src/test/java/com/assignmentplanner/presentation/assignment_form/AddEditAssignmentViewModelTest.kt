package com.assignmentplanner.presentation.assignment_form

import com.assignmentplanner.MainDispatcherRule
import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.local.entity.Priority
import com.assignmentplanner.data.repository.PlannerRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDate

class AddEditAssignmentViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var repository: PlannerRepository
    private lateinit var viewModel: AddEditAssignmentViewModel

    @Before
    fun setUp() {
        repository = mock()
        viewModel = AddEditAssignmentViewModel(repository)
    }

    @Test
    fun onTitleChange_updatesTitleAndClearsTitleError() {
        viewModel.save {}

        assertEquals("Title is required", viewModel.uiState.value.titleError)

        viewModel.onTitleChange("Database Project")

        assertEquals("Database Project", viewModel.uiState.value.title)
        assertNull(viewModel.uiState.value.titleError)
    }

    @Test
    fun onCourseSelected_updatesCourseAndClearsCourseError() {
        viewModel.save {}

        assertEquals("Please select a course", viewModel.uiState.value.courseError)

        viewModel.onCourseSelected(5L)

        assertEquals(5L, viewModel.uiState.value.courseId)
        assertNull(viewModel.uiState.value.courseError)
    }

    @Test
    fun onDueDateTextChange_parsesValidDate() {
        val date = LocalDate.of(2026, 12, 20)

        viewModel.onDueDateTextChange("2026-12-20")

        assertEquals("2026-12-20", viewModel.uiState.value.dueDateText)
        assertEquals(date, viewModel.uiState.value.dueDate)
        assertNull(viewModel.uiState.value.dueDateError)
    }

    @Test
    fun onDueDateTextChange_invalidDateSetsDueDateToNull() {
        viewModel.onDueDateTextChange("2026-02-30")

        assertEquals("2026-02-30", viewModel.uiState.value.dueDateText)
        assertNull(viewModel.uiState.value.dueDate)
    }

    @Test
    fun onDescriptionPriorityAndCompletedChange_updatesState() {
        viewModel.onDescriptionChange("Complete the project report")
        viewModel.onPriorityChange(Priority.HIGH)
        viewModel.onCompletedChange(true)

        val state = viewModel.uiState.value

        assertEquals("Complete the project report", state.description)
        assertEquals(Priority.HIGH, state.priority)
        assertEquals(true, state.isCompleted)
    }

    @Test
    fun save_blankTitle_setsTitleError() {
        viewModel.save {}

        assertEquals("Title is required", viewModel.uiState.value.titleError)
    }

    @Test
    fun save_missingCourse_setsCourseError() {
        viewModel.onTitleChange("Valid Assignment")
        viewModel.onDueDateTextChange("2026-12-20")

        viewModel.save {}

        assertEquals("Please select a course", viewModel.uiState.value.courseError)
    }

    @Test
    fun save_missingDueDate_setsDueDateError() {
        viewModel.onTitleChange("Valid Assignment")
        viewModel.onCourseSelected(1L)

        viewModel.save {}

        assertEquals("Due date is required", viewModel.uiState.value.dueDateError)
    }

    @Test
    fun save_invalidDueDate_setsDueDateError() {
        viewModel.onTitleChange("Valid Assignment")
        viewModel.onCourseSelected(1L)
        viewModel.onDueDateTextChange("not-a-date")

        viewModel.save {}

        assertEquals(
            "Use the format YYYY-MM-DD, with - between year, month and day (e.g. 2026-12-31)",
            viewModel.uiState.value.dueDateError
        )
    }

    @Test
    fun save_pastDueDateForNewAssignment_setsDueDateError() {
        viewModel.onTitleChange("Valid Assignment")
        viewModel.onCourseSelected(1L)
        viewModel.onDueDateTextChange("2020-01-01")

        viewModel.save {}

        assertEquals(
            "Due date cannot be in the past",
            viewModel.uiState.value.dueDateError
        )
    }


    @Test
    fun save_validAssignment_insertsAssignmentAndCallsCallback() = runTest(mainDispatcherRule.testDispatcher) {
        val course = Course(id = 1L, name = "Database")
        whenever(repository.getCourses()).thenReturn(flowOf(listOf(course)))
        whenever(repository.insertAssignment(org.mockito.kotlin.any())).thenReturn(25L)

        viewModel.loadAssignment(null)
        advanceUntilIdle()

        viewModel.onTitleChange("Database Project")
        viewModel.onCourseSelected(1L)
        val dueDate = LocalDate.now().plusDays(7) // must stay in the future: new assignments reject past dates
        viewModel.onDueDateTextChange(dueDate.toString())
        viewModel.onDescriptionChange("Complete database project")
        viewModel.onPriorityChange(Priority.HIGH)

        var callbackCalled = false

        viewModel.save {
            callbackCalled = true
        }
        advanceUntilIdle()

        val expected = Assignment(
            id = 0L,
            courseId = 1L,
            title = "Database Project",
            description = "Complete database project",
            dueDate = dueDate,
            priority = Priority.HIGH,
            isCompleted = false
        )

        verify(repository).insertAssignment(expected)
        assertEquals(true, callbackCalled)
    }


    @Test
    fun save_existingAssignment_updatesAssignmentAndPreservesId() = runTest(mainDispatcherRule.testDispatcher) {
        val course = Course(id = 1L, name = "Database")
        val existing = Assignment(
            id = 42L,
            courseId = 1L,
            title = "Old Title",
            description = "Old description",
            dueDate = LocalDate.of(2026, 12, 20),
            priority = Priority.MEDIUM
        )

        whenever(repository.getCourses()).thenReturn(flowOf(listOf(course)))
        whenever(repository.getAssignment(42L)).thenReturn(flowOf(existing))

        viewModel.loadAssignment(42L)
        advanceUntilIdle()

        viewModel.onTitleChange("Updated Project")
        viewModel.onDescriptionChange("Updated description")

        var callbackCalled = false

        viewModel.save {
            callbackCalled = true
        }
        advanceUntilIdle()

        val expected = existing.copy(
            title = "Updated Project",
            description = "Updated description"
        )

        verify(repository).updateAssignment(expected)
        assertEquals(true, callbackCalled)
    }

}
