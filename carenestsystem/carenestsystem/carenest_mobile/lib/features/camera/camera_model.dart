/// Mô hình thiết bị camera tương ứng bảng `devices` (`device_type = 'camera'`).
class CameraModel {
  const CameraModel({
    required this.id,
    required this.userId,
    required this.deviceName,
    required this.serialNumber,
    this.streamUrl,
    required this.status,
  });

  final int id;
  final int userId;
  final String deviceName;
  final String serialNumber;
  final String? streamUrl;
  final String status;

  factory CameraModel.fromJson(Map<String, dynamic> json) {
    return CameraModel(
      id: (json['id'] as num).toInt(),
      userId: ((json['user_id'] ?? json['userId']) as num).toInt(),
      deviceName:
          (json['device_name'] as String?) ?? (json['deviceName'] as String?) ?? '',
      serialNumber: (json['serial_number'] as String?) ??
          (json['serialNumber'] as String?) ??
          '',
      streamUrl:
          (json['stream_url'] as String?) ?? (json['streamUrl'] as String?),
      status: (json['status'] as String?) ?? 'offline',
    );
  }
}
