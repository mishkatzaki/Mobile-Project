import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'course_channel.dart';
import 'course_detail_screen.dart';

/// Courses screen, the Flutter version of the native Courses page.
/// The list comes from the Android app through [api].
class CoursesScreen extends StatefulWidget {
  const CoursesScreen({super.key, required this.api});

  final CourseApi api;

  @override
  State<CoursesScreen> createState() => _CoursesScreenState();
}

class _CoursesScreenState extends State<CoursesScreen> {
  late Future<List<Course>> _future;
  final _nameController = TextEditingController();
  String? _error;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _future = widget.api.getCourses();
  }

  void _reload() {
    setState(() {
      _future = widget.api.getCourses();
    });
  }

  Future<void> _addCourse() async {
    final name = _nameController.text.trim();
    if (name.isEmpty) {
      setState(() => _error = 'Enter a course name.');
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await widget.api.createCourse(name);
      if (!mounted) return;
      Navigator.of(context).pop();
      _nameController.clear();
      _reload();
    } on PlatformException catch (e) {
      setState(() => _error = e.message ?? 'Could not save the course.');
    } finally {
      setState(() => _saving = false);
    }
  }

  void _showAddDialog() {
    setState(() {
      _nameController.clear();
      _error = null;
    });
    showDialog(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Add Course'),
        content: TextField(
          controller: _nameController,
          autofocus: true,
          maxLines: 1,
          decoration: InputDecoration(
            labelText: 'Course name',
            errorText: _error,
          ),
          onChanged: (_) {
            if (_error != null) setState(() => _error = null);
          },
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: _saving ? null : _addCourse,
            child: Text(_saving ? 'Saving...' : 'Save'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        leading: BackButton(onPressed: () => SystemNavigator.pop()),
        title: const Text('Courses'),
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _showAddDialog,
        label: const Text('Add Course'),
        icon: const Icon(Icons.add),
      ),
      body: FutureBuilder<List<Course>>(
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
                  'Could not load courses. Go back and try again.',
                  textAlign: TextAlign.center,
                ),
              ),
            );
          }
          final courses = snapshot.data ?? [];
          if (courses.isEmpty) {
            return const Center(child: Text('No courses yet. Add your first course.'));
          }
          return ListView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 96),
            children: [
              for (final course in courses)
                Card(
                  child: ListTile(
                    leading: const Icon(Icons.menu_book_outlined),
                    title: Text(course.name),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () {
                      Navigator.of(context).push(
                        MaterialPageRoute(
                          builder: (_) => CourseDetailScreen(
                            api: widget.api,
                            course: course,
                          ),
                        ),
                      );
                    },
                  ),
                ),
            ],
          );
        },
      ),
    );
  }

  @override
  void dispose() {
    _nameController.dispose();
    super.dispose();
  }
}
