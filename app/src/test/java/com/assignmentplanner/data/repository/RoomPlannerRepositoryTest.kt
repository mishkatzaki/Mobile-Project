package com.assignmentplanner.data.repository

import com.assignmentplanner.data.local.dao.AssignmentDao
import com.assignmentplanner.data.local.dao.CourseDao
import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.local.entity.Priority
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDate

class RoomPlannerRepositoryTest {

    private lateinit var courseDao: CourseDao
    private lateinit var assignmentDao: AssignmentDao
    private lateinit var repository: RoomPlannerRepository

    private val course = Course(id = 1L, name = "Database")
    private val assignment = Assignment(
        id = 10L,
        courseId = 1L,
        title = "Project",
        description = "Complete the project",
        dueDate = LocalDate.of(2026, 12, 20),
        priority = Priority.HIGH
    )

    @Before
    fun setUp() {
        courseDao = mock()
        assignmentDao = mock()
        repository = RoomPlannerRepository(courseDao, assignmentDao)
    }

    @Test
    fun getAssignments_returnsDaoFlow() = runTest {
        val expected = flowOf(listOf(assignment))
        whenever(assignmentDao.getAll()).thenReturn(expected)

        val result = repository.getAssignments()

        assertSame(expected, result)
        assertEquals(listOf(assignment), result.first())
        verify(assignmentDao).getAll()
    }

    @Test
    fun getAssignment_returnsDaoFlow() = runTest {
        val expected = flowOf(assignment)
        whenever(assignmentDao.getById(10L)).thenReturn(expected)

        val result = repository.getAssignment(10L)

        assertSame(expected, result)
        assertEquals(assignment, result.first())
        verify(assignmentDao).getById(10L)
    }

    @Test
    fun insertAssignment_returnsInsertedId() = runTest {
        whenever(assignmentDao.insert(assignment)).thenReturn(10L)

        val result = repository.insertAssignment(assignment)

        assertEquals(10L, result)
        verify(assignmentDao).insert(assignment)
    }

    @Test
    fun updateAssignment_delegatesToDao() = runTest {
        repository.updateAssignment(assignment)

        verify(assignmentDao).update(assignment)
    }

    @Test
    fun deleteAssignment_delegatesToDao() = runTest {
        repository.deleteAssignment(assignment)

        verify(assignmentDao).delete(assignment)
    }

    @Test
    fun getCourses_returnsDaoFlow() = runTest {
        val expected = flowOf(listOf(course))
        whenever(courseDao.getAll()).thenReturn(expected)

        val result = repository.getCourses()

        assertSame(expected, result)
        assertEquals(listOf(course), result.first())
        verify(courseDao).getAll()
    }

    @Test
    fun insertCourse_returnsInsertedId() = runTest {
        whenever(courseDao.insert(course)).thenReturn(1L)

        val result = repository.insertCourse(course)

        assertEquals(1L, result)
        verify(courseDao).insert(course)
    }

    @Test
    fun updateCourse_delegatesToDao() = runTest {
        repository.updateCourse(course)

        verify(courseDao).update(course)
    }

    @Test
    fun deleteCourse_delegatesToDao() = runTest {
        repository.deleteCourse(course)

        verify(courseDao).delete(course)
    }

    @Test
    fun courseHasAssignments_returnsTrueWhenCountIsPositive() = runTest {
        whenever(assignmentDao.countByCourse(1L)).thenReturn(3)

        val result = repository.courseHasAssignments(1L)

        assertTrue(result)
        verify(assignmentDao).countByCourse(1L)
    }

    @Test
    fun courseHasAssignments_returnsFalseWhenCountIsZero() = runTest {
        whenever(assignmentDao.countByCourse(1L)).thenReturn(0)

        val result = repository.courseHasAssignments(1L)

        assertFalse(result)
        verify(assignmentDao).countByCourse(1L)
    }
}
