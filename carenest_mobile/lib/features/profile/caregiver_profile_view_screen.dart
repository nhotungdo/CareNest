import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_job_labels.dart';
import 'package:carenest_mobile/features/profile/caregiver_profile_screen.dart';

class CaregiverProfileViewScreen extends StatefulWidget {
  const CaregiverProfileViewScreen({super.key, required this.client});

  final ApiClient client;

  @override
  State<CaregiverProfileViewScreen> createState() =>
      _CaregiverProfileViewScreenState();
}

class _CaregiverProfileViewScreenState
    extends State<CaregiverProfileViewScreen> {
  late Future<Map<String, dynamic>> _profile = _load();

  Future<Map<String, dynamic>> _load() async {
    final response = await widget.client.get('/caregiver-profiles/me');
    final data = response['data'];
    return data is Map<String, dynamic> ? data : response;
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: AppColors.background,
    appBar: AppBar(
      backgroundColor: AppColors.card,
      title: const Text('Hồ sơ của tôi'),
    ),
    body: FutureBuilder<Map<String, dynamic>>(
      future: _profile,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          final error = snapshot.error;
          return Center(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    error is ApiException
                        ? error.message
                        : 'Không tải được hồ sơ.',
                    textAlign: TextAlign.center,
                  ),
                  TextButton(
                    onPressed: () => setState(() {
                      _profile = _load();
                    }),
                    child: const Text('Tải lại'),
                  ),
                ],
              ),
            ),
          );
        }
        return _profileBody(snapshot.requireData);
      },
    ),
  );

  Widget _profileBody(Map<String, dynamic> profile) {
    final name = (profile['fullName'] as String?)?.trim();
    final phone = (profile['phone'] as String?)?.trim();
    final bio = (profile['personalBio'] as String?)?.trim();
    final experience = profile['experienceYears'];
    final skills = (profile['skills'] as List? ?? const [])
        .whereType<String>()
        .where((skill) => skill.trim().isNotEmpty);
    final groups = profile['specialtyGroups'] as List? ?? const [];
    final specialties = caregiverSpecialtyGroups
        .where((group) => groups.contains(group.code))
        .map((group) => group.label);
    final area = (profile['preferredWorkArea'] as String?)?.trim();
    final documents = profile['documents'] as List? ?? const [];
    final status = switch (profile['recruitmentStatus']) {
      'APPROVED' => 'Đã duyệt',
      'REJECTED' => 'Bị từ chối',
      'PENDING' => 'Đang chờ duyệt',
      _ => null,
    };

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        _card([
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const CircleAvatar(
                radius: 26,
                backgroundColor: AppColors.primaryLight,
                foregroundColor: AppColors.primary,
                child: Icon(Icons.person_rounded, size: 28),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 6,
                  children: [
                    Text(
                      name == null || name.isEmpty ? 'Người chăm sóc' : name,
                      style: AppTextStyles.heading1,
                    ),
                    if (phone != null && phone.isNotEmpty)
                      Text(phone, style: AppTextStyles.subtitle),
                    if (status != null) _badge(status),
                  ],
                ),
              ),
            ],
          ),
        ]),
        _card([
          const Text(
            'Giới thiệu và kinh nghiệm',
            style: AppTextStyles.heading2,
          ),
          Text(
            bio == null || bio.isEmpty ? 'Chưa có giới thiệu.' : bio,
            style: AppTextStyles.body,
          ),
          Text(
            experience == null
                ? 'Chưa cập nhật số năm kinh nghiệm.'
                : '$experience năm kinh nghiệm',
            style: AppTextStyles.body,
          ),
          _tags('Kỹ năng', skills),
          _tags('Nhóm chuyên môn', specialties),
        ]),
        _card([
          const Text('Khu vực nhận việc', style: AppTextStyles.heading2),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Icon(Icons.location_on_outlined, color: AppColors.primary),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  area == null || area.isEmpty
                      ? 'Chưa cập nhật khu vực.'
                      : area,
                  style: AppTextStyles.body,
                ),
              ),
            ],
          ),
        ]),
        _card([
          const Text('Giấy tờ đã nộp', style: AppTextStyles.heading2),
          for (final entry in CaregiverProfileScreen.documentLabels.entries)
            Row(
              children: [
                const Icon(
                  Icons.description_outlined,
                  color: AppColors.primary,
                ),
                const SizedBox(width: 8),
                Expanded(child: Text(entry.value, style: AppTextStyles.body)),
                Text(
                  documents.contains(entry.key) ? 'Đã nộp' : 'Chưa nộp',
                  style: AppTextStyles.caption,
                ),
              ],
            ),
        ]),
      ],
    );
  }

  Widget _tags(String label, Iterable<String> values) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    spacing: 6,
    children: [
      Text(label, style: AppTextStyles.fieldLabel),
      if (values.isEmpty)
        const Text('Chưa cập nhật', style: AppTextStyles.caption)
      else
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [for (final value in values) _badge(value)],
        ),
    ],
  );

  Widget _badge(String label) => DecoratedBox(
    decoration: BoxDecoration(
      color: AppColors.primaryLight,
      borderRadius: BorderRadius.circular(16),
    ),
    child: Padding(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      child: Text(label, style: AppTextStyles.link),
    ),
  );

  Widget _card(List<Widget> children) => Container(
    margin: const EdgeInsets.only(bottom: 12),
    padding: const EdgeInsets.all(16),
    decoration: BoxDecoration(
      color: AppColors.card,
      borderRadius: BorderRadius.circular(20),
      border: Border.all(color: AppColors.cardBorder),
    ),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 10,
      children: children,
    ),
  );
}
