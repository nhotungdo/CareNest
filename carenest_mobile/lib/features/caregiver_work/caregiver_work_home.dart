import 'dart:async';

import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_availability_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_assigned_jobs_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_preferred_jobs_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_wallet_screen.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_work_area_screen.dart';
import 'package:carenest_mobile/features/profile/caregiver_profile_view_screen.dart';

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
  late Future<({String area, String detail})> _workArea = _loadWorkArea();
  late Future<Map<String, dynamic>> _wallet = _loadWallet();
  int _selectedTab = 0;
  int _offerCount = 0;
  bool _loadingOffers = false;
  Timer? _offerTimer;

  ApiClient get _client => widget.client ?? ApiClient.instance;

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
      final jobs = await _client.get(caregiverJobsPath);
      _updateOfferCount(caregiverJobItems(jobs, 'offers').length);
    } catch (_) {
      // The jobs screen provides a retry action.
    } finally {
      _loadingOffers = false;
    }
  }

  void _updateOfferCount(int count) {
    if (mounted && count != _offerCount) setState(() => _offerCount = count);
  }

  Future<({String area, String detail})> _loadWorkArea() async {
    final response = await _client.get(CaregiverWorkAreaScreen.profilePath);
    final data = response['data'];
    final profile = data is Map<String, dynamic> ? data : response;
    return (
      area: CaregiverWorkAreaScreen.parseArea(response),
      detail: (profile['workAddressDetail'] as String?)?.trim() ?? '',
    );
  }

  Future<Map<String, dynamic>> _loadWallet() async {
    final res = await _client.get(CaregiverWalletScreen.walletPath);
    return res['data'] is Map<String, dynamic>
        ? res['data'] as Map<String, dynamic>
        : res;
  }

  Future<void> _openWallet() async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CaregiverWalletScreen(client: _client),
      ),
    );
    if (mounted) {
      setState(() {
        _wallet = _loadWallet();
      });
    }
  }

  Future<void> _editWorkArea() async {
    final updated = await Navigator.of(context).push<String>(
      MaterialPageRoute<String>(
        builder: (_) => CaregiverWorkAreaScreen(client: _client),
      ),
    );
    if (!mounted || updated == null) return;
    setState(() {
      _workArea = _loadWorkArea().catchError(
        (Object _) => (area: updated, detail: ''),
      );
    });
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(const SnackBar(content: Text('Đã lưu khu vực nhận việc.')));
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
                      client: _client,
                      embedded: true,
                      onOfferCountChanged: _updateOfferCount,
                    )
                  : ListView(
                      padding: const EdgeInsets.all(16),
                      children: _selectedTab == 3
                          ? [_accountCard()]
                          : [
                              _walletCard(),
                              const SizedBox(height: 16),
                              _preferencesCard(),
                              const SizedBox(height: 16),
                              _workAreaCard(),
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
        onDestinationSelected: (index) {
          if (index == 2) {
            _openProfile();
            return;
          }
          setState(() => _selectedTab = index);
        },
        destinations: [
          const NavigationDestination(
            icon: Icon(Icons.work_outline),
            selectedIcon: Icon(Icons.work),
            label: 'Việc làm',
          ),
          NavigationDestination(
            icon: Badge(
              isLabelVisible: _offerCount > 0,
              label: Text(_offerCount > 99 ? '99+' : '$_offerCount'),
              child: const Icon(Icons.assignment_outlined),
            ),
            label: 'Ca chăm sóc',
          ),
          const NavigationDestination(
            icon: Icon(Icons.folder_shared_outlined),
            label: 'Hồ sơ',
          ),
          const NavigationDestination(
            icon: Icon(Icons.person_outline),
            label: 'Tài khoản',
          ),
        ],
      ),
    );
  }

  void _openProfile() {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => CaregiverProfileViewScreen(client: _client),
      ),
    );
  }

  Widget _cardHeader(IconData icon, String title, VoidCallback? edit) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Row(
        children: [
          Container(
            padding: const EdgeInsets.all(9),
            decoration: BoxDecoration(
              color: AppColors.primaryLight,
              borderRadius: BorderRadius.circular(12),
            ),
            child: Icon(icon, color: AppColors.primary, size: 21),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              title,
              style: AppTextStyles.heading2.copyWith(fontSize: 16),
            ),
          ),
          if (edit != null)
            TextButton.icon(
              style: TextButton.styleFrom(
                padding: const EdgeInsets.symmetric(horizontal: 6),
              ),
              onPressed: edit,
              icon: const Icon(Icons.edit_outlined, size: 16),
              label: const Text('Chỉnh sửa'),
            ),
        ],
      ),
    );
  }

  Widget _walletCard() => _surface(
    FutureBuilder<Map<String, dynamic>>(
      future: _wallet,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Text('Đang tải số dư ví ký quỹ…');
        }
        if (snapshot.hasError) {
          return Row(
            children: [
              const Expanded(child: Text('Ví ký quỹ Caregiver')),
              TextButton(
                onPressed: () => setState(() => _wallet = _loadWallet()),
                child: const Text('Tải lại'),
              ),
            ],
          );
        }
        final wallet = snapshot.requireData;
        final bool eligible = wallet['eligibleForJobs'] == true;
        final int dailyLimit = (wallet['restrictedDailyJobLimit'] as num?)?.toInt() ?? 1;
        final int todayCount = (wallet['todayAssignedJobsCount'] as num?)?.toInt() ?? 0;
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                const Expanded(
                  child: Text('Ví CareNest', style: AppTextStyles.heading2),
                ),
                _WorkBadge(
                  label: eligible
                      ? 'Đủ ví · Không giới hạn'
                      : (dailyLimit <= 0 ? 'Cần nạp thêm ví' : 'Ít đơn ($todayCount/$dailyLimit đơn/ngày)'),
                  background: eligible ? const Color(0xFFDCFCE7) : const Color(0xFFFFEADC),
                  foreground: eligible ? const Color(0xFF166534) : const Color(0xFF9A3412),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Text(
              formatCaregiverVnd(wallet['walletBalanceVnd']),
              style: AppTextStyles.heading1.copyWith(color: AppColors.primary),
            ),
            const SizedBox(height: 12),
            FilledButton.icon(
              onPressed: _openWallet,
              icon: const Icon(Icons.account_balance_wallet_outlined),
              label: const Text('Nạp/Rút Tiền'),
            ),
          ],
        );
      },
    ),
  );

  Widget _availabilityCard() {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        gradient: const LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFF08796F), AppColors.primary],
        ),
        borderRadius: BorderRadius.circular(20),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              const Icon(Icons.calendar_month_outlined, color: AppColors.card),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  'Lịch rảnh',
                  style: AppTextStyles.heading2.copyWith(color: AppColors.card),
                ),
              ),
            ],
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
                builder: (_) => CaregiverAvailabilityScreen(client: _client),
              ),
            ),
            iconAlignment: IconAlignment.end,
            icon: const Icon(Icons.arrow_forward_rounded, size: 19),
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
              _cardHeader(
                Icons.work_outline_rounded,
                'Loại việc mong muốn',
                !loading && jobs != null && jobs.isNotEmpty ? _editJobs : null,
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
                        background: AppColors.primaryLight,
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

  Widget _workAreaCard() => _surface(
    FutureBuilder<({String area, String detail})>(
      future: _workArea,
      builder: (context, snapshot) {
        final area = snapshot.data?.area;
        final detail = snapshot.data?.detail ?? '';
        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _cardHeader(
              Icons.location_on_outlined,
              'Khu vực nhận việc',
              area == null ? null : _editWorkArea,
            ),
            if (snapshot.connectionState != ConnectionState.done)
              const Text('Đang tải khu vực nhận việc…')
            else if (snapshot.hasError)
              TextButton.icon(
                onPressed: () => setState(() {
                  _workArea = _loadWorkArea();
                }),
                icon: const Icon(Icons.refresh),
                label: const Text('Không tải được khu vực. Thử lại'),
              )
            else if (area!.isEmpty && detail.isEmpty)
              const Text('Chưa có khu vực nhận việc.')
            else ...[
              if (detail.isNotEmpty) ...[
                Text(
                  detail,
                  style: AppTextStyles.inputText.copyWith(
                    fontWeight: FontWeight.w500,
                    height: 1.4,
                  ),
                ),
                const SizedBox(height: 2),
              ],
              if (area.isNotEmpty)
                Text(area, style: AppTextStyles.subtitle),
            ],
          ],
        );
      },
    ),
  );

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
