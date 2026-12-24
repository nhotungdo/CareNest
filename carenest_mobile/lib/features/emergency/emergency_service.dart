import 'dart:typed_data';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/emergency/alert_sse_client_io.dart'
    if (dart.library.js_interop) 'package:carenest_mobile/features/emergency/alert_sse_client_web.dart'
    as alert_sse;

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
    this.createdAt,
    this.lastTriggeredAt,
    this.resolvedAt,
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
  final String? createdAt;
  final String? lastTriggeredAt;
  final String? resolvedAt;

  bool get isDispatched115 => latestActionTaken == 'DISPATCH_AMBULANCE';

  bool get isDangerousOutcome =>
      latestActionTaken == 'DISPATCH_AMBULANCE' ||
      latestActionTaken == 'FIRST_AID_GUIDE' ||
      latestActionTaken == 'DANGEROUS_CONFIRMED';

  bool get isClosed => alertStatus == 'RESOLVED';

  /// Nhãn trạng thái dễ hiểu cho Người cao tuổi / Người giám hộ trên Đồng hồ và Mobile.
  String get statusLabelVi {
    if (alertStatus == 'RESOLVED' && latestActionTaken == 'FALSE_ALARM') {
      return 'Đã đóng — Báo động giả';
    }
    if (latestActionTaken == 'DISPATCH_AMBULANCE') {
      return alertStatus == 'RESOLVED'
          ? 'Đã đóng — Nguy hiểm (Đã gọi 115)'
          : 'Đã điều phối cấp cứu 115!';
    }
    if (alertStatus == 'RESOLVED' && latestActionTaken == 'FIRST_AID_GUIDE') {
      return 'Đã đóng — Nguy hiểm (Đã sơ cứu)';
    }
    if (alertStatus == 'RESOLVED' && latestActionTaken == 'DANGEROUS_CONFIRMED') {
      return 'Đã đóng — Trường hợp nguy hiểm';
    }
    switch (alertStatus) {
      case 'NEW':
        return 'Chờ Staff tiếp nhận';
      case 'PROCESSING':
        return 'Staff đang xử lý — Chưa đóng';
      case 'RESOLVED':
        return 'Đã đóng — Xác nhận an toàn';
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
      createdAt: json['createdAt'] as String?,
      lastTriggeredAt: json['lastTriggeredAt'] as String?,
      resolvedAt: json['resolvedAt'] as String?,
    );
  }
}

/// Một mốc xử lý sự cố của Staff (`ProblemSolvingResponse`).
class ProblemSolvingEntry {
  const ProblemSolvingEntry({
    required this.id,
    this.staffName,
    this.actionTaken,
    this.resolutionStatus,
    this.verificationStatus,
    this.elderConfirmReply,
    this.falseAlarmReason,
    this.resolutionNotes,
    this.solvedAt,
    this.confirmQuestions = const <String>[],
    this.verificationSentAt,
    this.verificationRepliedAt,
    this.familyContacted = false,
    this.emergencyDispatched = false,
    this.remeasureRequested = false,
  });

  final String id;
  final String? staffName;
  final String? actionTaken;
  final String? resolutionStatus;
  final String? verificationStatus;
  final String? elderConfirmReply;
  final String? falseAlarmReason;
  final String? resolutionNotes;
  final String? solvedAt;
  final List<String> confirmQuestions;
  final String? verificationSentAt;
  final String? verificationRepliedAt;
  final bool familyContacted;
  final bool emergencyDispatched;
  final bool remeasureRequested;

