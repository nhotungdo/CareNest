import 'package:carenest_mobile/core/network/api_client.dart';

/// Dịch vụ gọi API xác thực người dùng theo hợp đồng Spring Boot `/api/v1/auth/login`.
class AuthService {
  AuthService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient.shared;

  final ApiClient _apiClient;

  Future<String> login({
    required String identifier,
    required String password,
    String accountType = 'FAMILY_MEMBER',
  }) async {
    final Map<String, dynamic> response = await _apiClient.post(
      '/auth/login',
      body: <String, dynamic>{
        'identifier': identifier.trim(),
        'password': password,
        'accountType': accountType,
      },
    );

    final Map<String, dynamic> data =
        (response['data'] as Map<String, dynamic>?) ?? response;
    final String token = (data['accessToken'] as String?) ?? '';
    if (token.isEmpty) {
      throw const ApiException(
        statusCode: 500,
        message: 'Máy chủ không trả về accessToken',
      );
    }
    _apiClient.setAuthToken(token);
    _apiClient.currentAccountType = accountType;

    try {
      final Map<String, dynamic> eldersRes =
          await _apiClient.get('/elders?page=0&size=10');
      final Map<String, dynamic> pageData =
          (eldersRes['data'] as Map<String, dynamic>?) ?? <String, dynamic>{};
      final List<dynamic> items =
          (pageData['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (items.isNotEmpty) {
        final Map<String, dynamic> firstElder =
            items.first as Map<String, dynamic>;
        _apiClient.currentElderId = firstElder['id'] as String?;
        _apiClient.currentElderName = firstElder['fullName'] as String?;
      }
    } catch (_) {
      // Giữ token đã đăng nhập ngay cả khi chưa có elder nào được gán.
    }

    return token;
  }
}
