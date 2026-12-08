package com.assignmentplanner.data.repository

import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import kotlinx.coroutines.flow.Flow

interface PlannerRepository {

    fun getAssignments(): Flow<List<Assignment>>

    fun getAssignment(id: Long): Flow<Assignment?>

    suspend fun insertAssignment(assignment: Assignment): Long

    suspend fun updateAssignment(assignment: Assignment)

    suspend fun deleteAssignment(assignment: Assignment)

    fun getCourses(): Flow<List<Course>>

    suspend fun insertCourse(course: Course): Long

    suspend fun updateCourse(course: Course)

    suspend fun deleteCourse(course: Course)

    suspend fun courseHasAssignments(courseId: Long): Boolean
}
