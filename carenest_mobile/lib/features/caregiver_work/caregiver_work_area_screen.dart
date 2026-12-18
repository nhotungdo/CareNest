import 'package:flutter/material.dart';
import 'package:latlong2/latlong.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_work_area_fields.dart';
import 'package:carenest_mobile/shared/widgets/care_location_picker.dart';

class CaregiverWorkAreaScreen extends StatefulWidget {
  const CaregiverWorkAreaScreen({super.key, required this.client});

  final ApiClient client;

  static const profilePath = '/caregiver-profiles/me';

  static String parseArea(Map<String, dynamic> response) =>
      (_profileData(response)['preferredWorkArea'] as String?)?.trim() ?? '';

  static Map<String, dynamic> _profileData(Map<String, dynamic> response) {
    final data = response['data'];
    return data is Map<String, dynamic> ? data : response;
  }

  @override
  State<CaregiverWorkAreaScreen> createState() =>
      _CaregiverWorkAreaScreenState();
}

class _CaregiverWorkAreaScreenState extends State<CaregiverWorkAreaScreen> {
  Map<String, List<String>>? _areas;
  String? _province;
  String? _ward;
  final _address = TextEditingController();
  LatLng? _point;
  String _currentArea = '';
  String? _error;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _address.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() => _error = null);
    try {
      final areas = await CaregiverWorkAreaFields.loadAreas();
      final response = await widget.client.get(
        CaregiverWorkAreaScreen.profilePath,
      );
      if (!mounted) return;
      final profile = CaregiverWorkAreaScreen._profileData(response);
      _currentArea = CaregiverWorkAreaScreen.parseArea(response);
      final parts = _currentArea.split(', ');
      _address.text = profile['workAddressDetail'] as String? ?? '';
      setState(() {
        _areas = areas;
        if (parts.length == 2 && areas[parts.last] != null) {
          _province = parts.last;
          if (areas[parts.last]!.contains(parts.first)) {
            _ward = parts.first;
            _point = carePointFromJson(profile['workPoint']);
          }
        }
      });
    } catch (_) {
      if (mounted) setState(() => _error = 'Không tải được danh sách khu vực.');
    }
  }

  Future<void> _save(String area, String detail, LatLng point) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final response = await widget.client.put(
        '${CaregiverWorkAreaScreen.profilePath}/work-area',
        body: {
          'preferredWorkArea': area,
          'workAddressDetail': detail,
          'workPoint': carePointJson(point),
        },
      );
      if (mounted) {
        Navigator.of(context).pop(CaregiverWorkAreaScreen.parseArea(response));
      }
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _error = error is ApiException
            ? error.message
            : 'Không thể lưu khu vực nhận việc. Vui lòng thử lại.';
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final areas = _areas;
    final area = _ward == null || _province == null
        ? null
        : '$_ward, $_province';
    final detail = _address.text.trim();
    final point = _point;
    return PopScope(
      canPop: !_busy,
      child: Scaffold(
        appBar: AppBar(title: const Text('Khu vực nhận việc')),
        body: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            if (_busy || (areas == null && _error == null))
              const LinearProgressIndicator(),
            if (_error case final error?)
              Semantics(liveRegion: true, child: Text(error)),
            if (areas == null && _error != null)
              TextButton(onPressed: _load, child: const Text('Tải lại')),
            if (areas != null) ...[
              if (_currentArea.isNotEmpty && _ward == null) ...[
                Text('Khu vực đã lưu: ${_currentArea}'),
                const SizedBox(height: 12),
              ],
              CaregiverWorkAreaFields(
                areas: areas,
                province: _province,
                ward: _ward,
                enabled: !_busy,
                onProvinceChanged: (value) => setState(() {
                  _province = value;
                  _ward = null;
                  _point = null;
                }),
                onWardChanged: (value) => setState(() {
                  if (_ward != value) _point = null;
                  _ward = value;
                }),
              ),
              if (area != null) ...[
                const SizedBox(height: 12),
                TextField(
                  key: const ValueKey('caregiver-work-address'),
                  controller: _address,
                  enabled: !_busy,
                  maxLength: 255,
                  decoration: const InputDecoration(
                    labelText: 'Địa chỉ chi tiết',
                    prefixIcon: Icon(Icons.home_outlined),
                  ),
                  onChanged: (_) => setState(() => _point = null),
                ),
                CareLocationButton(
                  address: _address,
                  lookupAddress: () =>
                      '${_address.text.trim()}, $_ward, $_province',
                  point: point,
                  onConfirmed: _busy
                      ? null
                      : (value) => setState(() => _point = value),
                ),
              ],
              const SizedBox(height: 16),
              FilledButton(
                onPressed:
                    _busy || area == null || detail.isEmpty || point == null
                    ? null
                    : () => _save(area, detail, point),
                child: const Text('Lưu khu vực nhận việc'),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
