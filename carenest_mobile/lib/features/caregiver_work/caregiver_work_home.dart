import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_availability_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_assigned_jobs_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_preferred_jobs_screen.dart';
import 'package:carenest_mobile/features/profile/caregiver_submitted_profile_screen.dart';

class CaregiverWorkHome extends StatefulWidget {
  const CaregiverWorkHome({
    super.key,
    required this.fullName,
    required this.phone,
    required this.onLogout,
    this.client,
  });

  final String? fullName;
  final String? phone;
  final VoidCallback onLogout;
  final ApiClient? client;

  @override
  State<CaregiverWorkHome> createState() => _CaregiverWorkHomeState();
}

class _CaregiverWorkHomeState extends State<CaregiverWorkHome> {
  late Future<List<String>> _jobs = _loadJobs();
  int _selectedTab = 0;
  bool _loadingOffers = false;
  int _offerCount = 0;
  Timer? _offerTimer;

  ApiClient get _api => widget.client ?? ApiClient.instance;

  @override
  void initState() {
    super.initState();
    _refreshOffers();
    _offerTimer = Timer.periodic(const Duration(seconds: 20), (_) {
      if (WidgetsBinding.instance.lifecycleState == AppLifecycleState.resumed &&
          ModalRoute.of(context)?.isCurrent == true) {
        _refreshOffers();
      }
    });
  }

  @override
  void dispose() {
    _offerTimer?.cancel();
    super.dispose();
  }

  Future<void> _refreshOffers() async {
    if (_loadingOffers) return;
    _loadingOffers = true;
    try {
      final jobs = await _api.get(caregiverJobsPath);
      if (mounted) {
        setState(() => _offerCount = caregiverJobItems(jobs, 'offers').length);
      }
    } catch (_) {
      // The jobs screen exposes the retry action.
    } finally {
      _loadingOffers = false;
    }
  }

  Future<List<String>> _loadJobs() async {
    final response = await (widget.client ?? ApiClient.instance).get(
      CaregiverPreferredJobsScreen.path,
    );
    final selected = CaregiverPreferredJobsScreen.parseJobs(response);
    return CaregiverPreferredJobsScreen.parseServices(response)
        .where((service) => selected.contains(service.code))
        .map((service) => service.name)
        .toList();
  }

