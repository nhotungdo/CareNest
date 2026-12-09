import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/auth/user_model.dart';

/// Dịch vụ gọi API xác thực người dùng.
class AuthService {
  AuthService({ApiClient? apiClient}) : _apiClient = apiClient ?? ApiClient();

  final ApiClient _apiClient;

  Future<void> authenticate({
    required String identifier,
    required String password,
    required String accountType,
  }) async {
    _apiClient.setAuthToken(null);
    final response = await _apiClient.post(
      '/auth/login',
      body: {
        'identifier': identifier,
        'password': password,
        'accountType': accountType,
      },
    );
    final data = response['data'];
    final token = data is Map<String, dynamic> ? data['accessToken'] : null;
    if (token is! String || token.trim().isEmpty) {
      throw const ApiException(message: 'Máy chủ chưa cấp phiên đăng nhập.');
    }
    _apiClient.setAuthToken(token);
  }

  Future<({String token, UserModel user})> login({
    required String phone,
    required String password,
  }) async {
    final Map<String, dynamic> response = await _apiClient.post(
      '/auth/login',
      body: <String, dynamic>{'phone': phone, 'password': password},
    );

    final Map<String, dynamic> data =
        (response['data'] as Map<String, dynamic>?) ?? response;
    final String token = (data['token'] as String?) ?? '';
    _apiClient.setAuthToken(token);

    return (
      token: token,
      user: UserModel.fromJson(data['user'] as Map<String, dynamic>),
    );
  }

  Future<void> requestPasswordReset({required String phone}) async {
    await _apiClient.post(
      '/auth/forgot-password',
      body: <String, dynamic>{'phone': phone},
    );
  }

  Future<void> verifySecurityPin({
    required String phone,
    required String pin,
  }) async {
    await _apiClient.post(
      '/auth/verify-pin',
      body: <String, dynamic>{'phone': phone, 'pin': pin},
    );
  }

  Future<void> resetPassword({
    required String phone,
    required String pin,
    required String newPassword,
  }) async {
    await _apiClient.post(
      '/auth/reset-password',
      body: <String, dynamic>{
        'phone': phone,
        'pin': pin,
        'newPassword': newPassword,
      },
    );
  }
}
