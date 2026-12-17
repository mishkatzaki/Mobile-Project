package com.assignmentplanner.agent.tools

import com.assignmentplanner.agent.llm.FunctionDeclaration
import com.assignmentplanner.agent.llm.Tool
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object ToolDefinitions {

    private fun schema(properties: Map<String, JsonObject>, required: List<String> = emptyList()) =
        buildJsonObject {
            put("type", "object")
            put("properties", JsonObject(properties))
            if (required.isNotEmpty()) put("required", JsonArray(required.map { JsonPrimitive(it) }))
        }

    private fun string(description: String, enum: List<String>? = null) = buildJsonObject {
        put("type", "string")
        put("description", description)
        if (enum != null) put("enum", JsonArray(enum.map { JsonPrimitive(it) }))
    }

    private fun integer(description: String) = buildJsonObject {
        put("type", "integer")
        put("description", description)
    }

    private fun boolean(description: String) = buildJsonObject {
        put("type", "boolean")
        put("description", description)
    }

    private val priorities = listOf("LOW", "MEDIUM", "HIGH")

    val getCourses = FunctionDeclaration(
        name = ToolNames.GET_COURSES,
        description = "List all courses. Use it to find the valid course names.",
        parameters = null // no arguments
    )

    val getAssignments = FunctionDeclaration(
        name = ToolNames.GET_ASSIGNMENTS,
        description = "List assignments, optionally filtered. Returns id, title, course, due date, priority and completion status.",
        parameters = schema(
            mapOf(
                "course_name" to string("Only assignments of this course."),
                "status" to string("Completion filter. Defaults to all.", listOf("all", "pending", "completed")),
                "due_before" to string("Only assignments due on or before this date (yyyy-MM-dd)."),
                "due_after" to string("Only assignments due on or after this date (yyyy-MM-dd).")
            )
        )
    )

    val createAssignment = FunctionDeclaration(
        name = ToolNames.CREATE_ASSIGNMENT,
        description = "Create a new assignment in an existing course.",
        parameters = schema(
            mapOf(
                "title" to string("Short title of the assignment."),
                "course_name" to string("Name of an existing course."),
                "due_date" to string("Due date in yyyy-MM-dd format."),
                "description" to string("Optional details."),
                "priority" to string("Defaults to MEDIUM.", priorities)
            ),
            required = listOf("title", "course_name", "due_date")
        )
    )

    val updateAssignment = FunctionDeclaration(
        name = ToolNames.UPDATE_ASSIGNMENT,
        description = "Change fields of an existing assignment. Include only the fields that should change. Requires user confirmation.",
        parameters = schema(
            mapOf(
                "assignment_id" to integer("Id returned by get_assignments."),
                "title" to string("New title."),
                "description" to string("New description."),
                "due_date" to string("New due date in yyyy-MM-dd format."),
                "priority" to string("New priority.", priorities),
                "course_name" to string("Move the assignment to this existing course.")
            ),
            required = listOf("assignment_id")
        )
    )

    val markAssignmentCompleted = FunctionDeclaration(
        name = ToolNames.MARK_ASSIGNMENT_COMPLETED,
        description = "Mark an assignment as completed, or as not completed again.",
        parameters = schema(
            mapOf(
                "assignment_id" to integer("Id returned by get_assignments."),
                "completed" to boolean("true to complete, false to reopen. Defaults to true.")
            ),
            required = listOf("assignment_id")
        )
    )

    val tool = Tool(
        listOf(getCourses, getAssignments, createAssignment, updateAssignment, markAssignmentCompleted)
    )
}