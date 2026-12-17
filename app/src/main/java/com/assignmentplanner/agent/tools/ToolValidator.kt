package com.assignmentplanner.agent.tools

import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import com.assignmentplanner.data.local.entity.Priority
import com.assignmentplanner.data.repository.PlannerRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.LocalDate
import java.time.format.DateTimeParseException

sealed interface ValidationResult {
    data class Valid(val command: ToolCommand) : ValidationResult
    /** [message] is sent back to the LLM so it can correct itself. */
    data class Invalid(val message: String) : ValidationResult
}

private class InvalidArgumentException(message: String) : Exception(message)

class ToolValidator(private val repository: PlannerRepository) {

    suspend fun validate(toolName: String, args: JsonObject?): ValidationResult {
        val a = args ?: JsonObject(emptyMap())
        return try {
            ValidationResult.Valid(
                when (toolName) {
                    ToolNames.GET_COURSES -> ToolCommand.GetCourses
                    ToolNames.GET_ASSIGNMENTS -> getAssignments(a)
                    ToolNames.CREATE_ASSIGNMENT -> createAssignment(a)
                    ToolNames.UPDATE_ASSIGNMENT -> updateAssignment(a)
                    ToolNames.MARK_ASSIGNMENT_COMPLETED -> markCompleted(a)
                    else -> throw InvalidArgumentException("Unknown tool '$toolName'.")
                }
            )
        } catch (e: InvalidArgumentException) {
            ValidationResult.Invalid(e.message ?: "Invalid arguments.")
        }
    }

    // ---- per-tool validation ----

    private suspend fun getAssignments(a: JsonObject): ToolCommand {
        val courseId = a.optString("course_name")?.let { findCourse(it).id }
        val status = a.optString("status")?.let { raw ->
            StatusFilter.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: throw InvalidArgumentException("status must be one of all, pending, completed, got '$raw'.")
        } ?: StatusFilter.ALL
        val dueBefore = a.optString("due_before")?.let { parseDate("due_before", it) }
        val dueAfter = a.optString("due_after")?.let { parseDate("due_after", it) }
        if (dueBefore != null && dueAfter != null && dueAfter.isAfter(dueBefore)) {
            throw InvalidArgumentException("due_after ($dueAfter) must not be later than due_before ($dueBefore).")
        }
        return ToolCommand.GetAssignments(courseId, status, dueBefore, dueAfter)
    }

    private suspend fun createAssignment(a: JsonObject): ToolCommand {
        val title = checkTitle(a.requireString("title"))
        val course = findCourse(a.requireString("course_name"))
        val dueDate = parseDate("due_date", a.requireString("due_date"))
        val description = checkDescription(a.optString("description").orEmpty())
        val priority = a.optPriority() ?: Priority.MEDIUM
        return ToolCommand.CreateAssignment(
            Assignment(
                courseId = course.id,
                title = title,
                description = description,
                dueDate = dueDate,
                priority = priority
            ),
            course.name
        )
    }

    private suspend fun updateAssignment(a: JsonObject): ToolCommand {
        val before = findAssignment(a.requireLong("assignment_id"))
        val newCourse = a.optString("course_name")?.let { findCourse(it) }
        val after = before.copy(
            title = a.optString("title")?.let(::checkTitle) ?: before.title,
            description = a.optString("description")?.let(::checkDescription) ?: before.description,
            dueDate = a.optString("due_date")?.let { parseDate("due_date", it) } ?: before.dueDate,
            priority = a.optPriority() ?: before.priority,
            courseId = newCourse?.id ?: before.courseId
        )
        if (after == before) {
            throw InvalidArgumentException(
                "Nothing to change. Provide at least one field whose value differs from the current one."
            )
        }
        return ToolCommand.UpdateAssignment(before, after, newCourse?.name)
    }

    private suspend fun markCompleted(a: JsonObject): ToolCommand {
        val assignment = findAssignment(a.requireLong("assignment_id"))
        return ToolCommand.MarkCompleted(assignment, a.optBoolean("completed") ?: true)
    }

    // ---- lookups ----

    private suspend fun findCourse(name: String): Course {
        val courses = repository.getCourses().first()
        return courses.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: throw InvalidArgumentException(
                "Unknown course '$name'. Available courses: ${courses.joinToString { it.name }.ifEmpty { "none" }}."
            )
    }

    private suspend fun findAssignment(id: Long): Assignment =
        repository.getAssignment(id).first()
            ?: throw InvalidArgumentException("No assignment with id $id. Call get_assignments to see valid ids.")

    // ---- field checks ----

    private fun checkTitle(title: String): String {
        if (title.length > MAX_TITLE) throw InvalidArgumentException("title must be at most $MAX_TITLE characters.")
        return title
    }

    private fun checkDescription(text: String): String {
        if (text.length > MAX_DESCRIPTION) {
            throw InvalidArgumentException("description must be at most $MAX_DESCRIPTION characters.")
        }
        return text
    }

    private fun parseDate(key: String, raw: String): LocalDate = try {
        LocalDate.parse(raw)
    } catch (e: DateTimeParseException) {
        throw InvalidArgumentException("$key must be a valid date in yyyy-MM-dd format, got '$raw'.")
    }

    private companion object {
        const val MAX_TITLE = 100
        const val MAX_DESCRIPTION = 1000
    }
}

// ---- JSON argument readers ----

private fun JsonObject.optString(key: String): String? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive
        ?: throw InvalidArgumentException("$key must be a string.")
    return primitive.content.trim().ifEmpty { null }
}

private fun JsonObject.requireString(key: String): String =
    optString(key) ?: throw InvalidArgumentException("$key is required.")

private fun JsonObject.requireLong(key: String): Long {
    val element = this[key]
    if (element == null || element is JsonNull) throw InvalidArgumentException("$key is required.")
    val content = (element as? JsonPrimitive)?.content
        ?: throw InvalidArgumentException("$key must be an integer.")
    // The model may send 7 or 7.0; both mean id 7.
    return content.toLongOrNull()
        ?: content.toDoubleOrNull()?.takeIf { it % 1.0 == 0.0 }?.toLong()
        ?: throw InvalidArgumentException("$key must be an integer, got '$content'.")
}

private fun JsonObject.optBoolean(key: String): Boolean? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    return (element as? JsonPrimitive)?.booleanOrNull
        ?: throw InvalidArgumentException("$key must be true or false.")
}

private fun JsonObject.optPriority(): Priority? {
    val raw = optString("priority") ?: return null
    return Priority.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
        ?: throw InvalidArgumentException("priority must be one of LOW, MEDIUM, HIGH, got '$raw'.")
}