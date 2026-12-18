import 'package:flutter/material.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_app_bridge.dart';
import 'package:carenest_watch/watch_home_screen.dart';
import 'package:carenest_watch/watch_server_config_dialog.dart';

/// Màn hình đăng nhập đơn giản cho đồng hồ Wear OS: chỉ cần nhập đúng SĐT người cao tuổi.
class WatchLoginScreen extends StatefulWidget {
  const WatchLoginScreen({
    super.key,
    this.apiClient,
    this.appBridge,
  });

  final WatchApiClient? apiClient;
  final WatchAppBridge? appBridge;

  @override
  State<WatchLoginScreen> createState() => _WatchLoginScreenState();
}

class _WatchLoginScreenState extends State<WatchLoginScreen> {
  late final WatchApiClient _api;
  late final WatchAppBridge _appBridge;
  final TextEditingController _phoneController = TextEditingController();
  bool _restoring = true;
  bool _submitting = false;
  String? _errorText;

  @override
  void initState() {
    super.initState();
    _api = widget.apiClient ?? WatchApiClient();
    _appBridge = widget.appBridge ?? const WatchAppBridge();
    _appBridge.setKeepScreenOn(true);
    _restoreSavedSession();
  }

  Future<void> _restoreSavedSession() async {
    bool restored = _api.isPaired || _api.hasSavedPhone;
    if (!restored) {
      restored = await _api.restoreSession();
    }
    if (!mounted) return;
    if (restored) {
      await Navigator.of(context).pushReplacement(
        MaterialPageRoute<void>(
          builder: (_) => WatchHomeScreen(
            apiClient: _api,
            appBridge: _appBridge,
          ),
        ),
      );
      return;
    }
    setState(() => _restoring = false);
  }

  @override
  void dispose() {
    _phoneController.dispose();
    super.dispose();
  }

