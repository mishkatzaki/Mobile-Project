// Smoke test: the app starts on the progress screen when it gets no route.
import 'package:flutter_test/flutter_test.dart';

import 'package:flutter_module/main.dart';

void main() {
  testWidgets('starting with no route shows the progress screen', (tester) async {
    await tester.pumpWidget(const ProgressApp());

    expect(find.text('My Progress'), findsOneWidget);
    // The sample data that shows when the app runs on its own.
    expect(find.text('Database'), findsOneWidget);
    expect(find.text('2 of 4 completed'), findsOneWidget);
  });
}
