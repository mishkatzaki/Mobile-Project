package com.assignmentplanner.presentation.flutter

import android.content.Context
import android.net.Uri
import android.os.Bundle
import com.assignmentplanner.PlannerApplication
import com.assignmentplanner.data.local.entity.Course
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Opens the Flutter courses screen and connects it to the repository
 * over a MethodChannel. The channel is the "data layer" between the
 * two projects, so the Flutter code never touches Room directly.
 */
fun openCourses(context: Context) {
    val route = Uri.Builder().path("/courses").build().toString()
    context.startActivity(
        FlutterActivity.NewEngineIntentBuilder(CoursesFlutterActivity::class.java)
            .initialRoute(route)
            .build(context)
    )
}

/** A FlutterActivity that registers the courses MethodChannel. */
class CoursesFlutterActivity : FlutterActivity() {

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val app = applicationContext as PlannerApplication
        registerCourseChannel(flutterEngine, app.repository)
    }
}

/** MethodChannel handlers registered when the courses screen starts. */
fun registerCourseChannel(engine: FlutterEngine, repository: com.assignmentplanner.data.repository.PlannerRepository) {
    val channel = MethodChannel(
        engine.dartExecutor.binaryMessenger,
        "com.assignmentplanner/courses"
    )
    val scope = CoroutineScope(Dispatchers.IO)

    channel.setMethodCallHandler { call, result ->
        scope.launch {
            try {
                when (call.method) {
                    "getCourses" -> {
                        val courses = repository.getCourses().first()
                        val payload = courses.map { course ->
                            mapOf("id" to course.id, "name" to course.name)
                        }
                        withContext(Dispatchers.Main) { result.success(payload) }
                    }

                    "getAssignments" -> {
                        // Flutter sends the course name; we match it like the
                        // agent tools do (case-insensitive) and return that
                        // course's assignments sorted by due date.
                        val courseName = call.arguments<String>()?.trim().orEmpty()
                        val courses = repository.getCourses().first()
                        val course = courses.firstOrNull {
                            it.name.equals(courseName, ignoreCase = true)
                        }
                        if (course == null) {
                            withContext(Dispatchers.Main) {
                                result.error("no_course", "Course '$courseName' was not found.", null)
                            }
                        } else {
                            val assignments = repository.getAssignments().first()
                                .filter { it.courseId == course.id }
                                .sortedWith(compareBy({ it.dueDate }, { it.id }))
                            val payload = assignments.map { a ->
                                mapOf(
                                    "id" to a.id,
                                    "title" to a.title,
                                    "dueDate" to a.dueDate.toString(),
                                    "priority" to a.priority.name,
                                    "isCompleted" to a.isCompleted,
                                )
                            }
                            withContext(Dispatchers.Main) { result.success(payload) }
                        }
                    }

                    "createCourse" -> {
                        val name = call.arguments<String>()?.trim().orEmpty()
                        if (name.isEmpty()) {
                            withContext(Dispatchers.Main) {
                                result.error("bad_name", "Course name cannot be empty.", null)
                            }
                        } else {
                            val newId = repository.insertCourse(Course(name = name))
                            withContext(Dispatchers.Main) { result.success(newId.toInt()) }
                        }
                    }

                    else -> withContext(Dispatchers.Main) {
                        result.notImplemented()
                    }
                }
            } catch (error: Exception) {
                withContext(Dispatchers.Main) {
                    result.error("db_error", "Could not reach the database.", error.message)
                }
            }
        }
    }
}
