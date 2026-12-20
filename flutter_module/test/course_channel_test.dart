import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter_module/course_channel.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const channel = MethodChannel('com.assignmentplanner/courses');
  final messenger = TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  test('getCourses maps the android list into Course objects', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'getCourses');
      return [
        {'id': 1, 'name': 'Calculus 101'},
        {'id': 2, 'name': 'Physics 201'},
      ];
    });

    final courses = await CourseApi().getCourses();

    expect(courses.length, 2);
    expect(courses[0].id, 1);
    expect(courses[0].name, 'Calculus 101');
    expect(courses[1].name, 'Physics 201');
  });

  test('getCourses returns an empty list when android sends null', () async {
    messenger.setMockMethodCallHandler(channel, (call) async => null);

    expect(await CourseApi().getCourses(), isEmpty);
  });

  test('createCourse passes the name and returns the new id', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'createCourse');
      expect(call.arguments, 'Networks');
      return 7;
    });

    expect(await CourseApi().createCourse('Networks'), 7);
  });

  test('createCourse rethrows the android error message', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      throw PlatformException(code: 'bad_name', message: 'Course name cannot be empty.');
    });

    await expectLater(CourseApi().createCourse(''), throwsA(isA<PlatformException>()));
  });

  test('getAssignments maps the android list into Assignment objects', () async {
    messenger.setMockMethodCallHandler(channel, (call) async {
      expect(call.method, 'getAssignments');
      expect(call.arguments, 'Networks');
      return [
        {
          'id': 3,
          'title': 'HW 2',
          'dueDate': '2026-12-30',
          'priority': 'HIGH',
          'isCompleted': false,
        },
      ];
    });

    final assignments = await CourseApi().getAssignments('Networks');

    expect(assignments.length, 1);
    expect(assignments[0].id, 3);
    expect(assignments[0].title, 'HW 2');
    expect(assignments[0].dueDate, '2026-12-30');
    expect(assignments[0].priority, 'HIGH');
    expect(assignments[0].isCompleted, isFalse);
  });

  test('getAssignments returns an empty list when android sends null', () async {
    messenger.setMockMethodCallHandler(channel, (call) async => null);

    expect(await CourseApi().getAssignments('Math'), isEmpty);
  });
}
