package com.assignmentplanner.agent.tools

fun ToolCommand.UpdateAssignment.changes(): List<String> = buildList {
    if (after.title != before.title) add("title: \"${before.title}\" → \"${after.title}\"")
    if (after.description != before.description) add("description changed")
    if (after.dueDate != before.dueDate) add("due date: ${before.dueDate} → ${after.dueDate}")
    if (after.priority != before.priority) add("priority: ${before.priority} → ${after.priority}")
    if (after.courseId != before.courseId) add("course → ${newCourseName ?: "course #${after.courseId}"}")
}

fun ToolCommand.describe(): String = when (this) {
    ToolCommand.GetCourses -> "List courses"
    is ToolCommand.GetAssignments -> "List assignments"
    is ToolCommand.CreateAssignment ->
        "Create \"${assignment.title}\" in $courseName, due ${assignment.dueDate}"
    is ToolCommand.UpdateAssignment ->
        "Update \"${before.title}\": ${changes().joinToString("; ")}"
    is ToolCommand.MarkCompleted ->
        if (completed) "Mark \"${assignment.title}\" as completed"
        else "Mark \"${assignment.title}\" as not completed"
}