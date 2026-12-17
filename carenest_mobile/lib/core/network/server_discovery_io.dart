import 'dart:async';
import 'dart:convert';
import 'dart:io';

Future<bool> verifyCareNestServerBaseUrl(
  String baseUrl, {
  Duration timeout = const Duration(milliseconds: 900),
}) async {
  final Duration effectiveTimeout = baseUrl.startsWith('https://')
      ? const Duration(milliseconds: 2200)
      : timeout;
  final HttpClient client = HttpClient()..connectionTimeout = effectiveTimeout;
  try {
    final Uri pingUri = Uri.parse('$baseUrl/auth/ping');
    final HttpClientRequest req =
        await client.getUrl(pingUri).timeout(effectiveTimeout);
    req.persistentConnection = false;
    req.headers.set('ngrok-skip-browser-warning', 'true');
    final HttpClientResponse res = await req.close().timeout(effectiveTimeout);
    final String body =
        await res.transform(utf8.decoder).join().timeout(effectiveTimeout);

    if (res.statusCode == 200 && body.contains('carenest-backend')) {
      return true;
    }

    // Tương thích ngược với Backend bản cũ chưa có endpoint `/auth/ping`:
    // `/auth/me` khi chưa có JWT sẽ trả HTTP 401 JSON của CareNest.
    if (res.statusCode == 401 || res.statusCode == 403) {
      final Uri meUri = Uri.parse('$baseUrl/auth/me');
      final HttpClientRequest meReq =
          await client.getUrl(meUri).timeout(effectiveTimeout);
      meReq.persistentConnection = false;
      meReq.headers.set('ngrok-skip-browser-warning', 'true');
      final HttpClientResponse meRes =
          await meReq.close().timeout(effectiveTimeout);
      final String meBody =
          await meRes.transform(utf8.decoder).join().timeout(effectiveTimeout);
      if (meRes.statusCode == 401 &&
          (meBody.contains('"success"') || meBody.contains('"message"'))) {
        return true;
      }
    }
    return false;
  } catch (_) {
    return false;
  } finally {
    client.close(force: true);
  }
}

Future<String?> discoverCareNestServerBaseUrl({
  String? cachedUrl,
  String? envUrl,
  String? publicUrl,
  int port = 8080,
}) async {
  // 1) Kiểm tra song song các ứng viên ưu tiên (env, USB adb reverse, URL đã nhớ, emulator, UDP LAN).
  final List<String> fastCandidates = <String>[
    if (envUrl != null && envUrl.trim().isNotEmpty) envUrl.trim(),
    'http://127.0.0.1:$port/api/v1',
    if (cachedUrl != null && cachedUrl.trim().isNotEmpty) cachedUrl.trim(),
    if (Platform.isAndroid) 'http://10.0.2.2:$port/api/v1',
  ];
  final List<String> uniqueFast = <String>[];
  for (final String url in fastCandidates) {
    if (!uniqueFast.contains(url)) uniqueFast.add(url);
  }

  final List<String> udpDiscovered = await _discoverViaUdpAndFastProbes(
    uniqueFast,
    port: port,
  );
  if (udpDiscovered.isNotEmpty) {
    return udpDiscovered.first;
  }

  // 2) Quét nhanh subnet Wi-Fi `/24` của điện thoại (khi ở trên cùng Wi-Fi/Hotspot với máy chủ).
  final String? lanFound = await _scanLocalSubnetsForBackend(port: port);
  if (lanFound != null) {
    return lanFound;
  }

  // 3) Dự phòng cuối cho trường hợp chạy 4G/5G hoặc Wi-Fi khác mạng qua Tunnel/Cloud URL.
  final String trimmedPublic = (publicUrl ?? '').trim();
  if (trimmedPublic.isNotEmpty &&
      await verifyCareNestServerBaseUrl(trimmedPublic)) {
    return trimmedPublic;
  }
  return null;
}

Future<List<String>> _discoverViaUdpAndFastProbes(
  List<String> fastUrls, {
  required int port,
}) async {
  final List<Future<String?>> probes = <Future<String?>>[
    for (final String url in fastUrls)
      verifyCareNestServerBaseUrl(
        url,
        timeout: url.contains('10.0.2.2')
            ? const Duration(milliseconds: 550)
            : const Duration(milliseconds: 900),
      ).then((bool ok) => ok ? url : null),
    _udpBroadcastDiscover(port: port),
  ];

  final List<String?> results = await Future.wait(probes);
  // Giữ đúng thứ tự ưu tiên: env/cached/127.0.0.1/10.0.2.2 -> UDP LAN.
  return results.whereType<String>().toList(growable: false);
}

