import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/routes/app_routes.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

/// Màn hình kết nối địa chỉ Backend trước khi vào Đăng nhập (tương tự màn "Địa chỉ Backend" trên Watch):
/// cho phép nhập IP/URL thủ công, bấm Thử, Tự dò Wi-Fi/Hotspot, Mặc định,
/// và chỉ chuyển sang màn Đăng nhập khi đã kết nối thành công tới Server (:8080).
class ServerConnectScreen extends StatefulWidget {
  const ServerConnectScreen({
    super.key,
    this.apiClient,
    this.popOnSuccess = false,
  });

  final ApiClient? apiClient;
  final bool popOnSuccess;

  @override
  State<ServerConnectScreen> createState() => _ServerConnectScreenState();
}

class _ServerConnectScreenState extends State<ServerConnectScreen> {
  static const String _logoAssetPath = 'assets/images/carenest_logo.png';

  late final ApiClient _api;
  late final TextEditingController _ipController;
  bool _busy = false;
  bool _connected = false;
  bool _isError = false;
  String? _statusMessage;

  @override
  void initState() {
    super.initState();
    _api = widget.apiClient ?? ApiClient.instance;
    _ipController = TextEditingController(
      text: _formatEditableHost(_api.baseUrl),
    );
  }

  @override
  void dispose() {
    _ipController.dispose();
    super.dispose();
  }

  String _formatEditableHost(String baseUrl) {
    final Uri? uri = Uri.tryParse(baseUrl);
    if (uri == null || uri.host.isEmpty || uri.host == '10.0.2.2') {
      return '';
    }
    if (uri.scheme == 'https') {
      return baseUrl.replaceFirst(RegExp(r'/api/v1/?$'), '');
    }
    final int port = uri.hasPort ? uri.port : 8080;
    return '${uri.host}:$port';
  }

  Future<void> _handleTestConnection() async {
    if (_busy) return;
    FocusScope.of(context).unfocus();
    final String raw = _ipController.text.trim();
    if (raw.isEmpty) {
      setState(() {
        _connected = false;
        _isError = true;
        _statusMessage = 'Vui lòng nhập IP laptop (VD: 192.168.43.5) hoặc bấm Tự dò Wi-Fi.';
      });
      return;
    }

    setState(() {
      _busy = true;
      _connected = false;
      _isError = false;
      _statusMessage = 'Đang kiểm tra kết nối tới Server...';
    });

    final res = await _api.applyManualServerInput(raw);
    if (!mounted) return;
    setState(() {
      _busy = false;
      _connected = res.ok;
      _isError = !res.ok;
      _statusMessage = res.message;
      if (res.ok && res.url != null) {
        _ipController.text = _formatEditableHost(res.url!);
      }
    });
  }

  Future<void> _handleAutoDiscover() async {
    if (_busy) return;
    FocusScope.of(context).unfocus();
    setState(() {
      _busy = true;
      _connected = false;
      _isError = false;
      _statusMessage = 'Đang tự động quét Server trên Wi-Fi / Hotspot / USB...';
    });

    final String? found = await _api.ensureConnectedBaseUrl(forceRescan: true);
    if (!mounted) return;
    if (found != null && found.isNotEmpty) {
      setState(() {
        _busy = false;
        _connected = true;
        _isError = false;
        _ipController.text = _formatEditableHost(found);
        _statusMessage = 'Đã tự dò thấy & kết nối thành công: ${_ipController.text}';
      });
    } else {
      setState(() {
        _busy = false;
        _connected = false;
        _isError = true;
        _statusMessage =
            'Chưa tự dò thấy Server (:8080). Kiểm tra Laptop & Điện thoại đã dùng chung Wi-Fi/Hotspot chưa hoặc nhập IP tay bên trên.';
      });
    }
  }

  Future<void> _handleResetDefault() async {
    if (_busy) return;
    FocusScope.of(context).unfocus();
    await _api.resetToDefaultBaseUrl();
    if (!mounted) return;
    setState(() {
      _ipController.clear();
      _connected = false;
      _isError = false;
      _statusMessage =
          'Đã đặt về mặc định. Hãy nhập IP laptop hoặc bấm Tự dò Wi-Fi.';
    });
  }