  /// Xác thực SĐT người cao tuổi qua `/api/v1/auth/watch-login` và chuyển vào màn hình chính đồng hồ.
  Future<void> _handleLogin() async {
    if (_submitting) return;
    final String phone = _phoneController.text.replaceAll(RegExp(r'\s+'), '').trim();
    if (phone.isEmpty) {
      setState(() => _errorText = 'Vui lòng nhập số điện thoại.');
      return;
    }

    FocusScope.of(context).unfocus();
    setState(() {
      _submitting = true;
      _errorText = null;
    });

    try {
      await _api.loginWithElderPhone(phone);
      if (!mounted) return;
      await Navigator.of(context).pushReplacement(
        MaterialPageRoute<void>(
          builder: (_) => WatchHomeScreen(
            apiClient: _api,
            appBridge: _appBridge,
          ),
        ),
      );
    } on WatchApiException catch (e) {
      if (!mounted) return;
      String message;
      if (e.statusCode == 401 || e.statusCode == 404) {
        message = 'Số điện thoại không đúng hoặc chưa kích hoạt.';
      } else if (e.statusCode == 400) {
        message = 'Số điện thoại không hợp lệ (VD: 0918800001).';
      } else if (e.statusCode == 429) {
        message = 'Thử quá nhiều lần, vui lòng chờ giây lát.';
      } else {
        message = e.message;
      }
      setState(() => _errorText = message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorText = 'Không kết nối được ${_api.displayServerHost}.');
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
  }

  Future<void> _openServerConfig() async {
    final bool saved = await showWatchServerConfigDialog(context, _api);
    if (!saved || !mounted) return;
    setState(() => _errorText = null);
  }

  Future<void> _confirmAndExitApp() async {
    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext ctx) => AlertDialog(
        backgroundColor: const Color(0xFF13201E),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        contentPadding: const EdgeInsets.fromLTRB(14, 14, 14, 8),
        actionsPadding: const EdgeInsets.fromLTRB(10, 0, 10, 10),
        content: const Text(
          'Thoát ứng dụng CareNest?',
          textAlign: TextAlign.center,
          style: TextStyle(
            color: Colors.white,
            fontSize: 12,
            fontWeight: FontWeight.w700,
          ),
        ),
        actionsAlignment: MainAxisAlignment.center,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Ở lại', style: TextStyle(fontSize: 11)),
          ),
          FilledButton(
            key: const ValueKey<String>('watch-login-confirm-exit'),
            style: FilledButton.styleFrom(
              backgroundColor: const Color(0xFFDC2626),
              foregroundColor: Colors.white,
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
              minimumSize: const Size(0, 28),
            ),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Thoát', style: TextStyle(fontSize: 11)),
          ),
        ],
      ),
    );
    if (confirmed == true) {
      await _appBridge.exitApp();
    }
  }

  @override
  Widget build(BuildContext context) {
    final Size size = MediaQuery.sizeOf(context);
    final bool compact = size.shortestSide < 220;

    return PopScope(
      canPop: false,
      child: Scaffold(
      backgroundColor: Colors.black,
      body: SafeArea(
        child: Center(
          child: Container(
            width: size.shortestSide,
            height: size.shortestSide,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: const Color(0xFF0A100F),
              border: Border.all(
                color: const Color(0xFF2D6A62),
                width: 2.5,
              ),
            ),
            child: ClipOval(
              child: Center(
                child: _restoring
                    ? const CircularProgressIndicator(
                        strokeWidth: 2.5,
                        color: Color(0xFF81D4C3),
                      )
                    : SingleChildScrollView(
                  padding: EdgeInsets.symmetric(
                    horizontal: compact ? 22 : 30,
                    vertical: compact ? 16 : 22,
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                        Icons.watch_rounded,
                        color: const Color(0xFF81D4C3),
                        size: compact ? 20 : 24,
                      ),
                      const SizedBox(height: 4),
                      Text(
                        'CareNest',
                        style: TextStyle(
                          color: const Color(0xFF81D4C3),
                          fontWeight: FontWeight.w800,
                          fontSize: compact ? 12 : 14,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        'Nhập SĐT người cao tuổi',
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: Colors.white70,
                          fontSize: compact ? 9.5 : 11,
                        ),
                      ),
                      SizedBox(height: compact ? 8 : 10),
                      TextField(
                        key: const ValueKey<String>('watch-login-phone-input'),
                        controller: _phoneController,
                        keyboardType: TextInputType.phone,
                        textInputAction: TextInputAction.done,
                        textAlign: TextAlign.center,
                        enabled: !_submitting,
                        onSubmitted: (_) => _handleLogin(),
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: compact ? 12 : 14,
                          fontWeight: FontWeight.w600,
                          letterSpacing: 0.6,
                        ),
                        decoration: InputDecoration(
                          hintText: '09xxxxxxxx',
                          hintStyle: const TextStyle(color: Colors.white38),
                          filled: true,
                          fillColor: const Color(0xFF13201E),
                          isDense: true,
                          contentPadding: EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: compact ? 8 : 10,
                          ),
                          border: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(18),
                            borderSide: const BorderSide(color: Color(0xFF2D6A62)),
                          ),
                          enabledBorder: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(18),
                            borderSide: const BorderSide(color: Color(0xFF2D6A62)),
                          ),
                          focusedBorder: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(18),
                            borderSide: const BorderSide(
                              color: Color(0xFF81D4C3),
                              width: 1.5,
                            ),
                          ),
                        ),
                      ),
                      if (_errorText != null) ...[
                        const SizedBox(height: 6),
                        Text(
                          _errorText!,
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            color: const Color(0xFFFCA5A5),
                            fontSize: compact ? 9 : 10.5,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                      SizedBox(height: compact ? 8 : 10),
                      SizedBox(
                        width: double.infinity,
                        child: FilledButton(
                          key: const ValueKey<String>('watch-login-submit'),
                          style: FilledButton.styleFrom(
                            backgroundColor: const Color(0xFF1F6E63),
                            foregroundColor: Colors.white,
                            padding: EdgeInsets.symmetric(
                              vertical: compact ? 7 : 9,
                            ),
                            shape: const StadiumBorder(),
                          ),
                          onPressed: _submitting ? null : _handleLogin,
                          child: _submitting
                              ? const SizedBox(
                                  width: 14,
                                  height: 14,
                                  child: CircularProgressIndicator(
                                    strokeWidth: 2,
                                    color: Colors.white,
                                  ),
                                )
                              : Text(
                                  'Đăng nhập',
                                  style: TextStyle(
                                    fontSize: compact ? 11 : 12.5,
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                        ),
                      ),
                      const SizedBox(height: 6),
                      GestureDetector(
                        key: const ValueKey<String>('watch-server-config-button'),
                        onTap: _submitting ? null : _openServerConfig,
                        child: Container(
                          padding: EdgeInsets.symmetric(
                            horizontal: compact ? 8 : 10,
                            vertical: compact ? 4 : 5,
                          ),
                          decoration: BoxDecoration(
                            color: const Color(0xFF13201E),
                            borderRadius: BorderRadius.circular(14),
                            border: Border.all(
                              color: const Color(0xFF2D6A62),
                            ),
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.settings_ethernet_rounded,
                                size: compact ? 11 : 13,
                                color: const Color(0xFF81D4C3),
                              ),
                              const SizedBox(width: 4),
                              Flexible(
                                child: Text(
                                  _api.displayServerHost,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: TextStyle(
                                    color: const Color(0xFF81D4C3),
                                    fontSize: compact ? 9 : 10.5,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                      const SizedBox(height: 6),
                      TextButton(
                        key: const ValueKey<String>('watch-login-exit-button'),
                        onPressed: _submitting ? null : _confirmAndExitApp,
                        style: TextButton.styleFrom(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 2,
                          ),
                          minimumSize: const Size(0, 24),
                          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                        ),
                        child: Text(
                          'Thoát app',
                          style: TextStyle(
                            color: Colors.white54,
                            fontSize: compact ? 9 : 10,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
      ),
    );
  }
}