Future<String?> _udpBroadcastDiscover({
  required int port,
  int udpPort = 48080,
}) async {
  RawDatagramSocket? socket;
  try {
    socket = await RawDatagramSocket.bind(InternetAddress.anyIPv4, 0);
    socket.broadcastEnabled = true;

    final Completer<String?> completer = Completer<String?>();
    final List<int> magic = utf8.encode('CARENEST_DISCOVER');

    late final StreamSubscription<RawSocketEvent> sub;
    sub = socket.listen((RawSocketEvent event) {
      if (event != RawSocketEvent.read) return;
      final Datagram? d = socket?.receive();
      if (d == null) return;
      try {
        final String text = utf8.decode(d.data, allowMalformed: true);
        if (!text.contains('carenest-backend')) return;
        int targetPort = port;
        try {
          final Object? parsed = jsonDecode(text);
          if (parsed is Map<String, dynamic> && parsed['port'] is int) {
            targetPort = parsed['port'] as int;
          }
        } catch (_) {}
        final String url = 'http://${d.address.address}:$targetPort/api/v1';
        if (!completer.isCompleted) {
          completer.complete(url);
        }
      } catch (_) {}
    });

    final Set<String> targets = <String>{'255.255.255.255'};
    try {
      final List<NetworkInterface> ifaces = await NetworkInterface.list(
        type: InternetAddressType.IPv4,
        includeLoopback: false,
      );
      for (final NetworkInterface iface in ifaces) {
        for (final InternetAddress addr in iface.addresses) {
          final List<String> parts = addr.address.split('.');
          if (parts.length == 4) {
            targets.add('${parts[0]}.${parts[1]}.${parts[2]}.255');
          }
        }
      }
    } catch (_) {}

    for (final String target in targets) {
      try {
        socket.send(magic, InternetAddress(target), udpPort);
      } catch (_) {}
    }

    final String? candidate = await completer.future.timeout(
      const Duration(milliseconds: 650),
      onTimeout: () => null,
    );
    await sub.cancel();
    if (candidate != null &&
        await verifyCareNestServerBaseUrl(
          candidate,
          timeout: const Duration(milliseconds: 800),
        )) {
      return candidate;
    }
    return null;
  } catch (_) {
    return null;
  } finally {
    socket?.close();
  }
}

bool _isPrivateLanIpv4(String ip) {
  final List<String> parts = ip.split('.');
  if (parts.length != 4) return false;
  final int a = int.tryParse(parts[0]) ?? -1;
  final int b = int.tryParse(parts[1]) ?? -1;
  if (a == 192 && b == 168) return true;
  if (a == 10) return true;
  if (a == 172 && b >= 16 && b <= 31) return true;
  return false;
}

bool _isCandidateLanInterface(String ifaceName, String ip) {
  final String lower = ifaceName.toLowerCase();
  if (lower.contains('rmnet') ||
      lower.contains('ccmni') ||
      lower.contains('pdp') ||
      lower.contains('tun') ||
      lower.contains('ppp') ||
      lower.contains('dummy')) {
    return false;
  }
  return _isPrivateLanIpv4(ip);
}

Future<String?> _scanLocalSubnetsForBackend({required int port}) async {
  try {
    final List<NetworkInterface> ifaces = await NetworkInterface.list(
      type: InternetAddressType.IPv4,
      includeLoopback: false,
    );

    final List<({String prefix, int selfLastOctet, int priority})> subnets =
        <({String prefix, int selfLastOctet, int priority})>[];
    for (final NetworkInterface iface in ifaces) {
      final String ifaceLower = iface.name.toLowerCase();
      final bool isWlan = ifaceLower.contains('wlan') ||
          ifaceLower.contains('wi-fi') ||
          ifaceLower.contains('wifi') ||
          ifaceLower.contains('eth') ||
          ifaceLower.contains('en');
      for (final InternetAddress addr in iface.addresses) {
        final String ip = addr.address;
        if (!_isCandidateLanInterface(iface.name, ip)) continue;
        final List<String> parts = ip.split('.');
        final int selfOctet = int.tryParse(parts[3]) ?? -1;
        final String prefix = '${parts[0]}.${parts[1]}.${parts[2]}';
        final int priority = (isWlan ? 0 : 10) + (ip.startsWith('192.168.') ? 0 : 5);
        if (!subnets.any((s) => s.prefix == prefix)) {
          subnets.add((
            prefix: prefix,
            selfLastOctet: selfOctet,
            priority: priority,
          ));
        }
      }
    }
    subnets.sort((a, b) => a.priority.compareTo(b.priority));

    if (subnets.isEmpty) return null;

    for (final ({String prefix, int selfLastOctet, int priority}) subnet
        in subnets) {
      final List<String> ips = <String>[];
      for (int i = 1; i <= 254; i++) {
        if (i == subnet.selfLastOctet) continue;
        ips.add('${subnet.prefix}.$i');
      }

      const int batchSize = 48;
      for (int offset = 0; offset < ips.length; offset += batchSize) {
        final int end =
            (offset + batchSize < ips.length) ? offset + batchSize : ips.length;
        final List<String> batch = ips.sublist(offset, end);

        final List<String?> hits = await Future.wait(
          batch.map((String ip) async {
            try {
              final Socket sock = await Socket.connect(
                ip,
                port,
                timeout: const Duration(milliseconds: 280),
              );
              sock.destroy();
              final String url = 'http://$ip:$port/api/v1';
              final bool verified = await verifyCareNestServerBaseUrl(
                url,
                timeout: const Duration(milliseconds: 800),
              );
              return verified ? url : null;
            } catch (_) {
              return null;
            }
          }),
        );

        for (final String? found in hits) {
          if (found != null) {
            return found;
          }
        }
      }
    }
  } catch (_) {
    return null;
  }
  return null;
}
