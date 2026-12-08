import 'package:carenest_mobile/core/network/api_client.dart';

/// Hồ sơ người cao tuổi thật tải từ `GET /api/v1/elders`.
class ElderSummary {
  const ElderSummary({
    required this.id,
    required this.fullName,
    this.homeAddress,
    this.localEmergencyPhone,
  });

  final String id;
  final String fullName;
  final String? homeAddress;
  final String? localEmergencyPhone;

  factory ElderSummary.fromJson(Map<String, dynamic> json) {
    return ElderSummary(
      id: (json['id'] as String?) ?? '',
      fullName: (json['fullName'] as String?) ?? 'Người cao tuổi',
      homeAddress: json['homeAddress'] as String?,
      localEmergencyPhone: json['localEmergencyPhone'] as String?,
    );
  }
}

/// Kết quả phản hồi cảnh báo khẩn cấp từ Spring Boot (`EmergencyAlertResponse`).
class EmergencyAlertResult {
  const EmergencyAlertResult({
    required this.id,
    required this.elderId,
    required this.triggerSource,
    required this.alertStatus,
    required this.severity,
    required this.occurrenceCount,
    required this.deduplicated,
    required this.httpStatusCode,
    this.elderFullName,
    this.assignedStaffName,
    this.acknowledgedByStaffName,
    this.latestActionTaken,
    this.description,
  });

  final String id;
  final String elderId;
  final String triggerSource;
  final String alertStatus;
  final String severity;
  final int occurrenceCount;
  final bool deduplicated;
  final int httpStatusCode;
  final String? elderFullName;
  final String? assignedStaffName;
  final String? acknowledgedByStaffName;
  final String? latestActionTaken;
  final String? description;

  /// Nhãn trạng thái dễ hiểu cho Người cao tuổi / Người thân trên Đồng hồ và Mobile.
  String get statusLabelVi {
    if (alertStatus == 'RESOLVED' && latestActionTaken == 'FALSE_ALARM') {
      return 'Báo động giả (Đã đóng)';
    }
    switch (alertStatus) {
      case 'NEW':
        return 'Chờ Staff tiếp nhận';
      case 'PROCESSING':
        return 'Staff đang xử lý';
      case 'RESOLVED':
        return 'Đã xử lý an toàn';
      default:
        return alertStatus;
    }
  }

  factory EmergencyAlertResult.fromJson(
    Map<String, dynamic> json, {
    int httpStatusCode = 200,
  }) {
    return EmergencyAlertResult(
      id: (json['id'] as String?) ?? '',
      elderId: (json['elderId'] as String?) ?? '',
      elderFullName: json['elderFullName'] as String?,
      triggerSource: (json['triggerSource'] as String?) ?? 'WATCH_SOS',
      alertStatus: (json['alertStatus'] as String?) ?? 'NEW',
      severity: (json['severity'] as String?) ?? 'CRITICAL',
      occurrenceCount: (json['occurrenceCount'] as num?)?.toInt() ?? 1,
      deduplicated: (json['deduplicated'] as bool?) ?? (httpStatusCode == 200),
      httpStatusCode: httpStatusCode,
      assignedStaffName: json['assignedStaffName'] as String?,
      acknowledgedByStaffName: json['acknowledgedByStaffName'] as String?,
      latestActionTaken: json['latestActionTaken'] as String?,
      description: json['description'] as String?,
    );
  }
}

/// Dịch vụ gửi SOS thật và đồng bộ trạng thái xử lý từ Spring Boot (`/api/v1/emergency-alerts`).
class EmergencyService {
  EmergencyService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient.instance;

  final ApiClient _apiClient;

  /// Tải danh sách người cao tuổi thuộc quyền tài khoản đang đăng nhập (`GET /api/v1/elders`).
  Future<List<ElderSummary>> fetchMyElders() async {
    final ApiHttpResult res = await _apiClient.getResult('/elders?page=0&size=50');
    final Map<String, dynamic> page =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    final List<dynamic> items = (page['items'] as List<dynamic>?) ?? <dynamic>[];
    return items
        .whereType<Map<String, dynamic>>()
        .map(ElderSummary.fromJson)
        .where((ElderSummary e) => e.id.isNotEmpty)
        .toList();
  }

  /// Gửi tín hiệu SOS hoặc Không phản hồi thật (`POST /api/v1/emergency-alerts/sos`, isSimulated = false).
  Future<EmergencyAlertResult> triggerSosAlert({
    required String elderId,
    String triggerSource = 'WATCH_SOS',
    bool watchVoiceAsked = false,
    bool elderRespondedOnWatch = false,
    String? description,
  }) async {
    final ApiHttpResult res = await _apiClient.postResult(
      '/emergency-alerts/sos',
      body: <String, dynamic>{
        'elderId': elderId,
        'triggerSource': triggerSource,
        'isSimulated': false,
        'watchVoiceAsked': watchVoiceAsked,
        'elderRespondedOnWatch': elderRespondedOnWatch,
        'description': description ??
            (triggerSource == 'NO_RESPONSE'
                ? 'Đồng hồ Wear OS hỏi thăm nhưng người cao tuổi không phản hồi.'
                : 'Người cao tuổi bấm nút SOS khẩn cấp trên Đồng hồ CareNest (Wear OS).'),
      },
    );

    final Map<String, dynamic> dto =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    return EmergencyAlertResult.fromJson(dto, httpStatusCode: res.statusCode);
  }

  /// Tải cảnh báo gần nhất của người cao tuổi để theo dõi Staff trên Web đã tiếp nhận / đóng chưa.
  Future<EmergencyAlertResult?> fetchLatestAlert(String elderId) async {
    final ApiHttpResult res = await _apiClient.getResult(
      '/emergency-alerts?elderId=$elderId&page=0&size=1',
    );
    final Map<String, dynamic> page =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    final List<dynamic> items = (page['items'] as List<dynamic>?) ?? <dynamic>[];
    if (items.isEmpty || items.first is! Map<String, dynamic>) {
      return null;
    }
    return EmergencyAlertResult.fromJson(
      items.first as Map<String, dynamic>,
      httpStatusCode: res.statusCode,
    );
  }
}
