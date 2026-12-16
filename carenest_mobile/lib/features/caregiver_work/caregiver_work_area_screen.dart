import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_work_area_fields.dart';

class CaregiverWorkAreaScreen extends StatefulWidget {
  const CaregiverWorkAreaScreen({
    super.key,
    required this.client,
    required this.currentArea,
  });

  final ApiClient client;
  final String currentArea;

  static const profilePath = '/caregiver-profiles/me';

  static String parseArea(Map<String, dynamic> response) {
    final data = response['data'];
    final profile = data is Map<String, dynamic> ? data : response;
    return (profile['preferredWorkArea'] as String?)?.trim() ?? '';
  }

  @override
  State<CaregiverWorkAreaScreen> createState() =>
      _CaregiverWorkAreaScreenState();
}

class _CaregiverWorkAreaScreenState extends State<CaregiverWorkAreaScreen> {
  Map<String, List<String>>? _areas;
  String? _province;
  String? _ward;
  String? _error;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _error = null);
    try {
      final areas = await CaregiverWorkAreaFields.loadAreas();
      if (!mounted) return;
      final parts = widget.currentArea.split(', ');
      setState(() {
        _areas = areas;
        if (parts.length == 2 && areas[parts.last] != null) {
          _province = parts.last;
          if (areas[parts.last]!.contains(parts.first)) _ward = parts.first;
        }
      });
    } catch (_) {
      if (mounted) setState(() => _error = 'Không tải được danh sách khu vực.');
    }
  }

  Future<void> _save(String area) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final response = await widget.client.put(
        '${CaregiverWorkAreaScreen.profilePath}/work-area',
        body: {'preferredWorkArea': area},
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
              if (widget.currentArea.isNotEmpty && _ward == null) ...[
                Text('Khu vực đã lưu: ${widget.currentArea}'),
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
                }),
                onWardChanged: (value) => setState(() => _ward = value),
              ),
              const SizedBox(height: 16),
              FilledButton(
                onPressed: _busy || area == null || area == widget.currentArea
                    ? null
                    : () => _save(area),
                child: const Text('Lưu khu vực nhận việc'),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
