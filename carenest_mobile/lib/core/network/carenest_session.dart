import 'package:flutter/foundation.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/mobile_session_cache.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';

/// Quản lý phiên đăng nhập JWT, OTP Terminal VS Code và Cache lưu tài khoản trên Mobile.
class CareNestSession extends ChangeNotifier {
  CareNestSession._();

  static final CareNestSession instance = CareNestSession._();

  final ApiClient apiClient = ApiClient.instance;
  final MobileSessionCache _cache = MobileSessionCache.instance;

  String? accountId;
  String? role;
  String? fullName;
  String? phone;
  String? email;
  String? recruitmentStatus;
  String? currentElderId;

  void selectElder(String? elderId) {
    currentElderId = elderId;
    notifyListeners();
  }

  bool get isAuthenticated =>
      apiClient.authToken != null && apiClient.authToken!.isNotEmpty;

  bool get isFamilyMember => role == 'FAMILY_MEMBER';
  bool get isSoloElder => role == 'ELDER';
  bool get isCaregiver => role == 'CAREGIVER';
  bool get isApprovedCaregiver => isCaregiver && recruitmentStatus == 'APPROVED';

  /// Khôi phục thông tin tài khoản đã lưu từ Cache khi mở lại ứng dụng Mobile.
  Future<void> restoreFromCache({bool verifyWithServer = true}) async {
    final Map<String, dynamic>? cached = await _cache.read();
    final String? token = cached?['accessToken'] as String?;
    if (cached == null || token == null || token.isEmpty) {
      return;
    }

    apiClient.setAuthToken(token);
    accountId = cached['accountId'] as String?;
    role = cached['role'] as String?;
    fullName = cached['fullName'] as String?;
    phone = cached['phone'] as String?;
    email = cached['email'] as String?;
    recruitmentStatus = cached['recruitmentStatus'] as String?;
    notifyListeners();

    if (verifyWithServer) {
      if (isCaregiver) recruitmentStatus = null;
      await refreshCurrentAccount(clearOnUnauthorized: true);
    }
  }

  Future<void> signInCaregiver({
    required String token,
    required String identifier,
  }) async {
    recruitmentStatus = null;
    await _applyAuthData({
      'accessToken': token,
      'identifier': identifier,
      'role': 'CAREGIVER',
    });
    await refreshCurrentAccount(clearOnUnauthorized: true);
  }

  Future<void> confirmCaregiverApproval(Map<String, dynamic> profile) async {
    if (!isCaregiver || profile['recruitmentStatus'] != 'APPROVED') return;
    recruitmentStatus = 'APPROVED';
    fullName = (profile['fullName'] as String?) ?? fullName;
    await _persistToCache();
    notifyListeners();
  }

  /// Bước 1 Đăng nhập Mobile: Kiểm tra SĐT 10 số + mật khẩu và gửi OTP 6 số ngẫu nhiên về Terminal VS Code.
  Future<void> requestMobileLoginOtp({
    required String phone,
    required String password,
  }) async {
    await apiClient.post(
      '/auth/login/send-otp',
      includeAuth: false,
      body: <String, dynamic>{
        'identifier': phone.trim(),
        'password': password,
        'channel': 'MOBILE',
        'loginMethod': 'PHONE',
      },
    );
  }

  Map<String, dynamic> _unwrap(Map<String, dynamic> res) {
    if (res['data'] is Map<String, dynamic>) {
      return res['data'] as Map<String, dynamic>;
    }
    return res;
  }

  /// Bước 2 Đăng nhập Mobile: Xác minh mã OTP 6 số từ Terminal VS Code và lưu phiên vào Cache.
  Future<void> verifyMobileLoginOtp({
    required String phone,
    required String otpCode,
  }) async {
    final Map<String, dynamic> res = await apiClient.post(
      '/auth/login/verify-otp',
      includeAuth: false,
      body: <String, dynamic>{
        'identifier': phone.trim(),
        'otpCode': otpCode.trim(),
        'channel': 'MOBILE',
        'loginMethod': 'PHONE',
        'rememberMe': true,
      },
    );
    await _applyAuthData(_unwrap(res));
    await refreshCurrentAccount();
  }

