import 'package:flutter/material.dart';
import 'course_channel.dart';

/// Shows the assignments that belong to one course.
/// The data comes from the Android app through [api].
class CourseDetailScreen extends StatefulWidget {
  const CourseDetailScreen({super.key, required this.api, required this.course});

  final CourseApi api;
  final Course course;

  @override
  State<CourseDetailScreen> createState() => _CourseDetailScreenState();
}

class _CourseDetailScreenState extends State<CourseDetailScreen> {
  late Future<List<Assignment>> _future;

  @override
  void initState() {
    super.initState();
    _future = widget.api.getAssignments(widget.course.name);
  }

  // Small colored dot to show the priority, nothing fancy.
  Color _priorityColor(String priority) {
    switch (priority) {
      case 'HIGH':
        return Colors.red;
      case 'LOW':
        return Colors.green;
      default:
        return Colors.orange;
    }
  }

  @override
  Widget build(BuildContext context) {
    final course = widget.course;
    return Scaffold(
      appBar: AppBar(
        title: Text(course.name),
      ),
      body: FutureBuilder<List<Assignment>>(
        future: _future,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            return Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Text(
                  'Could not load the assignments. Go back and try again.',
                  textAlign: TextAlign.center,
                ),
              ),
            );
          }
          final assignments = snapshot.data ?? [];
          if (assignments.isEmpty) {
            return const Center(
              child: Text('No assignments in this course yet.'),
            );
          }
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              for (final a in assignments)
                Card(
                  child: ListTile(
                    leading: Icon(Icons.circle, size: 12, color: _priorityColor(a.priority)),
                    title: Text(
                      a.title,
                      style: a.isCompleted
                          ? const TextStyle(decoration: TextDecoration.lineThrough)
                          : null,
                    ),
                    subtitle: Text('Due ${a.dueDate}  -  ${a.priority.toLowerCase()} priority'),
                    trailing: a.isCompleted
                        ? const Icon(Icons.check_circle, color: Colors.green)
                        : null,
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}
