package com.assignmentplanner.agent.tools

import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.repository.PlannerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Runs validated commands. All data access goes through [PlannerRepository], never the DAOs. */
class ToolExecutor(private val repository: PlannerRepository) {

    suspend fun execute(command: ToolCommand): ToolResult = try {
        when (command) {
            ToolCommand.GetCourses -> getCourses()
            is ToolCommand.GetAssignments -> getAssignments(command)
            is ToolCommand.CreateAssignment -> create(command)
            is ToolCommand.UpdateAssignment -> update(command)
            is ToolCommand.MarkCompleted -> markCompleted(command)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ToolResult.Failure("The operation failed: ${e.message ?: e::class.simpleName}")
    }

    private suspend fun getCourses(): ToolResult {
        val courses = repository.getCourses().first()
        return ToolResult.Success(
            message = if (courses.isEmpty()) "There are no courses yet." else "Found ${courses.size} course(s).",
            data = buildJsonObject {
                put("courses", buildJsonArray { courses.forEach { add(it.name) } })
            }
        )
    }

    private suspend fun getAssignments(command: ToolCommand.GetAssignments): ToolResult {
        val courseNames = repository.getCourses().first().associate { it.id to it.name }
        val matches = repository.getAssignments().first()
            .filter { command.courseId == null || it.courseId == command.courseId }
            .filter {
                when (command.status) {
                    StatusFilter.ALL -> true
                    StatusFilter.PENDING -> !it.isCompleted
                    StatusFilter.COMPLETED -> it.isCompleted
                }
            }
            .filter { command.dueBefore == null || !it.dueDate.isAfter(command.dueBefore) }
            .filter { command.dueAfter == null || !it.dueDate.isBefore(command.dueAfter) }
            .sortedWith(compareBy({ it.dueDate }, { it.id }))

        val shown = matches.take(MAX_RESULTS)
        val message = when {
            matches.isEmpty() -> "No assignments match."
            matches.size > MAX_RESULTS -> "Found ${matches.size} assignments, showing the first $MAX_RESULTS."
            else -> "Found ${matches.size} assignment(s)."
        }
        return ToolResult.Success(
            message = message,
            data = buildJsonObject {
                put("count", matches.size)
                put("assignments", buildJsonArray {
                    shown.forEach { add(it.toJson(courseNames[it.courseId] ?: "Unknown course")) }
                })
            }
        )
    }

    private suspend fun create(command: ToolCommand.CreateAssignment): ToolResult {
        val id = repository.insertAssignment(command.assignment)
        val a = command.assignment
        return ToolResult.Success(
            message = "Created \"${a.title}\" (id $id) in ${command.courseName}, due ${a.dueDate}.",
            data = buildJsonObject {
                put("id", id)
                put("title", a.title)
                put("course", command.courseName)
                put("due_date", a.dueDate.toString())
            }
        )
    }

    private suspend fun update(command: ToolCommand.UpdateAssignment): ToolResult {
        // The assignment may have been removed while the user was confirming.
        repository.getAssignment(command.before.id).first()
            ?: return ToolResult.Failure("Assignment ${command.before.id} no longer exists.")
        repository.updateAssignment(command.after)
        return ToolResult.Success("Updated \"${command.before.title}\": ${command.changes().joinToString("; ")}.")
    }

    private suspend fun markCompleted(command: ToolCommand.MarkCompleted): ToolResult {
        val current = repository.getAssignment(command.assignment.id).first()
            ?: return ToolResult.Failure("Assignment ${command.assignment.id} no longer exists.")
        val title = current.title
        if (current.isCompleted == command.completed) {
            val state = if (command.completed) "completed" else "not completed"
            return ToolResult.Success("\"$title\" was already $state. No change made.")
        }
        repository.updateAssignment(current.copy(isCompleted = command.completed))
        return ToolResult.Success(
            if (command.completed) "Marked \"$title\" as completed." else "Marked \"$title\" as not completed."
        )
    }

    private fun Assignment.toJson(courseName: String): JsonObject = buildJsonObject {
        put("id", id)
        put("title", title)
        put("course", courseName)
        put("due_date", dueDate.toString())
        put("priority", priority.name)
        put("completed", isCompleted)
        if (description.isNotEmpty()) put("description", description)
    }

    private companion object {
        const val MAX_RESULTS = 50
    }
}