  factory ProblemSolvingEntry.fromJson(Map<String, dynamic> json) {
    final List<dynamic> rawQ =
        (json['confirmQuestions'] as List<dynamic>?) ?? const <dynamic>[];
    return ProblemSolvingEntry(
      id: (json['id'] as String?) ?? '',
      staffName: json['staffName'] as String?,
      actionTaken: json['actionTaken'] as String?,
      resolutionStatus: (json['solvingStatus'] ?? json['resolutionStatus']) as String?,
      verificationStatus: json['verificationStatus'] as String?,
      elderConfirmReply: json['elderConfirmReply'] as String?,
      falseAlarmReason: json['falseAlarmReason'] as String?,
      resolutionNotes: (json['resolutionNote'] ?? json['resolutionNotes']) as String?,
      solvedAt: json['solvedAt'] as String?,
      confirmQuestions: rawQ
          .map((dynamic e) => e?.toString().trim() ?? '')
          .where((String q) => q.isNotEmpty)
          .toList(),
      verificationSentAt: json['verificationSentAt'] as String?,
      verificationRepliedAt: json['verificationRepliedAt'] as String?,
      familyContacted: (json['familyContacted'] as bool?) ?? false,
      emergencyDispatched: (json['emergencyDispatched'] as bool?) ?? false,
      remeasureRequested: (json['remeasureRequested'] as bool?) ?? false,
    );
  }
}

/// Thông tin Người cao tuổi đính kèm trong báo cáo chi tiết sự cố (`EmergencyAlertDetailResponse.ElderSummary`).
class IncidentElderInfo {
  const IncidentElderInfo({
    required this.id,
    required this.fullName,
    this.dateOfBirth,
    this.homeAddress,
    this.medicalHistoryNotes,
    this.localEmergencyPhone,
    this.familyMemberName,
    this.familyMemberPhone,
  });

  final String id;
  final String fullName;
  final String? dateOfBirth;
  final String? homeAddress;
  final String? medicalHistoryNotes;
  final String? localEmergencyPhone;
  final String? familyMemberName;
  final String? familyMemberPhone;

  factory IncidentElderInfo.fromJson(Map<String, dynamic> json) {
    return IncidentElderInfo(
      id: (json['id'] as String?) ?? '',
      fullName: (json['fullName'] as String?) ?? 'Người cao tuổi',
      dateOfBirth: json['dateOfBirth'] as String?,
      homeAddress: json['homeAddress'] as String?,
      medicalHistoryNotes: json['medicalHistoryNotes'] as String?,
      localEmergencyPhone: json['localEmergencyPhone'] as String?,
      familyMemberName: json['familyMemberName'] as String?,
      familyMemberPhone: json['familyMemberPhone'] as String?,
    );
  }
}

/// Thông tin Camera AI đính kèm trong báo cáo chi tiết sự cố (`EmergencyAlertDetailResponse.CameraSummary`).
class IncidentCameraInfo {
  const IncidentCameraInfo({
    required this.id,
    this.serialNumber,
    this.roomName,
    this.status,
  });

  final String id;
  final String? serialNumber;
  final String? roomName;
  final String? status;

  factory IncidentCameraInfo.fromJson(Map<String, dynamic> json) {
    return IncidentCameraInfo(
      id: (json['id'] as String?) ?? '',
      serialNumber: json['serialNumber'] as String?,
      roomName: json['roomName'] as String?,
      status: json['status'] as String?,
    );
  }
}

/// Chỉ số sinh tồn & trạng thái Đồng hồ AI tại thời điểm sự cố (`EmergencyAlertDetailResponse.WatchVitalSummary`).
class IncidentVitalSnapshot {
  const IncidentVitalSnapshot({
    this.smartwatchId,
    this.batteryPercent,
    this.isConnected,
    this.heartRate,
    this.spo2,
    this.isViolated = false,
    this.measuredAt,
  });

  final String? smartwatchId;
  final int? batteryPercent;
  final bool? isConnected;
  final int? heartRate;
  final int? spo2;
  final bool isViolated;
  final String? measuredAt;

  factory IncidentVitalSnapshot.fromJson(Map<String, dynamic> json) {
    return IncidentVitalSnapshot(
      smartwatchId: json['smartwatchId'] as String?,
      batteryPercent: (json['batteryPercent'] as num?)?.toInt(),
      isConnected: json['isConnected'] as bool?,
      heartRate: (json['heartRate'] as num?)?.toInt(),
      spo2: (json['spo2'] as num?)?.toInt(),
      isViolated: (json['isViolated'] as bool?) ?? false,
      measuredAt: json['measuredAt'] as String?,
    );
  }
}

