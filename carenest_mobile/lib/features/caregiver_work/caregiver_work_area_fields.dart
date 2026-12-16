import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

class CaregiverWorkAreaFields extends StatelessWidget {
  const CaregiverWorkAreaFields({
    super.key,
    required this.areas,
    required this.province,
    required this.ward,
    required this.enabled,
    required this.onProvinceChanged,
    required this.onWardChanged,
  });

  final Map<String, List<String>> areas;
  final String? province;
  final String? ward;
  final bool enabled;
  final ValueChanged<String?> onProvinceChanged;
  final ValueChanged<String?> onWardChanged;

  static Future<Map<String, List<String>>> loadAreas() async {
    final catalog = await rootBundle.load('assets/vietnam_work_areas.json');
    final catalogJson = utf8.decode(
      catalog.buffer.asUint8List(catalog.offsetInBytes, catalog.lengthInBytes),
    );
    return (jsonDecode(catalogJson) as Map<String, dynamic>).map(
      (province, wards) => MapEntry(province, List<String>.from(wards as List)),
    );
  }

  InputDecoration _field(String label, IconData icon) => InputDecoration(
    labelText: label,
    prefixIcon: Icon(icon, size: 19),
    isDense: true,
    border: OutlineInputBorder(borderRadius: BorderRadius.circular(13)),
  );

  @override
  Widget build(BuildContext context) => Column(
    spacing: 10,
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      InputDecorator(
        decoration: _field('Tỉnh/thành phố', Icons.location_city),
        child: DropdownButtonHideUnderline(
          child: DropdownButton<String>(
            key: const ValueKey('work-area-province'),
            value: province,
            hint: const Text('Chọn tỉnh/thành phố'),
            isExpanded: true,
            items: [
              for (final province in areas.keys)
                DropdownMenuItem(value: province, child: Text(province)),
            ],
            onChanged: enabled ? onProvinceChanged : null,
          ),
        ),
      ),
      InputDecorator(
        decoration: _field('Phường/xã', Icons.location_on_outlined),
        child: DropdownButtonHideUnderline(
          child: DropdownButton<String>(
            key: const ValueKey('work-area-ward'),
            value: ward,
            hint: Text(
              province == null ? 'Chọn tỉnh/thành phố trước' : 'Chọn phường/xã',
            ),
            isExpanded: true,
            items: [
              for (final ward in areas[province] ?? const <String>[])
                DropdownMenuItem(value: ward, child: Text(ward)),
            ],
            onChanged: enabled && province != null ? onWardChanged : null,
          ),
        ),
      ),
    ],
  );
}
