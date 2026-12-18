import 'dart:async';
import 'dart:convert';
import 'dart:io';

class WatchLanDiscoveryResult {
  const WatchLanDiscoveryResult({
    this.foundUrl,
    this.watchIps = const <String>[],
    this.scannedSubnets = const <String>[],
  });

  final String? foundUrl;
  final List<String> watchIps;
  final List<String> scannedSubnets;

  bool get found => foundUrl != null && foundUrl!.isNotEmpty;
}

/// Kiểm tra một URL có phải CareNest Backend đang chạy hay không (`/api/v1/auth/ping`).
Future<bool> verifyCareNestWatchBackendUrl(
  String baseUrl, {
  Duration timeout = const Duration(milliseconds: 850),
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

/// Quét mạng Wi-Fi/LAN mà đồng hồ đang kết nối để tìm Backend CareNest (cổng 8080).
Future<WatchLanDiscoveryResult> discoverCareNestWatchBackend({
  int port = 8080,
  String? currentBaseUrl,
}) async {
  final List<_WatchLanSubnet> subnets = await _collectConnectedLanSubnets();
  final List<String> watchIps = subnets.map((s) => s.ip).toList(growable: false);
  final List<String> scannedSubnets =
      subnets.map((s) => '${s.prefix}.x').toList(growable: false);

  final List<String> fastCandidates = <String>[
    if (currentBaseUrl != null && currentBaseUrl.trim().isNotEmpty)
      currentBaseUrl.trim(),
    'http://127.0.0.1:$port/api/v1',
    if (Platform.isAndroid) 'http://10.0.2.2:$port/api/v1',
  ];
  final List<String> uniqueFast = <String>[];
  for (final String url in fastCandidates) {
    if (!uniqueFast.contains(url)) uniqueFast.add(url);
  }

  final List<Future<String?>> fastProbes = <Future<String?>>[
    for (final String url in uniqueFast)
      verifyCareNestWatchBackendUrl(
        url,
        timeout: const Duration(milliseconds: 650),
      ).then((bool ok) => ok ? url : null),
    _udpDiscover(subnets, port: port),
  ];
  final List<String?> fastHits = await Future.wait(fastProbes);
  for (final String? hit in fastHits) {
    if (hit != null) {
      return WatchLanDiscoveryResult(
        foundUrl: hit,
        watchIps: watchIps,
        scannedSubnets: scannedSubnets,
      );
    }
  }

  for (final _WatchLanSubnet subnet in subnets) {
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
              timeout: const Duration(milliseconds: 300),
            );
            sock.destroy();
            final String url = 'http://$ip:$port/api/v1';
            final bool ok = await verifyCareNestWatchBackendUrl(
              url,
              timeout: const Duration(milliseconds: 800),
            );
            return ok ? url : null;
          } catch (_) {
            return null;
          }
        }),
      );

      for (final String? found in hits) {
        if (found != null) {
          return WatchLanDiscoveryResult(
            foundUrl: found,
            watchIps: watchIps,
            scannedSubnets: scannedSubnets,
          );
        }
      }
    }
  }

  return WatchLanDiscoveryResult(
    foundUrl: null,
    watchIps: watchIps,
    scannedSubnets: scannedSubnets,
  );
}

class _WatchLanSubnet {
  const _WatchLanSubnet({
    required this.ip,
    required this.prefix,
    required this.selfLastOctet,
    required this.priority,
  });

  final String ip;
  final String prefix;
  final int selfLastOctet;
  final int priority;
}

Future<List<_WatchLanSubnet>> _collectConnectedLanSubnets() async {
  final List<_WatchLanSubnet> subnets = <_WatchLanSubnet>[];
  try {
    final List<NetworkInterface> ifaces = await NetworkInterface.list(
      type: InternetAddressType.IPv4,
      includeLoopback: false,
    );
    for (final NetworkInterface iface in ifaces) {
      final String ifaceLower = iface.name.toLowerCase();
      if (ifaceLower.contains('rmnet') ||
          ifaceLower.contains('ccmni') ||
          ifaceLower.contains('pdp') ||
          ifaceLower.contains('tun') ||
          ifaceLower.contains('ppp') ||
          ifaceLower.contains('dummy')) {
        continue;
      }
      final bool isWlan = ifaceLower.contains('wlan') ||
          ifaceLower.contains('wi-fi') ||
          ifaceLower.contains('wifi') ||
          ifaceLower.contains('eth') ||
          ifaceLower.contains('en');
      for (final InternetAddress addr in iface.addresses) {
        final String ip = addr.address;
        if (!_isPrivateLanIpv4(ip)) continue;
        final List<String> parts = ip.split('.');
        final int selfOctet = int.tryParse(parts[3]) ?? -1;
        final String prefix = '${parts[0]}.${parts[1]}.${parts[2]}';
        final int priority = (isWlan ? 0 : 10) + (ip.startsWith('192.168.') ? 0 : 5);
        if (!subnets.any((s) => s.prefix == prefix)) {
          subnets.add(
            _WatchLanSubnet(
              ip: ip,
              prefix: prefix,
              selfLastOctet: selfOctet,
              priority: priority,
            ),
          );
        }
      }
    }
    subnets.sort((a, b) => a.priority.compareTo(b.priority));
  } catch (_) {}
  return subnets;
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

Future<String?> _udpDiscover(
  List<_WatchLanSubnet> subnets, {
  required int port,
  int udpPort = 48080,
}) async {
  RawDatagramSocket? socket;
  try {
    socket = await RawDatagramSocket.bind(InternetAddress.anyIPv4, 0);
    socket.broadcastEnabled = true;

    final Completer<String?> completer = Completer<String?>();
    final List<int> magic = utf8.encode('CARENEST_DISCOVER');

    final StreamSubscription<RawSocketEvent> sub =
        socket.listen((RawSocketEvent event) {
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

    final Set<String> targets = <String>{
      '255.255.255.255',
      for (final _WatchLanSubnet subnet in subnets) '${subnet.prefix}.255',
    };
    for (final String target in targets) {
      try {
        socket.send(magic, InternetAddress(target), udpPort);
      } catch (_) {}
    }

    final String? candidate = await completer.future.timeout(
      const Duration(milliseconds: 600),
      onTimeout: () => null,
    );
    await sub.cancel();
    if (candidate != null &&
        await verifyCareNestWatchBackendUrl(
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