  Future<void> _editJobs() async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CaregiverPreferredJobsScreen(client: widget.client),
      ),
    );
    if (mounted) _refreshJobs();
  }

  void _refreshJobs() {
    final jobs = _loadJobs();
    setState(() {
      _jobs = jobs;
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        bottom: false,
        child: Column(
          children: [
            Container(
              color: AppColors.card,
              padding: const EdgeInsets.all(16),
              child: Row(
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
                      children: [
                        const Text(
                          'CareNest · Caregiver',
                          style: TextStyle(
                            color: AppColors.primary,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          widget.fullName ?? 'Đối tác Người chăm sóc',
                          style: AppTextStyles.heading2,
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  const _WorkBadge(
                    label: 'Đã duyệt',
                    background: Color(0xFFDCFCE7),
                    foreground: Color(0xFF166534),
                  ),
                ],
              ),
            ),
            const Divider(height: 1, color: AppColors.cardBorder),
            Expanded(
              child: _selectedTab == 1
                  ? CaregiverAssignedJobsScreen(
                      client: _api,
                      embedded: true,
                      onOfferCountChanged: _updateOfferCount,
                    )
                  : ListView(
                      padding: const EdgeInsets.all(16),
                      children: _selectedTab == 2
                          ? [_accountCard()]
                          : [
                              _preferencesCard(),
                              const SizedBox(height: 16),
                              _availabilityCard(),
                            ],
                    ),
            ),
          ],
        ),
      ),
      bottomNavigationBar: NavigationBar(
        backgroundColor: AppColors.card,
        indicatorColor: AppColors.primaryLight,
        selectedIndex: _selectedTab,
        onDestinationSelected: (index) => setState(() => _selectedTab = index),
        destinations: [
          const NavigationDestination(
            icon: Icon(Icons.calendar_today_outlined),
            selectedIcon: Icon(Icons.calendar_today),
            label: 'Việc làm',
          ),
          NavigationDestination(
            icon: _jobsIcon(Icons.work_outline),
            selectedIcon: _jobsIcon(Icons.work),
            label: 'Công việc chăm sóc',
          ),
          const NavigationDestination(
            icon: Icon(Icons.person_outline),
            label: 'Tài khoản',
          ),
        ],
      ),
    );
  }

  void _updateOfferCount(int count) {
    if (mounted && count != _offerCount) setState(() => _offerCount = count);
  }

  Widget _jobsIcon(IconData icon) => Badge(
    isLabelVisible: _offerCount > 0,
    label: Text(_offerCount > 99 ? '99+' : '$_offerCount'),
    child: Icon(icon),
  );

  void _openProfile() {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CaregiverSubmittedProfileScreen(client: _api),
      ),
    );
  }

  Widget _availabilityCard() {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.primary,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            'Lịch rảnh',
            style: AppTextStyles.heading2.copyWith(color: AppColors.card),
          ),
          const SizedBox(height: 8),
          const Text(
            'Cập nhật khung giờ bạn có thể nhận việc.',
            style: TextStyle(color: AppColors.primaryLight),
          ),
          const SizedBox(height: 12),
          FilledButton.icon(
            style: FilledButton.styleFrom(
              foregroundColor: AppColors.primary,
              backgroundColor: AppColors.card,
              minimumSize: const Size.fromHeight(52),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(16),
              ),
            ),
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => const CaregiverAvailabilityScreen(),
              ),
            ),
            icon: const Icon(Icons.calendar_month_outlined),
            label: const Text('Quản lý lịch rảnh'),
          ),
        ],
      ),
    );
  }

  Widget _preferencesCard() {
    return _surface(
      FutureBuilder<List<String>>(
        future: _jobs,
        builder: (context, snapshot) {
          final jobs = snapshot.data;
          final loading = snapshot.connectionState != ConnectionState.done;
          return Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  const Expanded(
                    child: Text(
                      'Loại việc mong muốn',
                      style: AppTextStyles.heading2,
                    ),
                  ),
                  if (!loading && jobs != null && jobs.isNotEmpty)
                    TextButton(
                      onPressed: _editJobs,
                      child: const Text('Chỉnh sửa'),
                    ),
                ],
              ),
              if (loading)
                const Text('Đang tải loại việc đã lưu…')
              else if (snapshot.hasError)
                TextButton.icon(
                  onPressed: _refreshJobs,
                  icon: const Icon(Icons.refresh),
                  label: const Text('Không tải được loại việc. Thử lại'),
                )
              else if (jobs!.isEmpty) ...[
                const SizedBox(height: 8),
                const Text(
                  'Hồ sơ đã được duyệt. Hãy chọn những loại việc bạn muốn nhận.',
                ),
                const SizedBox(height: 12),
                FilledButton.icon(
                  onPressed: _editJobs,
                  icon: const Icon(Icons.checklist_rounded),
                  label: const Text('Chọn loại việc mong muốn'),
                ),
              ] else
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final job in jobs)
                      _WorkBadge(
                        label: job,
                        background: AppColors.mintBadge,
                        foreground: AppColors.primary,
                      ),
                  ],
                ),
            ],
          );
        },
      ),
    );
  }

  Widget _accountCard() => _surface(
    Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const Text('Tài khoản', style: AppTextStyles.heading2),
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(Icons.phone_outlined, color: AppColors.primary),
          title: const Text('Số điện thoại đăng ký'),
          subtitle: Text(widget.phone ?? 'Chưa cập nhật'),
        ),
        const Divider(height: 1),
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(
            Icons.folder_shared_outlined,
            color: AppColors.primary,
          ),
          title: const Text('Hồ sơ & Giấy tờ'),
          subtitle: const Text('Xem hồ sơ đã nộp'),
          trailing: const Icon(Icons.chevron_right),
          onTap: _openProfile,
        ),
        const Divider(height: 1),
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(Icons.logout_rounded, color: AppColors.danger),
          title: const Text('Đăng xuất tài khoản'),
          onTap: widget.onLogout,
        ),
      ],
    ),
  );

  Widget _surface(Widget child) => Material(
    color: AppColors.card,
    clipBehavior: Clip.antiAlias,
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(20),
      side: const BorderSide(color: AppColors.cardBorder),
    ),
    child: Padding(padding: const EdgeInsets.all(16), child: child),
  );
}

class _WorkBadge extends StatelessWidget {
  const _WorkBadge({
    required this.label,
    required this.background,
    required this.foreground,
  });

  final String label;
  final Color background;
  final Color foreground;

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        child: Text(
          label,
          style: TextStyle(color: foreground, fontWeight: FontWeight.w700),
        ),
      ),
    );
  }
}
