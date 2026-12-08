package com.assignmentplanner.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.assignmentplanner.data.local.AppDatabase
import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.local.entity.Priority
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class RoomPlannerRepositoryIntegrationTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: RoomPlannerRepository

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
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndRetrieveAssignment_persistsThroughRepository() = runTest {
        val courseId = repository.insertCourse(
            Course(name = "Database Systems")
        )

        val assignment = Assignment(
            courseId = courseId,
            title = "Database Project",
            description = "Integration test",
            dueDate = LocalDate.of(2026, 12, 20),
            priority = Priority.HIGH
        )

        val assignmentId = repository.insertAssignment(assignment)

        val retrieved = repository.getAssignment(assignmentId).first()

        assertEquals(assignmentId, retrieved?.id)
        assertEquals("Database Project", retrieved?.title)
        assertEquals("Integration test", retrieved?.description)
        assertEquals(Priority.HIGH, retrieved?.priority)
    }

    @Test
    fun updateAssignment_persistsChangesThroughRepository() = runTest {
        val courseId = repository.insertCourse(
            Course(name = "Mobile Development")
        )

        val assignmentId = repository.insertAssignment(
            Assignment(
                courseId = courseId,
                title = "Original Title",
                dueDate = LocalDate.of(2026, 12, 20)
            )
        )

        val updated = Assignment(
            id = assignmentId,
            courseId = courseId,
            title = "Updated Title",
            description = "Updated description",
            dueDate = LocalDate.of(2026, 12, 25),
            priority = Priority.HIGH,
            isCompleted = true
        )

        repository.updateAssignment(updated)

        val retrieved = repository.getAssignment(assignmentId).first()

        assertEquals("Updated Title", retrieved?.title)
        assertEquals("Updated description", retrieved?.description)
        assertEquals(LocalDate.of(2026, 12, 25), retrieved?.dueDate)
        assertEquals(Priority.HIGH, retrieved?.priority)
        assertTrue(retrieved?.isCompleted == true)
    }

    @Test
    fun deleteAssignment_removesPersistedAssignmentThroughRepository() = runTest {
        val courseId = repository.insertCourse(
            Course(name = "Software Engineering")
        )

        val assignment = Assignment(
            courseId = courseId,
            title = "Temporary Assignment",
            dueDate = LocalDate.of(2026, 12, 20)
        )

        val assignmentId = repository.insertAssignment(assignment)

        repository.deleteAssignment(assignment.copy(id = assignmentId))

        val retrieved = repository.getAssignment(assignmentId).first()

        assertNull(retrieved)
    }
}
