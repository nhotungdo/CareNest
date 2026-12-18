import 'package:flutter/material.dart';

import 'package:carenest_watch/watch_api_client.dart';
import 'package:carenest_watch/watch_server_discovery.dart';

/// Hộp thoại cho phép đổi IP Hotspot / URL Tunnel của Backend ngay trên đồng hồ Wear OS.
Future<bool> showWatchServerConfigDialog(
  BuildContext context,
  WatchApiClient api,
) async {
  final bool? saved = await showDialog<bool>(
    context: context,
    builder: (BuildContext ctx) => _WatchServerConfigDialog(api: api),
  );
  return saved == true;
}

class _WatchServerConfigDialog extends StatefulWidget {
  const _WatchServerConfigDialog({required this.api});

  final WatchApiClient api;

  @override
  State<_WatchServerConfigDialog> createState() =>
      _WatchServerConfigDialogState();
}

class _WatchServerConfigDialogState extends State<_WatchServerConfigDialog> {
  late final TextEditingController _controller;
  bool _testing = false;
  bool _saving = false;
  bool _discovering = false;
  String? _statusMessage;
  bool _statusIsError = false;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(text: widget.api.displayServerHost);
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _handleTest() async {
    if (_testing || _saving || _discovering) return;
    setState(() {
      _testing = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      final String normalized =
          await widget.api.testServerConnection(_controller.text);
      if (!mounted) return;
      setState(() {
        _statusMessage = 'Kết nối tốt: $normalized';
        _statusIsError = false;
      });
    } on WatchApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.message;
        _statusIsError = true;
      });
    } finally {
      if (mounted) {
        setState(() => _testing = false);
      }
    }
  }

  Future<void> _handleDiscover() async {
    if (_discovering || _testing || _saving) return;
    setState(() {
      _discovering = true;
      _statusMessage = 'Đang dò mạng Wi-Fi đồng hồ...';
      _statusIsError = false;
    });
    try {
      final WatchLanDiscoveryResult result =
          await widget.api.discoverLanServer();
      if (!mounted) return;
      if (result.found) {
        final String display = WatchApiClient.formatDisplayHost(result.foundUrl!);
        _controller.text = display;
        setState(() {
          _statusMessage = 'Tìm thấy: $display (Bấm Lưu)';
          _statusIsError = false;
        });
      } else {
        final String netInfo = result.scannedSubnets.isNotEmpty
            ? ' trên ${result.scannedSubnets.join(', ')}'
            : ' (đồng hồ chưa nối Wi-Fi/LAN)';
        setState(() {
          _statusMessage = 'Không thấy BE cổng 8080$netInfo.';
          _statusIsError = true;
        });
      }
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _statusMessage = 'Không dò được IP trên mạng hiện tại.';
        _statusIsError = true;
      });
    } finally {
      if (mounted) {
        setState(() => _discovering = false);
      }
    }
  }

  Future<void> _handleSave() async {
    if (_saving || _testing || _discovering) return;
    setState(() {
      _saving = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      await widget.api.updateServerUrl(_controller.text);
      if (!mounted) return;
      Navigator.of(context).pop(true);
    } on WatchApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.message;
        _statusIsError = true;
      });
    } finally {
      if (mounted) {
        setState(() => _saving = false);
      }
    }
  }

  Future<void> _handleReset() async {
    if (_saving || _testing || _discovering) return;
    await widget.api.resetServerUrl();
    if (!mounted) return;
    Navigator.of(context).pop(true);
  }

  @override
  Widget build(BuildContext context) {
    final bool busy = _testing || _saving || _discovering;
    return AlertDialog(
      backgroundColor: const Color(0xFF13201E),
      insetPadding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
      contentPadding: const EdgeInsets.fromLTRB(12, 10, 12, 6),
      actionsPadding: const EdgeInsets.fromLTRB(8, 0, 8, 8),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Text(
              'Địa chỉ Backend',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: Color(0xFF81D4C3),
                fontSize: 12,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 4),
            const Text(
              'VD: 192.168.43.5 hoặc xxx.trycloudflare.com',
              textAlign: TextAlign.center,
              style: TextStyle(color: Colors.white60, fontSize: 9),
            ),
            const SizedBox(height: 6),
            TextField(
              key: const ValueKey<String>('watch-server-url-input'),
              controller: _controller,
              enabled: !busy,
              keyboardType: TextInputType.url,
              textInputAction: TextInputAction.done,
              onSubmitted: (_) => _handleSave(),
              style: const TextStyle(color: Colors.white, fontSize: 11),
              decoration: InputDecoration(
                hintText: '192.168.43.5',
                hintStyle: const TextStyle(color: Colors.white38, fontSize: 10),
                filled: true,
                fillColor: const Color(0xFF0A100F),
                isDense: true,
                contentPadding: const EdgeInsets.symmetric(
                  horizontal: 8,
                  vertical: 7,
                ),
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(12),
                  borderSide: const BorderSide(color: Color(0xFF2D6A62)),
                ),
                enabledBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(12),
                  borderSide: const BorderSide(color: Color(0xFF2D6A62)),
                ),
                focusedBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(12),
                  borderSide: const BorderSide(color: Color(0xFF81D4C3)),
                ),
              ),
            ),
            if (_statusMessage != null) ...[
              const SizedBox(height: 5),
              Text(
                _statusMessage!,
                textAlign: TextAlign.center,
                style: TextStyle(
                  color: _statusIsError
                      ? const Color(0xFFFCA5A5)
                      : const Color(0xFF81D4C3),
                  fontSize: 9,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ],
        ),
      ),
      actionsAlignment: MainAxisAlignment.center,
      actions: [
        Wrap(
          alignment: WrapAlignment.center,
          spacing: 4,
          runSpacing: 2,
          children: [
            TextButton(
              key: const ValueKey<String>('watch-server-url-discover'),
              onPressed: busy ? null : _handleDiscover,
              style: TextButton.styleFrom(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                minimumSize: const Size(0, 26),
              ),
              child: Text(
                _discovering ? 'Đang dò...' : 'Dò IP',
                style: const TextStyle(
                  fontSize: 10,
                  color: Color(0xFF5EEAD4),
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
            TextButton(
              key: const ValueKey<String>('watch-server-url-test'),
              onPressed: busy ? null : _handleTest,
              style: TextButton.styleFrom(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                minimumSize: const Size(0, 26),
              ),
              child: Text(
                _testing ? 'Đang thử...' : 'Thử',
                style: const TextStyle(fontSize: 10, color: Color(0xFF81D4C3)),
              ),
            ),
            TextButton(
              key: const ValueKey<String>('watch-server-url-reset'),
              onPressed: busy ? null : _handleReset,
              style: TextButton.styleFrom(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                minimumSize: const Size(0, 26),
              ),
              child: const Text(
                'Mặc định',
                style: TextStyle(fontSize: 10, color: Colors.white60),
              ),
            ),
            FilledButton(
              key: const ValueKey<String>('watch-server-url-save'),
              onPressed: busy ? null : _handleSave,
              style: FilledButton.styleFrom(
                backgroundColor: const Color(0xFF1F6E63),
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
                minimumSize: const Size(0, 26),
              ),
              child: Text(
                _saving ? '...' : 'Lưu',
                style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w700),
              ),
            ),
          ],
        ),
      ],
    );
  }
}
