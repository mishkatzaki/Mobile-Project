import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_module/course_channel.dart';
import 'package:flutter_module/courses_screen.dart';
import 'package:flutter_module/main.dart';

Widget makeScreen(CourseApi api) => MaterialApp(home: CoursesScreen(api: api));

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const channel = MethodChannel('com.assignmentplanner/courses');
  final messenger = TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  testWidgets('shows the courses that android sends', (tester) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      return [
        {'id': 1, 'name': 'Calculus 101'},
        {'id': 2, 'name': 'Networks'},
      ];
    });

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    expect(find.text('Calculus 101'), findsOneWidget);
    expect(find.text('Networks'), findsOneWidget);
    expect(find.text('Courses'), findsOneWidget);
  });

  testWidgets('shows an empty message when there are no courses', (tester) async {
    messenger.setMockMethodCallHandler(channel, (call) async => []);

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    expect(find.text('No courses yet. Add your first course.'), findsOneWidget);
  });

  testWidgets('adding a course calls createCourse and refreshes the list', (tester) async {
    final savedNames = <String>[];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getCourses') {
        return [
          for (var i = 0; i < savedNames.length; i++)
            {'id': i + 1, 'name': savedNames[i]},
        ];
      }
      if (call.method == 'createCourse') {
        savedNames.add(call.arguments as String);
        return savedNames.length;
      }
      return null;
    });

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Add Course').first);
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), 'Physics 201');
    await tester.tap(find.text('Save'));
    await tester.pumpAndSettle();

    expect(find.text('Physics 201'), findsOneWidget);
  });

  testWidgets('an empty name shows an error and does not call createCourse', (tester) async {
    var createCalled = false;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'createCourse') {
        createCalled = true;
        throw PlatformException(code: 'bad_name', message: 'Course name cannot be empty.');
      }
      return [];
    });

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Add Course').first);
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), '   ');
    await tester.tap(find.text('Save'));
    await tester.pumpAndSettle();

    expect(createCalled, isFalse);
  });

  testWidgets('a database error shows a friendly message', (tester) async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      throw PlatformException(code: 'db_error', message: 'boom');
    });

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    expect(
      find.text('Could not load courses. Go back and try again.'),
      findsOneWidget,
    );
  });

  testWidgets('tapping a course opens its assignments', (tester) async {
    final names = ['Networks'];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getCourses') {
        return [for (var i = 0; i < names.length; i++) {'id': i + 1, 'name': names[i]}];
      }
      if (call.method == 'getAssignments') {
        return [
          {'id': 7, 'title': 'HW 2', 'dueDate': '2026-12-30', 'priority': 'HIGH', 'isCompleted': false},
          {'id': 3, 'title': 'Lab report', 'dueDate': '2026-12-25', 'priority': 'LOW', 'isCompleted': true},
        ];
      }
      return null;
    });

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Networks'));
    await tester.pumpAndSettle();

    expect(find.text('HW 2'), findsOneWidget);
    expect(find.text('Lab report'), findsOneWidget);
    expect(find.text('Due 2026-12-30  -  high priority'), findsOneWidget);
    expect(find.byIcon(Icons.check_circle), findsOneWidget);
  });

  testWidgets('a course with no assignments shows an empty message', (tester) async {
    final names = ['Math'];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getCourses') {
        return [for (var i = 0; i < names.length; i++) {'id': i + 1, 'name': names[i]}];
      }
      if (call.method == 'getAssignments') {
        return [];
      }
      return null;
    });

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Math'));
    await tester.pumpAndSettle();

    expect(find.text('No assignments in this course yet.'), findsOneWidget);
  });

  testWidgets('an unknown course shows a friendly error', (tester) async {
    final names = ['Math'];
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'getCourses') {
        return [for (var i = 0; i < names.length; i++) {'id': i + 1, 'name': names[i]}];
      }
      if (call.method == 'getAssignments') {
        throw PlatformException(code: 'no_course', message: 'nope');
      }
      return null;
    });

    await tester.pumpWidget(makeScreen(CourseApi()));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Math'));
    await tester.pumpAndSettle();

    expect(
      find.text('Could not load the assignments. Go back and try again.'),
      findsOneWidget,
    );
  });

  testWidgets('the route helper picks the courses screen for /courses', (tester) async {
    messenger.setMockMethodCallHandler(channel, (call) async => []);

    await tester.pumpWidget(MaterialApp(
      home: Builder(builder: (_) => ProgressApp.screenForRoute('/courses')),
    ));
    await tester.pumpAndSettle();

    expect(find.byType(CoursesScreen), findsOneWidget);
  });
}