  Future<void> _handleConnectAndProceed() async {
    if (_busy) return;
    FocusScope.of(context).unfocus();
    final String raw = _ipController.text.trim();

    setState(() {
      _busy = true;
      _isError = false;
      _statusMessage = raw.isEmpty
          ? 'Đang tự dò Server trước khi vào Đăng nhập...'
          : 'Đang kết nối tới $raw...';
    });

    bool ok = false;
    String? failMessage;

    if (raw.isEmpty) {
      final String? found = await _api.ensureConnectedBaseUrl(forceRescan: true);
      if (found != null && found.isNotEmpty) {
        ok = true;
        _ipController.text = _formatEditableHost(found);
      } else {
        failMessage =
            'Chưa tìm thấy máy chủ CareNest (:8080). Vui lòng nhập IP laptop đang chạy Backend rồi bấm lại.';
      }
    } else {
      final res = await _api.applyManualServerInput(raw);
      ok = res.ok;
      failMessage = res.message;
      if (ok && res.url != null) {
        _ipController.text = _formatEditableHost(res.url!);
      }
    }

    if (!mounted) return;
    if (!ok) {
      setState(() {
        _busy = false;
        _connected = false;
        _isError = true;
        _statusMessage = failMessage ?? 'Không thể kết nối tới Server.';
      });
      return;
    }

    setState(() {
      _busy = false;
      _connected = true;
      _isError = false;
      _statusMessage = 'Đã kết nối Server thành công!';
    });

    if (widget.popOnSuccess) {
      Navigator.of(context).pop(true);
    } else {
      Navigator.of(context).pushReplacementNamed(AppRoutes.login);
    }
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () => FocusScope.of(context).unfocus(),
      child: Scaffold(
        backgroundColor: AppColors.background,
        body: SafeArea(
          child: LayoutBuilder(
            builder: (BuildContext context, BoxConstraints constraints) {
              return SingleChildScrollView(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: Center(
                  child: ConstrainedBox(
                    constraints: BoxConstraints(
                      maxWidth: 440,
                      minHeight: constraints.maxHeight,
                    ),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        const SizedBox(height: 16),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 24,
                            vertical: 16,
                          ),
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(18),
                            border: Border.all(
                              color: AppColors.cardBorder,
                              width: 1,
                            ),
                            boxShadow: const [
                              BoxShadow(
                                color: AppColors.shadow,
                                blurRadius: 12,
                                offset: Offset(0, 4),
                              ),
                            ],
                          ),
                          child: Image.asset(
                            _logoAssetPath,
                            height: 40,
                            fit: BoxFit.contain,
                            semanticLabel: 'CareNest',
                          ),
                        ),
                        const SizedBox(height: 20),
                        Container(
                          width: 60,
                          height: 60,
                          decoration: BoxDecoration(
                            color: AppColors.primary,
                            borderRadius: BorderRadius.circular(16),
                          ),
                          alignment: Alignment.center,
                          child: const Icon(
                            Icons.router_rounded,
                            size: 30,
                            color: Colors.white,
                          ),
                        ),
                        const SizedBox(height: 14),
                        const Text(
                          'Kết nối Máy chủ',
                          textAlign: TextAlign.center,
                          style: AppTextStyles.heading1,
                        ),
                        const SizedBox(height: 6),
                        const Text(
                          'Đồng bộ địa chỉ IP của Laptop chạy Backend (:8080) trước khi đăng nhập',
                          textAlign: TextAlign.center,
                          style: AppTextStyles.subtitle,
                        ),
                        const SizedBox(height: 20),
                        AuthCard(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              const AuthFieldLabel('Địa chỉ Backend'),
                              const SizedBox(height: 6),
                              const Text(
                                'VD: 192.168.43.5 hoặc 192.168.1.2:8080 hoặc xxx.trycloudflare.com',
                                style: TextStyle(
                                  fontSize: 12,
                                  color: AppColors.textSecondary,
                                ),
                              ),
                              const SizedBox(height: 10),
                              TextField(
                                controller: _ipController,
                                keyboardType: TextInputType.url,
                                textInputAction: TextInputAction.done,
                                onSubmitted: (_) => _handleConnectAndProceed(),
                                onChanged: (_) {
                                  if (_connected || _isError) {
                                    setState(() {
                                      _connected = false;
                                      _isError = false;
                                    });
                                  }
                                },
                                decoration: buildAuthInputDecoration(
                                  context: context,
                                  hintText: '192.168.1.2:8080',
                                  prefixIcon: Icons.dns_rounded,
                                  suffixIcon: _ipController.text.isNotEmpty
                                      ? IconButton(
                                          tooltip: 'Xóa',
                                          icon: const Icon(
                                            Icons.clear_rounded,
                                            size: 18,
                                            color: AppColors.textSecondary,
                                          ),
                                          onPressed: _busy
                                              ? null
                                              : () {
                                                  setState(() {
                                                    _ipController.clear();
                                                    _connected = false;
                                                    _isError = false;
                                                    _statusMessage = null;
                                                  });
                                                },
                                        )
                                      : null,
                                ),
                              ),
                              const SizedBox(height: 12),
                              SizedBox(
                                width: double.infinity,
                                height: 44,
                                child: OutlinedButton.icon(
                                  onPressed: _busy ? null : _handleAutoDiscover,
                                  icon: const Icon(
                                    Icons.wifi_find_rounded,
                                    size: 18,
                                  ),
                                  label: const Text(
                                    'Tự dò Wi-Fi',
                                    maxLines: 1,
                                    softWrap: false,
                                    style: TextStyle(fontWeight: FontWeight.w600),
                                  ),
                                  style: OutlinedButton.styleFrom(
                                    foregroundColor: AppColors.primary,
                                    side: BorderSide(
                                      color: AppColors.primary
                                          .withValues(alpha: 0.38),
                                    ),
                                    shape: RoundedRectangleBorder(
                                      borderRadius: BorderRadius.circular(10),
                                    ),
                                  ),
                                ),
                              ),
                              const SizedBox(height: 10),
                              Row(
                                children: [
                                  Expanded(
                                    child: SizedBox(
                                      height: 44,
                                      child: OutlinedButton.icon(
                                        onPressed: _busy
                                            ? null
                                            : _handleTestConnection,
                                        icon: const Icon(
                                          Icons.network_check_rounded,
                                          size: 17,
                                        ),
                                        label: const Text(
                                          'Thử',
                                          maxLines: 1,
                                          softWrap: false,
                                          style: TextStyle(
                                            fontWeight: FontWeight.w600,
                                          ),
                                        ),
                                        style: OutlinedButton.styleFrom(
                                          foregroundColor: AppColors.primary,
                                          side: BorderSide(
                                            color: AppColors.primary
                                                .withValues(alpha: 0.38),
                                          ),
                                          shape: RoundedRectangleBorder(
                                            borderRadius:
                                                BorderRadius.circular(10),
                                          ),
                                        ),
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: SizedBox(
                                      height: 44,
                                      child: OutlinedButton.icon(
                                        onPressed:
                                            _busy ? null : _handleResetDefault,
                                        icon: const Icon(
                                          Icons.restart_alt_rounded,
                                          size: 17,
                                        ),
                                        label: const Text(
                                          'Mặc định',
                                          maxLines: 1,
                                          softWrap: false,
                                          style: TextStyle(
                                            fontWeight: FontWeight.w600,
                                          ),
                                        ),
                                        style: OutlinedButton.styleFrom(
                                          foregroundColor:
                                              AppColors.textSecondary,
                                          side: const BorderSide(
                                            color: AppColors.inputBorder,
                                          ),
                                          shape: RoundedRectangleBorder(
                                            borderRadius:
                                                BorderRadius.circular(10),
                                          ),
                                        ),
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                              if (_statusMessage != null) ...[
                                const SizedBox(height: 12),
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 12,
                                    vertical: 10,
                                  ),
                                  decoration: BoxDecoration(
                                    color: _isError
                                        ? AppColors.danger.withValues(alpha: 0.08)
                                        : _connected
                                            ? AppColors.primary
                                                .withValues(alpha: 0.1)
                                            : AppColors.background,
                                    borderRadius: BorderRadius.circular(10),
                                    border: Border.all(
                                      color: _isError
                                          ? AppColors.danger.withValues(alpha: 0.35)
                                          : _connected
                                              ? AppColors.primary
                                                  .withValues(alpha: 0.35)
                                              : AppColors.cardBorder,
                                    ),
                                  ),
                                  child: Row(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      if (_busy)
                                        const Padding(
                                          padding: EdgeInsets.only(top: 2),
                                          child: SizedBox(
                                            width: 15,
                                            height: 15,
                                            child: CircularProgressIndicator(
                                              strokeWidth: 2,
                                            ),
                                          ),
                                        )
                                      else
                                        Icon(
                                          _isError
                                              ? Icons.error_outline_rounded
                                              : _connected
                                                  ? Icons.check_circle_rounded
                                                  : Icons.info_outline_rounded,
                                          size: 17,
                                          color: _isError
                                              ? AppColors.danger
                                              : AppColors.primary,
                                        ),
                                      const SizedBox(width: 8),
                                      Expanded(
                                        child: Text(
                                          _statusMessage!,
                                          style: TextStyle(
                                            fontSize: 12.5,
                                            fontWeight: FontWeight.w500,
                                            color: _isError
                                                ? AppColors.danger
                                                : _connected
                                                    ? AppColors.primary
                                                    : AppColors.textPrimary,
                                          ),
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                              const SizedBox(height: 16),
                              AuthPrimaryButton(
                                label: _busy
                                    ? 'Đang kết nối Server...'
                                    : widget.popOnSuccess
                                        ? 'Lưu & Quay lại Đăng nhập'
                                        : 'Lưu & Vào Đăng nhập',
                                onPressed: _busy ? () {} : _handleConnectAndProceed,
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 18),
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        ),
      ),
    );
  }
}
