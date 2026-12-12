import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_job_labels.dart';

typedef PreferredService = ({String code, String name, String group});

class CaregiverPreferredJobsScreen extends StatefulWidget {
  const CaregiverPreferredJobsScreen({super.key, this.client});

  final ApiClient? client;

  static const path = '/caregiver-work-settings/me/preferred-jobs';

  static Set<String> parseJobs(Map<String, dynamic> result) =>
      (result['desiredJobs'] as List).whereType<String>().toSet();

  static List<PreferredService> parseServices(Map<String, dynamic> result) =>
      (result['services'] as List)
          .whereType<Map<String, dynamic>>()
          .map(
            (item) => (
              code: item['code'] as String,
              name: item['name'] as String,
              group: item['serviceGroup'] as String,
            ),
          )
          .toList();

  @override
  State<CaregiverPreferredJobsScreen> createState() =>
      _CaregiverPreferredJobsScreenState();
}

class _CaregiverPreferredJobsScreenState
    extends State<CaregiverPreferredJobsScreen> {
  ApiClient get _client => widget.client ?? ApiClient.instance;
  Set<String>? _saved;
  Set<String> _selection = {};
  List<PreferredService> _services = [];
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _request();
  }

  Future<void> _request({bool save = false}) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final result = save
          ? await _client.put(
              CaregiverPreferredJobsScreen.path,
              body: {'desiredJobs': _selection.toList()},
            )
          : await _client.get(CaregiverPreferredJobsScreen.path);
      if (!mounted) return;
      final values = CaregiverPreferredJobsScreen.parseJobs(result);
      final services = CaregiverPreferredJobsScreen.parseServices(result);
      setState(() {
        _services = services;
        _saved = values;
        _selection = values.toSet();
      });
      if (save) {
        Navigator.of(context).pop();
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã lưu loại việc mong muốn.')),
        );
      }
    } catch (error) {
      if (mounted) {
        setState(
          () => _error = error is ApiException
              ? error.message
              : 'Không thể cập nhật loại việc. Vui lòng thử lại.',
        );
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final saved = _saved;
    final changed =
        saved != null &&
        (saved.length != _selection.length || !saved.containsAll(_selection));
    return Scaffold(
      appBar: AppBar(title: const Text('Loại việc mong muốn')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (_busy) const LinearProgressIndicator(),
          if (_error != null)
            ListTile(
              title: Text(_error!),
              trailing: TextButton(
                onPressed: _busy ? null : () => _request(),
                child: const Text('Tải lại'),
              ),
            ),
          if (saved != null) ...[
            if (_services.isEmpty)
              const Text('Hiện chưa có dịch vụ đang hoạt động.')
            else
              const Text('Chọn các loại việc bạn muốn được ưu tiên phân công.'),
            for (final group in caregiverSpecialtyGroups)
              if (_services.any((service) => service.group == group.code)) ...[
                ListTile(
                  title: Text(
                    group.label,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                for (final job in _services.where(
                  (service) => service.group == group.code,
                ))
                  CheckboxListTile(
                    title: Text(job.name),
                    value: _selection.contains(job.code),
                    onChanged: _busy
                        ? null
                        : (selected) => setState(() {
                            if (selected == true) {
                              _selection.add(job.code);
                            } else {
                              _selection.remove(job.code);
                            }
                          }),
                  ),
              ],
            FilledButton(
              onPressed: changed && !_busy ? () => _request(save: true) : null,
              child: const Text('Lưu lựa chọn'),
            ),
          ],
        ],
      ),
    );
  }
}
