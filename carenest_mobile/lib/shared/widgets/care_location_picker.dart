import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:geocoding/geocoding.dart';
import 'package:latlong2/latlong.dart';

LatLng? carePointFromJson(Object? value) {
  if (value is! Map) return null;
  final latitude = value['latitude'];
  final longitude = value['longitude'];
  if (latitude is! num || longitude is! num) return null;
  return LatLng(latitude.toDouble(), longitude.toDouble());
}

Map<String, double> carePointJson(LatLng point) => {
  'latitude': point.latitude,
  'longitude': point.longitude,
};

class CareLocationButton extends StatelessWidget {
  const CareLocationButton({
    super.key,
    required this.address,
    required this.point,
    required this.onConfirmed,
    this.lookupAddress,
  });

  final TextEditingController address;
  final LatLng? point;
  final ValueChanged<LatLng>? onConfirmed;
  final String Function()? lookupAddress;

  Future<void> _open(BuildContext context) async {
    final text = address.text.trim();
    if (text.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Nhập địa chỉ trước khi chọn vị trí.')),
      );
      return;
    }
    final query = lookupAddress?.call() ?? text;
    final result = await showDialog<LatLng>(
      context: context,
      builder: (_) => _CareLocationDialog(address: query, initialPoint: point),
    );
    if (context.mounted &&
        result != null &&
        address.text.trim() == text &&
        (lookupAddress?.call() ?? text) == query) {
      onConfirmed?.call(result);
    }
  }

  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.centerLeft,
    child: OutlinedButton.icon(
      onPressed: onConfirmed == null ? null : () => _open(context),
      icon: Icon(
        point == null ? Icons.place_outlined : Icons.check_circle_outline,
      ),
      label: Text(
        point == null
            ? 'Xác nhận vị trí trên bản đồ'
            : 'Đã xác nhận vị trí · Chỉnh ghim',
      ),
    ),
  );
}

class _CareLocationDialog extends StatefulWidget {
  const _CareLocationDialog({required this.address, this.initialPoint});

  final String address;
  final LatLng? initialPoint;

  @override
  State<_CareLocationDialog> createState() => _CareLocationDialogState();
}

class _CareLocationDialogState extends State<_CareLocationDialog> {
  static const _vietnam = LatLng(16.0, 107.9);
  static const _tiles = String.fromEnvironment(
    'CARE_MAP_TILE_URL',
    defaultValue: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
  );
  late LatLng? _point = widget.initialPoint;
  late bool _loading = _point == null;
  bool _hasSuggestion = true;
  double _zoom = 17;

  @override
  void initState() {
    super.initState();
    if (_loading) _lookup();
  }

  Future<void> _lookup() async {
    LatLng? suggestion;
    try {
      final locations = await Geocoding()
          .locationFromAddress('${widget.address}, Việt Nam')
          .timeout(const Duration(seconds: 8));
      if (locations.isNotEmpty) {
        final location = locations.first;
        suggestion = LatLng(location.latitude, location.longitude);
      }
    } catch (_) {
      // Manual placement stays available when the platform lookup fails.
    }
    if (!mounted) return;
    setState(() {
      _loading = false;
      _point = suggestion;
      _hasSuggestion = suggestion != null;
      _zoom = suggestion == null ? 5 : 17;
    });
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    title: const Text('Xác nhận vị trí'),
    content: SizedBox(
      width: 500,
      height: 355,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(widget.address, maxLines: 2, overflow: TextOverflow.ellipsis),
          const SizedBox(height: 8),
          Text(
            _hasSuggestion
                ? 'Kéo bản đồ để đưa ghim đến đúng cổng hoặc lối vào.'
                : 'Chưa tìm thấy địa chỉ. Phóng to và kéo bản đồ đến đúng lối vào.',
          ),
          const SizedBox(height: 8),
          Expanded(
            child: _loading
                ? const Center(child: CircularProgressIndicator())
                : Stack(
                    fit: StackFit.expand,
                    children: [
                      FlutterMap(
                        options: MapOptions(
                          initialCenter: _point ?? _vietnam,
                          initialZoom: _point == null ? 5 : 17,
                          maxZoom: 19,
                          interactionOptions: const InteractionOptions(
                            flags:
                                InteractiveFlag.all & ~InteractiveFlag.rotate,
                          ),
                          onPositionChanged: (camera, hasGesture) {
                            if (hasGesture) {
                              setState(() {
                                _point = camera.center;
                                _zoom = camera.zoom;
                              });
                            }
                          },
                        ),
                        children: [
                          TileLayer(
                            urlTemplate: _tiles,
                            userAgentPackageName: 'com.example.carenest_mobile',
                            maxNativeZoom: 19,
                          ),
                        ],
                      ),
                      const Center(
                        child: IgnorePointer(
                          child: FractionalTranslation(
                            translation: Offset(0, -0.5),
                            child: Icon(
                              Icons.location_on,
                              color: Colors.red,
                              size: 38,
                            ),
                          ),
                        ),
                      ),
                      Positioned(
                        right: 0,
                        bottom: 0,
                        child: ColoredBox(
                          color: Theme.of(context).colorScheme.surface,
                          child: const Text(' © OpenStreetMap contributors '),
                        ),
                      ),
                    ],
                  ),
          ),
        ],
      ),
    ),
    actions: [
      TextButton(
        onPressed: () => Navigator.pop(context),
        child: const Text('Hủy'),
      ),
      FilledButton(
        onPressed: _point == null || _zoom < 16
            ? null
            : () => Navigator.pop(context, _point),
        child: const Text('Xác nhận ghim'),
      ),
    ],
  );
}
