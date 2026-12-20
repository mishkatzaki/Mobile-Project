import 'package:flutter/services.dart';

/// Simple course model used by the Flutter screens.
class Course {
  const Course({required this.id, required this.name});

  final int id;
  final String name;

  factory Course.fromMap(Map<Object?, Object?> map) {
    return Course(
      id: (map['id'] as num?)?.toInt() ?? 0,
      name: (map['name'] as String?) ?? '',
    );
  }
}

/// Talks to the Android side over a MethodChannel.
///
/// The channel is stored in a field so tests can replace it with a fake
/// (MethodChannel.can be mocked with TestDefaultBinaryMessenger).
class CourseApi {
  CourseApi({MethodChannel? channel}) : channel = channel ?? _channel;

  final MethodChannel channel;

  static const _channel = MethodChannel('com.assignmentplanner/courses');

  /// Loads the course list from the Android Room database.
  Future<List<Course>> getCourses() async {
    final result = await channel.invokeListMethod<Map>('getCourses');
    if (result == null) return [];
    return result.map(Course.fromMap).toList();
  }

  /// Creates a course and returns its new id.
  /// Throws an Exception with the Android error message if it fails.
  Future<int> createCourse(String name) async {
    final id = await channel.invokeMethod<int>('createCourse', name);
    return id ?? 0;
  }

  /// Loads one course's assignments from the Android app, sorted by due date.
  Future<List<Assignment>> getAssignments(String courseName) async {
    final result =
        await channel.invokeListMethod<Map>('getAssignments', courseName);
    if (result == null) return [];
    return result.map(Assignment.fromMap).toList();
  }
}

/// A shortened version of the Android Assignment entity, only what the
/// courses screen needs to show.
class Assignment {
  const Assignment({
    required this.id,
    required this.title,
    required this.dueDate,
    required this.priority,
    required this.isCompleted,
  });

  final int id;
  final String title;
  final String dueDate; // yyyy-MM-dd as a plain string
  final String priority; // LOW, MEDIUM or HIGH
  final bool isCompleted;

  factory Assignment.fromMap(Map<Object?, Object?> map) {
    return Assignment(
      id: (map['id'] as num?)?.toInt() ?? 0,
      title: (map['title'] as String?) ?? '',
      dueDate: (map['dueDate'] as String?) ?? '',
      priority: (map['priority'] as String?) ?? 'MEDIUM',
      isCompleted: (map['isCompleted'] as bool?) ?? false,
    );
  }
}
