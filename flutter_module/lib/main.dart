import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
// Shown when Android sends nothing, for example on Edge or Chrome.
const samples = {'Database': '2/4', 'Networks': '1/3', 'AI': '3/3'};

void main() => runApp(const ProgressApp());

class ProgressApp extends StatelessWidget {
  const ProgressApp({super.key});

  @override
  Widget build(BuildContext context) {
    // Android sends a route like: /progress?Math=2%2F5 (2 of 5 completed)
    final route = WidgetsBinding.instance.platformDispatcher.defaultRouteName;
    final sent = Uri.parse(route).queryParameters;
    final screen = ProgressScreen(courses: route == '/' ? samples : sent);

    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: ThemeData(colorSchemeSeed: Colors.indigo),
      onGenerateRoute: (_) => MaterialPageRoute(builder: (_) => screen),
      onGenerateInitialRoutes: (_) => [
        MaterialPageRoute(builder: (_) => screen),
      ],
    );
  }
}

class ProgressScreen extends StatelessWidget {
  const ProgressScreen({super.key, required this.courses});

  final Map<String, String> courses;

  Widget courseCard(String name, String value) {
    final parts = value.split('/');
    final done = int.parse(parts[0]);
    final total = int.parse(parts[1]);
    final progress = total == 0 ? 0.0 : done / total;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: 8,
          children: [
            Text(name, style: const TextStyle(fontSize: 18)),
            LinearProgressIndicator(value: progress, minHeight: 10),
            Text('$done of $total completed'),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        leading: BackButton(onPressed: () => SystemNavigator.pop()),
        title: const Text('My Progress'),
      ),
      body: courses.isEmpty
          ? const Center(child: Text('No courses yet.'))
          : ListView(
        padding: const EdgeInsets.all(16),
        children: [
          for (final course in courses.entries)
            courseCard(course.key, course.value),
        ],
      ),
    );
  }
}