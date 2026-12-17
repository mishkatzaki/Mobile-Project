package com.assignmentplanner.agent.tools

object ToolNames {
    const val GET_COURSES = "get_courses"
    const val GET_ASSIGNMENTS = "get_assignments"
    const val CREATE_ASSIGNMENT = "create_assignment"
    const val UPDATE_ASSIGNMENT = "update_assignment"
    const val MARK_ASSIGNMENT_COMPLETED = "mark_assignment_completed"

    // Tools that must wait for the user's approval before they run.
    val NEEDS_CONFIRMATION: Set<String> = setOf(UPDATE_ASSIGNMENT)
}