/// Báo cáo chi tiết sự cố dành cho Người thân (UC-20 Mobile Incident Report).
class IncidentReportDetail {
  const IncidentReportDetail({
    required this.alert,
    required this.problemSolvings,
    required this.dispatchLogs,
    this.elder,
    this.camera,
    this.latestVitals,
    this.activeVerification,
    this.watchVoiceAsked = false,
    this.elderRespondedOnWatch,
    this.isSimulated = false,
  });

  final EmergencyAlertResult alert;
  final List<ProblemSolvingEntry> problemSolvings;
  final List<EmergencyDispatchSummary> dispatchLogs;
  final IncidentElderInfo? elder;
  final IncidentCameraInfo? camera;
  final IncidentVitalSnapshot? latestVitals;
  final PendingVerification? activeVerification;
  final bool watchVoiceAsked;
  final bool? elderRespondedOnWatch;
  final bool isSimulated;

  factory IncidentReportDetail.fromJson(Map<String, dynamic> json) {
    final Map<String, dynamic> alertJson =
        (json['alert'] as Map<String, dynamic>?) ?? json;
    final List<dynamic> rawPs =
        (json['solvingHistory'] as List<dynamic>?) ??
            (json['problemSolvings'] as List<dynamic>?) ??
            const <dynamic>[];
    final List<dynamic> rawDl =
        (json['dispatchLogs'] as List<dynamic>?) ?? const <dynamic>[];
    final Map<String, dynamic>? elderJson =
        json['elder'] is Map<String, dynamic>
            ? json['elder'] as Map<String, dynamic>
            : null;
    final Map<String, dynamic>? cameraJson =
        json['camera'] is Map<String, dynamic>
            ? json['camera'] as Map<String, dynamic>
            : null;
    final Map<String, dynamic>? vitalsJson =
        json['latestVitals'] is Map<String, dynamic>
            ? json['latestVitals'] as Map<String, dynamic>
            : null;
    final Map<String, dynamic>? activeVerJson =
        json['activeVerification'] is Map<String, dynamic>
            ? json['activeVerification'] as Map<String, dynamic>
            : null;
    final List<ProblemSolvingEntry> parsedPs = rawPs
        .whereType<Map<String, dynamic>>()
        .map(ProblemSolvingEntry.fromJson)
        .toList();
    final Map<String, dynamic> enrichedAlertJson = <String, dynamic>{
      ...alertJson,
      if (alertJson['latestActionTaken'] == null && parsedPs.isNotEmpty)
        'latestActionTaken': parsedPs.first.actionTaken,
      if ((alertJson['elderId'] == null ||
              (alertJson['elderId'] as String?)?.isEmpty == true) &&
          elderJson != null)
        'elderId': elderJson['id'],
      if (alertJson['elderFullName'] == null && elderJson != null)
        'elderFullName': elderJson['fullName'],
    };
    return IncidentReportDetail(
      alert: EmergencyAlertResult.fromJson(enrichedAlertJson),
      problemSolvings: parsedPs,
      dispatchLogs: rawDl
          .whereType<Map<String, dynamic>>()
          .map(EmergencyDispatchSummary.fromJson)
          .toList(),
      elder: elderJson != null ? IncidentElderInfo.fromJson(elderJson) : null,
      camera: cameraJson != null ? IncidentCameraInfo.fromJson(cameraJson) : null,
      latestVitals:
          vitalsJson != null ? IncidentVitalSnapshot.fromJson(vitalsJson) : null,
      activeVerification: activeVerJson != null
          ? PendingVerification.fromJson(activeVerJson)
          : null,
      watchVoiceAsked: (json['watchVoiceAsked'] as bool?) ?? false,
      elderRespondedOnWatch: json['elderRespondedOnWatch'] as bool?,
      isSimulated: (json['isSimulated'] as bool?) ?? false,
    );
  }
}

/// Tin nhắn trong phiên hỗ trợ giọng nói (UC-23).
class VoiceSupportMessageModel {
  const VoiceSupportMessageModel({
    required this.id,
    required this.senderRole,
    required this.messageText,
    this.senderName,
    this.audioDurationSec,
    this.hasAudio = false,
    this.audioMimeType,
    this.audioUrl,
    this.createdAt,
  });