  /// Bước 1 Đăng ký Mobile: Kiểm tra SĐT 10 số chưa tồn tại và gửi OTP 6 số ngẫu nhiên về Terminal VS Code.
  Future<void> sendRegisterOtp({
    required String phone,
    required String accountType,
  }) async {
    await apiClient.post(
      '/auth/send-otp',
      includeAuth: false,
      body: <String, dynamic>{
        'phone': phone.trim(),
        'accountType': accountType,
      },
    );
  }

  /// Bước 2 Đăng ký Mobile: Xác thực OTP + tạo tài khoản và tự động lưu vào Cache.
  Future<void> registerMobile(Map<String, dynamic> payload) async {
    final Map<String, dynamic> res = await apiClient.post(
      '/auth/register',
      includeAuth: false,
      body: payload,
    );
    await _applyAuthData(_unwrap(res));
    await refreshCurrentAccount();
  }

  Future<void> refreshCurrentAccount({bool clearOnUnauthorized = false}) async {
    if (!isAuthenticated) {
      return;
    }
    try {
      final Map<String, dynamic> res = await apiClient.get('/auth/me');
      final Map<String, dynamic> me = _unwrap(res);
      if (me.isNotEmpty) {
        accountId = (me['id'] as String?) ?? accountId;
        role = (me['role'] as String?) ?? role;
        fullName = (me['fullName'] as String?) ?? fullName;
        phone = (me['phone'] as String?) ?? phone;
        recruitmentStatus = me['recruitmentStatus'] as String?;
        await _persistToCache();
        notifyListeners();
      }
    } on ApiException catch (e) {
      if (clearOnUnauthorized && e.statusCode == 401) {
        await clearLocalSession();
      }
    } catch (_) {
      // Giữ nguyên phiên cache khi thiết bị ngoại tuyến tạm thời
    }
  }

  Future<void> logout() async {
    if (isAuthenticated) {
      try {
        await apiClient.post('/auth/logout');
      } catch (_) {
        // Ignore stateless logout network error
      }
    }
    await clearLocalSession();
  }

  Future<void> clearLocalSession() async {
    apiClient.setAuthToken(null);
    accountId = null;
    role = null;
    fullName = null;
    phone = null;
    email = null;
    recruitmentStatus = null;
    currentElderId = null;
    await _cache.clear();
    notifyListeners();
  }

  @visibleForTesting
  Future<void> seedCachedSessionForTest({
    required String token,
    required String accountId,
    required String role,
    required String fullName,
    required String phone,
  }) async {
    await _cache.write(<String, dynamic>{
      'accessToken': token,
      'accountId': accountId,
      'role': role,
      'fullName': fullName,
      'phone': phone,
    });
  }

  Future<List<ElderProfileModel>> listElders() async {
    final Map<String, dynamic> res =
        await apiClient.get('/elders?page=0&size=50');
    final Map<String, dynamic> page = _unwrap(res);
    final List<dynamic> items = (page['items'] as List<dynamic>?) ?? <dynamic>[];
    return items
        .whereType<Map<String, dynamic>>()
        .map(ElderProfileModel.fromJson)
        .toList();
  }

  Future<ElderProfileModel> createElder(Map<String, dynamic> payload) async {
    final Map<String, dynamic> res =
        await apiClient.post('/elders', body: payload);
    final ElderProfileModel created = ElderProfileModel.fromJson(_unwrap(res));
    if (created.id.isNotEmpty) {
      currentElderId = created.id;
    }
    return created;
  }

  Future<ElderProfileModel> updateElder(
    String id,
    Map<String, dynamic> payload,
  ) async {
    final Map<String, dynamic> res =
        await apiClient.put('/elders/$id', body: payload);
    return ElderProfileModel.fromJson(_unwrap(res));
  }

