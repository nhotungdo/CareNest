import 'package:carenest_mobile/core/network/api_client.dart';

/// Kết quả đăng nhập thành công từ `POST /api/v1/auth/login` (Spring Boot).
class AuthSession {
  const AuthSession({
    required this.accessToken,
    required this.phone,
    required this.accountType,
    this.expiresInMs = 0,
  });

  final String accessToken;
  final String phone;
  final String accountType;
  final int expiresInMs;
}

/// Dịch vụ gọi API xác thực người dùng (Phone-Only + JWT).
class AuthService {
  AuthService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient.instance;

  final ApiClient _apiClient;

  /// Đăng nhập bằng SĐT + Mật khẩu vào Spring Boot (`POST /api/v1/auth/login`).
  Future<AuthSession> login({
    required String phone,
    required String password,
    String accountType = 'FAMILY_MEMBER',
  }) async {
    final String normalizedPhone = phone.replaceAll(RegExp(r'\s+'), '').trim();
    final ApiHttpResult result = await _apiClient.postResult(
      '/auth/login',
      includeAuth: false,
      body: <String, dynamic>{
        'identifier': normalizedPhone,
        'password': password,
        'accountType': accountType,
      },
    );

    final Map<String, dynamic> data =
        (result.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    final String token = (data['accessToken'] as String?) ??
        (data['token'] as String?) ??
        '';
    if (token.isEmpty) {
      throw const ApiException(
        message: 'Máy chủ không trả về mã xác thực (accessToken).',
      );
    }

    _apiClient.setAuthToken(token, phone: normalizedPhone);

    return AuthSession(
      accessToken: token,
      phone: normalizedPhone,
      accountType: accountType,
      expiresInMs: (data['expiresInMs'] as num?)?.toInt() ?? 0,
    );
  }

  void logout() {
    _apiClient.clearSession();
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
      body: <String, dynamic>{
        'phone': phone,
        'pin': pin,
      },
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