  final String id;
  final String senderRole;
  final String? senderName;
  final String messageText;
  final int? audioDurationSec;
  final bool hasAudio;
  final String? audioMimeType;
  final String? audioUrl;
  final String? createdAt;

  factory VoiceSupportMessageModel.fromJson(Map<String, dynamic> json) {
    return VoiceSupportMessageModel(
      id: (json['id'] as String?) ?? '',
      senderRole: (json['senderRole'] as String?) ?? 'SYSTEM',
      senderName: json['senderName'] as String?,
      messageText: (json['messageText'] as String?) ?? '',
      audioDurationSec: (json['audioDurationSec'] as num?)?.toInt(),
      hasAudio: (json['hasAudio'] as bool?) ?? false,
      audioMimeType: json['audioMimeType'] as String?,
      audioUrl: json['audioUrl'] as String?,
      createdAt: json['createdAt'] as String?,
    );
  }
}

/// Phiên hỗ trợ giọng nói giữa Người cao tuổi và Monitoring Staff (UC-23).
class VoiceSupportSessionModel {
  const VoiceSupportSessionModel({
    required this.id,
    required this.elderId,
    required this.sessionStatus,
    this.elderFullName,
    this.assignedStaffName,
    this.handledByStaffName,
    this.requestReason,
    this.summaryNote,
    this.escalatedAlertId,
    this.messages = const <VoiceSupportMessageModel>[],
  });

  final String id;
  final String elderId;
  final String? elderFullName;
  final String? assignedStaffName;
  final String? handledByStaffName;
  final String sessionStatus;
  final String? requestReason;
  final String? summaryNote;
  final String? escalatedAlertId;
  final List<VoiceSupportMessageModel> messages;

  bool get isConnected => sessionStatus == 'CONNECTED';
  bool get isRequested => sessionStatus == 'REQUESTED';

  String get statusLabelVi {
    switch (sessionStatus) {
      case 'REQUESTED':
        return 'Đang chờ Staff nghe máy...';
      case 'CONNECTED':
        return 'Đã nối máy: ${handledByStaffName ?? 'Staff trực'}';
      case 'ESCALATED':
        return 'Đã chuyển Cảnh báo SOS';
      case 'CANCELLED':
        return 'Đã hủy yêu cầu';
      default:
        return 'Đã kết thúc hỗ trợ';
    }
  }

