import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/camera/camera_model.dart';

/// Dịch vụ quản lý danh sách và luồng camera qua `/api/v1/cameras`.
class CameraService {
  CameraService({ApiClient? apiClient}) : _apiClient = apiClient ?? ApiClient();

  final ApiClient _apiClient;

  Future<List<CameraModel>> getCameras() async {
    final Map<String, dynamic> response = await _apiClient.get('/cameras');
    final List<dynamic> items = (response['data'] as List<dynamic>?) ?? const [];
    return items
        .map((dynamic e) => CameraModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }
}
