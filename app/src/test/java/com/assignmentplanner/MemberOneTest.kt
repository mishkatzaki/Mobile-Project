
package com.assignmentplanner

import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.repository.PlannerRepository
import com.assignmentplanner.presentation.assistant.*
import com.assignmentplanner.presentation.home.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class MemberOneTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun sendsOnceAndDisplaysActionResult() = runTest(dispatcher) {
        val response = CompletableDeferred<Reply>()
        val vm = AssistantViewModel(AssistantService { response.await() })

        vm.send("  ")
        assertTrue(vm.uiState.value.turns.isEmpty())

        vm.edit("  Upcoming deadlines  ")
        vm.send()
        vm.send("duplicate")

        assertTrue(vm.uiState.value.loading)
        assertEquals("Upcoming deadlines", vm.uiState.value.turns.single().request)

        vm.edit("next question")
        response.complete(Reply("Deadlines", "Math tomorrow"))
        runCurrent()

        assertFalse(vm.uiState.value.loading)
        assertEquals("Math tomorrow", vm.uiState.value.turns.single().reply?.result)
        assertEquals("next question", vm.uiState.value.draft)
    }

    @Test
    fun retriesFailedTurnWithoutDuplicatingIt() = runTest(dispatcher) {
        var calls = 0

        val vm = AssistantViewModel(AssistantService {
            if (++calls == 1) error("offline")
            Reply("Ready")
        })

        vm.send("Hello")
        runCurrent()

        assertTrue(vm.uiState.value.failed)

        vm.retry()
        runCurrent()

        assertFalse(vm.uiState.value.failed)
        assertEquals("Ready", vm.uiState.value.turns.single().reply?.text)
    }

    @Test
    fun homeFiltersCompletedAssignmentsAndClearsFilters() = runTest(dispatcher) {
        val repo = FakePlannerRepository()

        val assignments = repo.getAssignments().first()
        val completed = assignments.first { it.isCompleted }

        val vm = HomeViewModel(repo)

        vm.setCourseFilter(completed.courseId)
        vm.setStatusFilter(StatusFilter.COMPLETED)

        val filtered = vm.uiState.first { !it.isLoading }

        assertEquals(
            assignments.filter {
                it.courseId == completed.courseId && it.isCompleted
            }.toSet(),
            filtered.items.map { it.assignment }.toSet()
        )

        vm.clearFilters()

        val all = vm.uiState.first { !it.isFiltered }

        assertEquals(assignments.size, all.items.size)
        assertEquals(
            all.items.map { it.assignment.dueDate }.sorted(),
            all.items.map { it.assignment.dueDate }
        )
    }
}

private class FakePlannerRepository : PlannerRepository {

    private val courses = listOf(
        Course(id = 1, name = "Mathematics"),
        Course(id = 2, name = "Computer Science")
    )

    private val assignments = listOf(
        Assignment(
            id = 1,
            courseId = 1,
            title = "Math Homework",
            dueDate = LocalDate.of(2026, 12, 20),
            isCompleted = true
        ),
        Assignment(
            id = 2,
            courseId = 1,
            title = "Math Project",
            dueDate = LocalDate.of(2026, 12, 25),
            isCompleted = false
        ),
        Assignment(
            id = 3,
            courseId = 2,
            title = "Programming Assignment",
            dueDate = LocalDate.of(2026, 12, 18),
            isCompleted = true
        ),
        Assignment(
            id = 4,
            courseId = 2,
            title = "Database Project",
            dueDate = LocalDate.of(2026, 12, 22),
            isCompleted = false
        )
    )

    private val assignmentsFlow = MutableStateFlow(assignments)
    private val coursesFlow = MutableStateFlow(courses)

    override fun getAssignments(): Flow<List<Assignment>> = assignmentsFlow

    override fun getAssignment(id: Long): Flow<Assignment?> =
        MutableStateFlow(assignments.find { it.id == id })

    override suspend fun insertAssignment(assignment: Assignment): Long =
        throw UnsupportedOperationException("Not needed in this test")

    override suspend fun updateAssignment(assignment: Assignment) =
        throw UnsupportedOperationException("Not needed in this test")

    override suspend fun deleteAssignment(assignment: Assignment) =
        throw UnsupportedOperationException("Not needed in this test")

    override fun getCourses(): Flow<List<Course>> = coursesFlow

    override suspend fun insertCourse(course: Course): Long =
        throw UnsupportedOperationException("Not needed in this test")

    override suspend fun updateCourse(course: Course) =
        throw UnsupportedOperationException("Not needed in this test")

    override suspend fun deleteCourse(course: Course) =
        throw UnsupportedOperationException("Not needed in this test")

    override suspend fun courseHasAssignments(courseId: Long): Boolean =
        assignments.any { it.courseId == courseId }
}
