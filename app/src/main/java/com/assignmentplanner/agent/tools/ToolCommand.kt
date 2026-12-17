package com.assignmentplanner.agent.tools

import com.assignmentplanner.data.local.entity.Assignment
import java.time.LocalDate

enum class StatusFilter { ALL, PENDING, COMPLETED }

/** A validated tool call: all names are already resolved to real database objects. */
sealed interface ToolCommand {
    val toolName: String

    data object GetCourses : ToolCommand {
        override val toolName: String = ToolNames.GET_COURSES
    }

    data class GetAssignments(
        val courseId: Long?,
        val status: StatusFilter,
        val dueBefore: LocalDate?,
        val dueAfter: LocalDate?
    ) : ToolCommand {
        override val toolName: String get() = ToolNames.GET_ASSIGNMENTS
    }

    data class CreateAssignment(
        val assignment: Assignment,
        val courseName: String
    ) : ToolCommand {
        override val toolName: String get() = ToolNames.CREATE_ASSIGNMENT
    }

    data class UpdateAssignment(
        val before: Assignment,
        val after: Assignment,
        val newCourseName: String?
    ) : ToolCommand {
        override val toolName: String get() = ToolNames.UPDATE_ASSIGNMENT
    }

    data class MarkCompleted(
        val assignment: Assignment,
        val completed: Boolean
    ) : ToolCommand {
        override val toolName: String get() = ToolNames.MARK_ASSIGNMENT_COMPLETED
    }
}