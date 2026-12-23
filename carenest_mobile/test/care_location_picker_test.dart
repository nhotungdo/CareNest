import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:latlong2/latlong.dart';

void main() {
  testWidgets(
    'current location button centers pin to GPS coordinates and confirms',
    (tester) async {
      final address = TextEditingController(text: 'Trọ Tăng Mai');
      addTearDown(address.dispose);
      LatLng? confirmedPoint;

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: StatefulBuilder(
              builder: (context, setState) => CareLocationButton(
                address: address,
                point: const LatLng(21.0114, 105.5184),
                currentLocationLoader: () async =>
                    const LatLng(21.012345, 105.519876),
                onConfirmed: (point) => setState(() => confirmedPoint = point),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Đã xác nhận vị trí · Chỉnh ghim'));
      await tester.pumpAndSettle();

      expect(find.text('Vị trí hiện tại của tôi'), findsOneWidget);
      await tester.tap(find.text('Vị trí hiện tại của tôi'));
      await tester.pumpAndSettle();

      await tester.tap(find.text('Xác nhận ghim'));
      await tester.pumpAndSettle();

      expect(confirmedPoint?.latitude, closeTo(21.012345, 0.0001));
      expect(confirmedPoint?.longitude, closeTo(105.519876, 0.0001));
    },
  );
}
