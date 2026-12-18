package com.assignmentplanner.presentation.home

import android.content.Context
import android.net.Uri
import com.assignmentplanner.data.local.entity.Assignment
import com.assignmentplanner.data.local.entity.Course
import io.flutter.embedding.android.FlutterActivity

fun openProgress(context: Context, courses: List<Course>, assignments: List<Assignment>) {
    val route = Uri.Builder().path("/progress")
    for (course in courses) {
        val items = assignments.filter { it.courseId == course.id }
        val done = items.count { it.isCompleted }
        route.appendQueryParameter(course.name, "$done/${items.size}")
    }
    context.startActivity(
        FlutterActivity.withNewEngine()
            .initialRoute(route.build().toString())
            .build(context)
    )
}