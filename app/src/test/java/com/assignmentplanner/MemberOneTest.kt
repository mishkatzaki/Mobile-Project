package com.assignmentplanner

import com.assignmentplanner.presentation.assistant.*
import com.assignmentplanner.presentation.home.*
import com.assignmentplanner.data.repository.InMemoryPlannerRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MemberOneTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun teardown() { Dispatchers.resetMain() }

    @Test fun sendsOnceAndDisplaysActionResult() = runTest(dispatcher) {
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

    @Test fun retriesFailedTurnWithoutDuplicatingIt() = runTest(dispatcher) {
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

    @Test fun homeFiltersCompletedAssignmentsAndClearsFilters() = runTest(dispatcher) {
        val repo = InMemoryPlannerRepository
        val assignments = repo.getAssignments().first()
        val completed = assignments.first { it.isCompleted }
        val vm = HomeViewModel(repo)
        vm.setCourseFilter(completed.courseId)
        vm.setStatusFilter(StatusFilter.COMPLETED)
        val filtered = vm.uiState.first { !it.isLoading }
        assertEquals(assignments.filter { it.courseId == completed.courseId && it.isCompleted }.toSet(),
            filtered.items.map { it.assignment }.toSet())
        vm.clearFilters()
        val all = vm.uiState.first { !it.isFiltered }
        assertEquals(assignments.size, all.items.size)
        assertEquals(all.items.map { it.assignment.dueDate }.sorted(), all.items.map { it.assignment.dueDate })
    }
}
