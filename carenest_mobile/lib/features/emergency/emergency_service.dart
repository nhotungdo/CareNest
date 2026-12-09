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

/// Câu hỏi xác minh 1 lần từ Staff gửi tới đồng hồ (`PendingVerificationResponse`).
class PendingVerification {
  const PendingVerification({
    required this.alertId,
    required this.elderId,
    required this.questions,
    required this.verificationStatus,
    this.problemSolvingId,
    this.elderName,
    this.triggerSource,
    this.staffName,
    this.elderConfirmReply,
  });

  final String alertId;
  final String? problemSolvingId;
  final String elderId;
  final String? elderName;
  final String? triggerSource;
  final String? staffName;
  final List<String> questions;
  final String verificationStatus;
  final String? elderConfirmReply;

  factory PendingVerification.fromJson(Map<String, dynamic> json) {
    final List<dynamic> rawQ = (json['questions'] as List<dynamic>?) ?? <dynamic>[];
    return PendingVerification(
      alertId: (json['alertId'] as String?) ?? '',
      problemSolvingId: json['problemSolvingId'] as String?,
      elderId: (json['elderId'] as String?) ?? '',
      elderName: json['elderName'] as String?,
      triggerSource: json['triggerSource'] as String?,
      staffName: json['staffName'] as String?,
      questions: rawQ
          .map((dynamic item) => item?.toString().trim() ?? '')
          .where((String q) => q.isNotEmpty)
          .toList(),
      verificationStatus: (json['verificationStatus'] as String?) ?? 'PENDING',
      elderConfirmReply: json['elderConfirmReply'] as String?,
    );
  }
}

/// Nhật ký điều phối cấp cứu 115 & thông báo người giám hộ (`EmergencyDispatchLogResponse`).
class EmergencyDispatchSummary {
  const EmergencyDispatchSummary({
    required this.id,
    required this.alertId,
    required this.dispatchHotline,
    required this.guardianNotified,
    required this.dispatchStatus,
    this.staffName,
    this.dispatchUnit,
    this.elderAddressSnapshot,
    this.symptomsNote,
    this.guardianName,
    this.guardianPhone,
    this.dispatchedAt,
  });

  final String id;
  final String alertId;
  final String? staffName;
  final String dispatchHotline;
  final String? dispatchUnit;
  final String? elderAddressSnapshot;
  final String? symptomsNote;
  final String? guardianName;
  final String? guardianPhone;
  final bool guardianNotified;
  final String dispatchStatus;
  final String? dispatchedAt;

  factory EmergencyDispatchSummary.fromJson(Map<String, dynamic> json) {
    return EmergencyDispatchSummary(
      id: (json['id'] as String?) ?? '',
      alertId: (json['alertId'] as String?) ?? '',
      staffName: json['staffName'] as String?,
      dispatchHotline: (json['dispatchHotline'] as String?) ?? '115',
      dispatchUnit: json['dispatchUnit'] as String?,
      elderAddressSnapshot: json['elderAddressSnapshot'] as String?,
      symptomsNote: json['symptomsNote'] as String?,
      guardianName: json['guardianName'] as String?,
      guardianPhone: json['guardianPhone'] as String?,
      guardianNotified: (json['guardianNotified'] as bool?) ?? false,
      dispatchStatus: (json['dispatchStatus'] as String?) ?? 'DISPATCHED',
      dispatchedAt: json['dispatchedAt'] as String?,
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

  bool get isDispatched115 => latestActionTaken == 'DISPATCH_AMBULANCE';

  /// Nhãn trạng thái dễ hiểu cho Người cao tuổi / Người giám hộ trên Đồng hồ và Mobile.
  String get statusLabelVi {
    if (alertStatus == 'RESOLVED' && latestActionTaken == 'FALSE_ALARM') {
      return 'Báo động giả (Đã đóng)';
    }
    if (latestActionTaken == 'DISPATCH_AMBULANCE') {
      return alertStatus == 'RESOLVED'
          ? 'Đã điều phối 115 (Hoàn tất)'
          : 'Đã điều phối cấp cứu 115!';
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

/// Dịch vụ gửi SOS thật, nhận câu hỏi xác minh 1 lần và đồng bộ điều phối 115 từ Spring Boot.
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

  /// Tải cảnh báo gần nhất của người cao tuổi để theo dõi Staff trên Web đã tiếp nhận / điều phối / đóng chưa.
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

  /// Kiểm tra câu hỏi xác minh đang chờ phản hồi (PENDING) của người cao tuổi từ Staff Web.
  Future<PendingVerification?> fetchPendingVerification(String elderId) async {
    final ApiHttpResult res = await _apiClient.getResult(
      '/emergency-alerts/watch/pending-verification?elderId=$elderId',
    );
    if (res.data == null || res.data is! Map<String, dynamic>) {
      return null;
    }
    final PendingVerification item =
        PendingVerification.fromJson(res.data as Map<String, dynamic>);
    return item.alertId.isEmpty ? null : item;
  }

  /// Gửi phản hồi xác minh từ đồng hồ (`SAFE` / `NEED_HELP` / `NO_REPLY`).
  Future<PendingVerification> replyVoiceVerification({
    required String alertId,
    required String outcome,
    String? replyText,
  }) async {
    final ApiHttpResult res = await _apiClient.postResult(
      '/emergency-alerts/$alertId/verify-reply',
      body: <String, dynamic>{
        'outcome': outcome,
        if (replyText != null && replyText.trim().isNotEmpty)
          'replyText': replyText.trim(),
      },
    );
    final Map<String, dynamic> dto =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    return PendingVerification.fromJson(dto);
  }

  /// Lấy danh sách nhật ký điều phối cấp cứu 115 của một cảnh báo (`GET /api/v1/emergency-alerts/{id}`).
  Future<List<EmergencyDispatchSummary>> fetchDispatchLogs(String alertId) async {
    final ApiHttpResult res = await _apiClient.getResult('/emergency-alerts/$alertId');
    final Map<String, dynamic> dto =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    final List<dynamic> raw = (dto['dispatchLogs'] as List<dynamic>?) ?? <dynamic>[];
    return raw
        .whereType<Map<String, dynamic>>()
        .map(EmergencyDispatchSummary.fromJson)
        .toList();
  }
}
