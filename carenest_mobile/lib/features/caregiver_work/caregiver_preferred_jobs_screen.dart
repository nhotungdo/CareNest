import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_job_labels.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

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
        final messenger = ScaffoldMessenger.of(context);
        Navigator.of(context).pop();
        messenger.showSnackBar(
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
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        titleTextStyle: AppTextStyles.heading2,
        title: const Text('Loại việc mong muốn'),
      ),
      bottomNavigationBar: saved == null
          ? null
          : ColoredBox(
              color: AppColors.card,
              child: SafeArea(
                top: false,
                minimum: const EdgeInsets.fromLTRB(16, 12, 16, 12),
                child: FilledButton(
                  style: FilledButton.styleFrom(
                    backgroundColor: AppColors.primary,
                    minimumSize: const Size.fromHeight(48),
                  ),
                  onPressed: changed && !_busy
                      ? () => _request(save: true)
                      : null,
                  child: const Text('Lưu lựa chọn'),
                ),
              ),
            ),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (_busy) const LinearProgressIndicator(),
          if (_error != null) ...[
            AuthCard(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _error!,
                    style: AppTextStyles.body.copyWith(color: AppColors.danger),
                  ),
                  if (saved == null)
                    TextButton(
                      onPressed: _busy ? null : () => _request(),
                      child: const Text('Tải lại'),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 12),
          ],
          if (saved != null) ...[
            if (_services.isEmpty)
              const AuthCard(
                child: Text(
                  'Hiện chưa có dịch vụ đang hoạt động.',
                  style: AppTextStyles.body,
                ),
              )
            else ...[
              const Text(
                'Chọn các loại việc bạn muốn được ưu tiên phân công.',
                style: AppTextStyles.body,
              ),
              const SizedBox(height: 4),
              Text(
                'Đã chọn ${_selection.length} loại việc',
                style: AppTextStyles.link,
              ),
              const SizedBox(height: 16),
            ],
            for (final group in caregiverSpecialtyGroups)
              if (_services.any((service) => service.group == group.code)) ...[
                AuthCard(
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    spacing: 4,
                    children: [
                      Padding(
                        padding: const EdgeInsets.fromLTRB(8, 4, 8, 8),
                        child: Text(group.label, style: AppTextStyles.heading2),
                      ),
                      for (final job in _services.where(
                        (service) => service.group == group.code,
                      ))
                        _jobOption(job),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
              ],
          ],
        ],
      ),
    );
  }

  Widget _jobOption(PreferredService job) {
    final selected = _selection.contains(job.code);
    return Material(
      type: MaterialType.transparency,
      child: CheckboxListTile(
        controlAffinity: ListTileControlAffinity.leading,
        contentPadding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
        tileColor: selected ? AppColors.primaryLight : AppColors.card,
        activeColor: AppColors.primary,
        title: Text(job.name, style: AppTextStyles.inputText),
        value: selected,
        onChanged: _busy
            ? null
            : (checked) => setState(() {
                if (checked == true) {
                  _selection.add(job.code);
                } else {
                  _selection.remove(job.code);
                }
              }),
      ),
    );
  }
}