  Future<ElderProfileModel> addElderGuardian(
    String elderId, {
    required String phone,
    String relationship = 'Người giám hộ',
  }) async {
    final Map<String, dynamic> res = await apiClient.post(
      '/elders/$elderId/guardians',
      body: <String, dynamic>{
        'phone': phone,
        'relationship': relationship,
      },
    );
    return ElderProfileModel.fromJson(_unwrap(res));
  }

  Future<ElderProfileModel> removeElderGuardian(
    String elderId,
    String guardianId,
  ) async {
    final Map<String, dynamic> res =
        await apiClient.delete('/elders/$elderId/guardians/$guardianId');
    return ElderProfileModel.fromJson(_unwrap(res));
  }

  Future<void> sendForgotPasswordOtp(String targetPhone) async {
    await apiClient.post(
      '/auth/forgot-password/send-otp',
      body: <String, dynamic>{'phone': targetPhone},
      includeAuth: false,
    );
  }

  Future<void> verifyForgotPasswordOtp({
    required String phone,
    required String otpCode,
  }) async {
    await apiClient.post(
      '/auth/forgot-password/verify-otp',
      body: <String, dynamic>{'phone': phone, 'otpCode': otpCode},
      includeAuth: false,
    );
  }

  Future<void> resetPassword({
    required String phone,
    required String otpCode,
    required String newPassword,
  }) async {
    await apiClient.post(
      '/auth/forgot-password/reset',
      body: <String, dynamic>{
        'phone': phone,
        'otpCode': otpCode,
        'newPassword': newPassword,
      },
      includeAuth: false,
    );
  }

  Future<void> submitFeedback(
    String content, {
    String category = 'SYSTEM',
  }) async {
    await apiClient.post(
      '/feedbacks',
      body: <String, dynamic>{
        'content': content,
        'category': category,
      },
    );
  }

  Future<Map<String, dynamic>> submitDeviceRequest({
    String? elderId,
    required String deviceType,
    String? issueSummary,
    required String description,
    String? contactPhone,
  }) async {
    final Map<String, dynamic> res = await apiClient.post(
      '/device-requests',
      body: <String, dynamic>{
        if (elderId != null && elderId.isNotEmpty) 'elderId': elderId,
        'deviceType': deviceType,
        if (issueSummary != null && issueSummary.trim().isNotEmpty)
          'issueSummary': issueSummary.trim(),
        'description': description.trim(),
        if (contactPhone != null && contactPhone.trim().isNotEmpty)
          'contactPhone': contactPhone.trim(),
      },
    );
    return _unwrap(res);
  }

  Future<List<Map<String, dynamic>>> listDeviceRequests() async {
    final Map<String, dynamic> res =
        await apiClient.get('/device-requests?page=0&size=50');
    final Map<String, dynamic> page = _unwrap(res);
    final List<dynamic> items = (page['items'] as List<dynamic>?) ?? <dynamic>[];
    return items.whereType<Map<String, dynamic>>().toList();
  }

  Future<void> _applyAuthData(Map<String, dynamic> data) async {
    final String? token = data['accessToken'] as String?;
    apiClient.setAuthToken(token);
    accountId = data['accountId'] as String?;
    role = data['role'] as String?;
    fullName = data['fullName'] as String?;
    phone = data['identifier'] as String?;
    currentElderId = null;
    await _persistToCache();
    notifyListeners();
  }

  Future<void> _persistToCache() async {
    final String? token = apiClient.authToken;
    if (token == null || token.isEmpty) {
      return;
    }
    await _cache.write(<String, dynamic>{
      'accessToken': token,
      'accountId': accountId,
      'role': role,
      'fullName': fullName,
      'phone': phone,
      'email': email,
      'recruitmentStatus': recruitmentStatus,
    });
  }
}