  factory VoiceSupportSessionModel.fromJson(Map<String, dynamic> json) {
    final List<dynamic> rawMsgs =
        (json['messages'] as List<dynamic>?) ?? <dynamic>[];
    return VoiceSupportSessionModel(
      id: (json['id'] as String?) ?? '',
      elderId: (json['elderId'] as String?) ?? '',
      elderFullName: json['elderFullName'] as String?,
      assignedStaffName: json['assignedStaffName'] as String?,
      handledByStaffName: json['handledByStaffName'] as String?,
      sessionStatus: (json['sessionStatus'] as String?) ?? 'REQUESTED',
      requestReason: json['requestReason'] as String?,
      summaryNote: json['summaryNote'] as String?,
      escalatedAlertId: json['escalatedAlertId'] as String?,
      messages: rawMsgs
          .whereType<Map<String, dynamic>>()
          .map(VoiceSupportMessageModel.fromJson)
          .toList(),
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

  /// UC-20: Tải danh sách lịch sử sự cố của người cao tuổi (`GET /api/v1/emergency-alerts?elderId=...`).
  Future<List<EmergencyAlertResult>> fetchIncidentHistory(
    String elderId, {
    String? status,
    int size = 30,
  }) async {
    final String statusParam =
        (status != null && status.isNotEmpty) ? '&status=$status' : '';
    final ApiHttpResult res = await _apiClient.getResult(
      '/emergency-alerts?elderId=$elderId$statusParam&page=0&size=$size',
    );
    final Map<String, dynamic> page =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    final List<dynamic> items = (page['items'] as List<dynamic>?) ?? <dynamic>[];
    return items
        .whereType<Map<String, dynamic>>()
        .map((Map<String, dynamic> m) =>
            EmergencyAlertResult.fromJson(m, httpStatusCode: res.statusCode))
        .toList();
  }

  /// UC-20: Tải báo cáo chi tiết một sự cố gồm lịch sử xử lý và điều phối 115 (`GET /api/v1/emergency-alerts/{id}`).
  Future<IncidentReportDetail> fetchIncidentDetail(String alertId) async {
    final ApiHttpResult res = await _apiClient.getResult('/emergency-alerts/$alertId');
    final Map<String, dynamic> dto =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    return IncidentReportDetail.fromJson(dto);
  }

  /// UC-23: Người cao tuổi yêu cầu kết nối hỗ trợ giọng nói với nhân viên trực (`POST /api/v1/voice-support/request`).
  Future<VoiceSupportSessionModel> requestVoiceSupport({
    required String elderId,
    String? requestReason,
  }) async {
    final ApiHttpResult res = await _apiClient.postResult(
      '/voice-support/request',
      body: <String, dynamic>{
        'elderId': elderId,
        if (requestReason != null && requestReason.trim().isNotEmpty)
          'requestReason': requestReason.trim(),
      },
    );
    final Map<String, dynamic> dto =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    return VoiceSupportSessionModel.fromJson(dto);
  }

  /// UC-23: Kiểm tra phiên hỗ trợ giọng nói đang mở của người cao tuổi (`GET /api/v1/voice-support/watch/active`).
  Future<VoiceSupportSessionModel?> fetchActiveVoiceSupport(String elderId) async {
    final ApiHttpResult res = await _apiClient.getResult(
      '/voice-support/watch/active?elderId=$elderId',
    );
    if (res.data == null || res.data is! Map<String, dynamic>) {
      return null;
    }
    final VoiceSupportSessionModel item =
        VoiceSupportSessionModel.fromJson(res.data as Map<String, dynamic>);
    return item.id.isEmpty ? null : item;
  }

  /// UC-23: Gửi lời thoại từ Đồng hồ / Mobile tới Staff trong phiên hỗ trợ giọng nói.
  Future<VoiceSupportSessionModel> sendVoiceSupportMessage({
    required String sessionId,
    required String messageText,
    int? audioDurationSec,
  }) async {
    final ApiHttpResult res = await _apiClient.postResult(
      '/voice-support/$sessionId/messages',
      body: <String, dynamic>{
        'messageText': messageText.trim(),
        'audioDurationSec': ?audioDurationSec,
      },
    );
    final Map<String, dynamic> dto =
        (res.data as Map<String, dynamic>?) ?? <String, dynamic>{};
    return VoiceSupportSessionModel.fromJson(dto);
  }

  /// UC-23: Tải tệp âm thanh giọng nói thật của Staff (`GET /api/v1/voice-support/messages/{id}/audio`).
  Future<Uint8List?> downloadVoiceMessageAudio(String messageId) async {
    if (messageId.isEmpty) return null;
    try {
      final Uint8List bytes = await _apiClient.getBytes(
        '/voice-support/messages/$messageId/audio',
      );
      return bytes.isEmpty ? null : bytes;
    } catch (_) {
      return null;
    }
  }

  /// Đăng ký nhận cảnh báo khẩn cấp realtime qua SSE (`GET /api/v1/emergency-alerts/stream`).
  void Function() subscribeAlertStream({
    required void Function(String eventType) onEvent,
  }) {
    final String? token = _apiClient.authToken;
    if (token == null || token.isEmpty) {
      return () {};
    }
    return alert_sse.subscribeAlertSse(
      baseUrl: _apiClient.baseUrl,
      token: token,
      onEvent: onEvent,
    );
  }

  /// UC-23: Kết thúc hoặc hủy phiên hỗ trợ giọng nói từ Đồng hồ / Mobile.
  Future<VoiceSupportSessionModel> endVoiceSupport({
    required String sessionId,
    String? summaryNote,
    bool cancelled = false,
  }) async {
    final Map<String, dynamic> dto = await _apiClient.patch(
      '/voice-support/$sessionId/end',
      body: <String, dynamic>{
        if (summaryNote != null && summaryNote.trim().isNotEmpty)
          'summaryNote': summaryNote.trim(),
        'cancelled': cancelled,
      },
    );
    return VoiceSupportSessionModel.fromJson(dto);
  }
}
