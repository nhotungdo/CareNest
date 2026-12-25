import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/elder/elder_form_screen.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';

/// Màn hình Danh sách Hồ sơ Người cao tuổi & Liên hệ khẩn cấp của Người giám hộ (UC-05).
class ElderListScreen extends StatefulWidget {
  const ElderListScreen({super.key});

  @override
  State<ElderListScreen> createState() => _ElderListScreenState();
}

class _ElderListScreenState extends State<ElderListScreen> {
  List<ElderProfileModel> _elders = <ElderProfileModel>[];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadElders();
  }

  Future<void> _loadElders() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final List<ElderProfileModel> result =
          await CareNestSession.instance.listElders();
      if (mounted) {
        setState(() {
          _elders = result;
          _loading = false;
        });
      }
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _error = e.message;
          _loading = false;
        });
      }
    }
  }

  Future<void> _openCreateOrEdit([ElderProfileModel? existing]) async {
    final bool? changed = await Navigator.of(context).push<bool>(
      MaterialPageRoute<bool>(
        builder: (_) => ElderFormScreen(existing: existing),
      ),
    );
    if (changed == true) {
      _loadElders();
    }
  }

  Widget _buildElderCard(ElderProfileModel elder) {
    final int? age = elder.age;
    return Container(
      margin: const EdgeInsets.only(bottom: 14),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: AppColors.cardBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              CircleAvatar(
                radius: 23,
                backgroundColor: AppColors.mintBadge,
                child: Text(
                  elder.fullName.isNotEmpty
                      ? elder.fullName[0].toUpperCase()
                      : 'E',
                  style: const TextStyle(
                    fontWeight: FontWeight.w700,
                    color: AppColors.primary,
                    fontSize: 17,
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(elder.displayName, style: AppTextStyles.heading2),
                    const SizedBox(height: 2),
                    Text(
                      '${age != null ? '$age tuổi · ' : ''}${elder.genderLabel}${elder.relationshipWithFamily != null && elder.relationshipWithFamily!.isNotEmpty ? ' · ${elder.relationshipWithFamily}' : (CareNestSession.instance.isSoloElder ? ' · Tự quản lý' : '')}',
                      style: AppTextStyles.caption,
                    ),
                  ],
                ),
              ),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                decoration: BoxDecoration(
                  color: elder.profileStatus == 'ACTIVE'
                      ? AppColors.mintBadge
                      : AppColors.dangerLight,
                  borderRadius: BorderRadius.circular(99),
                ),
                child: Text(
                  elder.profileStatus == 'ACTIVE' ? 'Đang theo dõi' : 'Tạm ngưng',
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w700,
                    color: elder.profileStatus == 'ACTIVE'
                        ? AppColors.primary
                        : AppColors.danger,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          const Divider(height: 1),
          const SizedBox(height: 12),
          _infoRow(
            Icons.home_outlined,
            'Địa chỉ',
            elder.homeAddress ?? 'Chưa cập nhật',
          ),
          const SizedBox(height: 8),
          _infoRow(
            Icons.emergency_rounded,
            'SĐT Khẩn cấp',
            elder.emergencyContacts.isNotEmpty
                ? elder.emergencyContacts
                    .map(
                      (EmergencyContactModel c) =>
                          '${c.phone} (${c.name}${c.relationship != null && c.relationship!.isNotEmpty ? ' · ${c.relationship}' : ''})',
                    )
                    .join('\n')
                : (elder.localEmergencyPhone ?? 'Chưa cập nhật'),
            highlightDanger: true,
          ),
          const SizedBox(height: 8),
          _infoRow(
            Icons.medical_information_outlined,
            'Lưu ý bệnh lý',
            (elder.medicalHistoryNotes != null &&
                    elder.medicalHistoryNotes!.isNotEmpty)
                ? elder.medicalHistoryNotes!
                : 'Không có ghi chú đặc biệt',
          ),
          const SizedBox(height: 8),
          _infoRow(
            Icons.support_agent_outlined,
            'Staff giám sát',
            elder.assignedStaffName ?? 'Chờ Manager phân công ca trực',
          ),
          if (elder.guardians.isNotEmpty) ...[
            const SizedBox(height: 8),
            _infoRow(
              Icons.people_outline_rounded,
              'Người giám hộ (${elder.guardians.length})',
              elder.guardians
                  .map(
                    (GuardianLinkModel g) =>
                        '${g.fullName} · ${g.phone}${g.isPrimary ? ' (Chính)' : ''}',
                  )
                  .join('\n'),
            ),
          ],
          const SizedBox(height: 14),
          Row(
            children: [
              Expanded(
                child: OutlinedButton.icon(
                  onPressed: () {
                    CareNestSession.instance.selectElder(elder.id);
                    Navigator.of(context).pop(true);
                  },
                  icon: const Icon(Icons.visibility_outlined, size: 18),
                  label: const Text('Theo dõi'),
                  style: OutlinedButton.styleFrom(
                    foregroundColor: AppColors.primary,
                    side: const BorderSide(color: AppColors.primary),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(10),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                flex: 2,
                child: OutlinedButton.icon(
                  onPressed: () => _openCreateOrEdit(elder),
                  icon: const Icon(Icons.edit_outlined, size: 18),
                  label: const Text('Chỉnh sửa hồ sơ'),
                  style: OutlinedButton.styleFrom(
                    foregroundColor: AppColors.primary,
                    side: const BorderSide(color: AppColors.primary),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(10),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _infoRow(
    IconData icon,
    String label,
    String value, {
    bool highlightDanger = false,
  }) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(
          icon,
          size: 18,
          color: highlightDanger ? AppColors.danger : AppColors.textSecondary,
        ),
        const SizedBox(width: 8),
        Text(
          '$label: ',
          style: const TextStyle(
            fontSize: 13.5,
            fontWeight: FontWeight.w600,
            color: AppColors.textSecondary,
          ),
        ),
        Expanded(
          child: Text(
            value,
            style: TextStyle(
              fontSize: 13.5,
              fontWeight: highlightDanger ? FontWeight.w700 : FontWeight.w500,
              color: highlightDanger ? AppColors.danger : AppColors.textPrimary,
            ),
          ),
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.card,
        surfaceTintColor: Colors.transparent,
        title: const Text(
          'Hồ sơ Người cao tuổi & SĐT Khẩn',
          style: AppTextStyles.heading2,
        ),
        actions: [
          IconButton(
            tooltip: 'Tải lại',
            onPressed: _loadElders,
            icon: const Icon(Icons.refresh_rounded),
          ),
        ],
      ),
      floatingActionButton: CareNestSession.instance.isSoloElder
          ? null
          : FloatingActionButton.extended(
              backgroundColor: AppColors.primary,
              foregroundColor: Colors.white,
              onPressed: () => _openCreateOrEdit(),
              icon: const Icon(Icons.person_add_alt_1_rounded),
              label: const Text('Thêm Người cao tuổi'),
            ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(16, 16, 16, 88),
              children: [
                Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: AppColors.primaryLight,
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Row(
                    children: [
                      const Icon(Icons.shield_outlined, color: AppColors.primary),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          CareNestSession.instance.isSoloElder
                              ? 'Quản lý thông tin cá nhân, địa chỉ nhà, lưu ý bệnh lý và SĐT liên hệ khẩn cấp của bạn.'
                              : 'Người giám hộ trực tiếp tạo thêm Người cao tuổi mới, liên kết nhiều Người giám hộ và cập nhật SĐT khẩn cấp.',
                          style: const TextStyle(
                            fontSize: 13,
                            fontWeight: FontWeight.w600,
                            color: AppColors.primary,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 16),
                if (_error != null)
                  Container(
                    padding: const EdgeInsets.all(14),
                    margin: const EdgeInsets.only(bottom: 14),
                    decoration: BoxDecoration(
                      color: AppColors.dangerLight,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Text(
                      _error!,
                      style: const TextStyle(
                        color: AppColors.danger,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                if (_elders.isEmpty)
                  Container(
                    padding: const EdgeInsets.all(24),
                    decoration: BoxDecoration(
                      color: AppColors.card,
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(color: AppColors.cardBorder),
                    ),
                    child: Column(
                      children: [
                        const Icon(
                          Icons.elderly_outlined,
                          size: 46,
                          color: AppColors.primary,
                        ),
                        const SizedBox(height: 12),
                        const Text(
                          'Chưa có hồ sơ Người cao tuổi',
                          style: AppTextStyles.heading2,
                        ),
                        const SizedBox(height: 6),
                        const Text(
                          'Nhấn nút "Thêm Người cao tuổi" để tạo hồ sơ mới và liên kết với Người giám hộ.',
                          textAlign: TextAlign.center,
                          style: AppTextStyles.subtitle,
                        ),
                        const SizedBox(height: 16),
                        FilledButton.icon(
                          style: FilledButton.styleFrom(
                            backgroundColor: AppColors.primary,
                          ),
                          onPressed: () => _openCreateOrEdit(),
                          icon: const Icon(Icons.add_rounded),
                          label: const Text('Tạo hồ sơ đầu tiên'),
                        ),
                      ],
                    ),
                  )
                else
                  ..._elders.map(_buildElderCard),
              ],
            ),
    );
  }
}
