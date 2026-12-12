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

  /// Xác thực trực tiếp (UC-06 Caregiver Profile) và gắn Bearer token vào [_apiClient].
  Future<void> authenticate({
    required String identifier,
    required String password,
    required String accountType,
  }) async {
    _apiClient.setAuthToken(null);
    final ApiHttpResult result = await _apiClient.postResult(
      '/auth/login',
      includeAuth: false,
      body: <String, dynamic>{
        'identifier': identifier,
        'password': password,
        'accountType': accountType,
      },
    );
    final dynamic raw = result.data;
    final Map<String, dynamic> data = raw is Map<String, dynamic>
        ? (raw['data'] is Map<String, dynamic>
            ? raw['data'] as Map<String, dynamic>
            : raw)
        : <String, dynamic>{};
    final dynamic token = data['accessToken'];
    if (token is! String || token.trim().isEmpty) {
      throw const ApiException(message: 'Máy chủ chưa cấp phiên đăng nhập.');
    }
    _apiClient.setAuthToken(token, phone: identifier);
  }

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
    _apiClient.currentAccountType = accountType;

    // Tự động nạp hồ sơ Elder đầu tiên cho AI Companion & Watch settings.
    try {
      final Map<String, dynamic> pageData =
          await _apiClient.get('/elders?page=0&size=10');
      final List<dynamic> items =
          (pageData['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (items.isNotEmpty && items.first is Map<String, dynamic>) {
        final Map<String, dynamic> firstElder =
            items.first as Map<String, dynamic>;
        _apiClient.currentElderId = firstElder['id'] as String?;
        _apiClient.currentElderName = firstElder['fullName'] as String?;
      }
    } catch (_) {
      // Giữ token đã đăng nhập ngay cả khi chưa có elder nào được gán.
    }

    return AuthSession(
      accessToken: token,
      phone: normalizedPhone,
      accountType: accountType,
      expiresInMs: (data['expiresInMs'] as num?)?.toInt() ?? 0,
    );
  }

  /// Đăng nhập nhanh trên đồng hồ Wear OS chỉ bằng số điện thoại Người cao tuổi (`POST /api/v1/auth/watch-login`).
  Future<AuthSession> watchLoginByPhone({
    required String phone,
  }) async {
    final String normalizedPhone = phone.replaceAll(RegExp(r'\s+'), '').trim();
    final ApiHttpResult result = await _apiClient.postResult(
      '/auth/watch-login',
      includeAuth: false,
      body: <String, dynamic>{'phone': normalizedPhone},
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
    _apiClient.currentAccountType = 'ELDER';

    try {
      final Map<String, dynamic> pageData =
          await _apiClient.get('/elders?page=0&size=10');
      final List<dynamic> items =
          (pageData['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (items.isNotEmpty && items.first is Map<String, dynamic>) {
        final Map<String, dynamic> first = items.first as Map<String, dynamic>;
        _apiClient.currentElderId = first['id'] as String?;
        _apiClient.currentElderName = first['fullName'] as String?;
      }
    } catch (_) {
      // Bỏ qua nếu chưa tải được danh sách hồ sơ ngay lúc đăng nhập.
    }

    return AuthSession(
      accessToken: token,
      phone: normalizedPhone,
      accountType: 'ELDER',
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
