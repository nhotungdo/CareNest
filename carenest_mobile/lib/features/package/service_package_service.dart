import 'package:flutter/services.dart';

import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';
import 'package:carenest_mobile/features/elder/elder_profile_model.dart';
import 'package:carenest_mobile/features/package/service_package_model.dart';

/// Dịch vụ quản lý Gói dịch vụ, cấp phát ID/Serial thiết bị và thanh toán QR giả lập.
class ServicePackageService {
  ServicePackageService({ApiClient? apiClient})
      : _apiClient = apiClient ?? CareNestSession.instance.apiClient;

  static const MethodChannel _nativeChannel =
      MethodChannel('carenest/session_cache');

  /// Lưu tạm gói vừa đăng ký theo từng elderId trong phiên hiện tại.
  static final Map<String, ServicePackagePlan> _purchasedPlanByElder =
      <String, ServicePackagePlan>{};

  final ApiClient _apiClient;

  /// Mở ứng dụng gọi điện tới số Tổng đài Manager (role MANAGER).
  Future<bool> dialPhoneNumber(String phone) async {
    final String clean = phone.replaceAll(RegExp(r'[^0-9+]'), '');
    if (clean.isEmpty) return false;
    try {
      final bool? ok = await _nativeChannel.invokeMethod<bool>(
        'dialPhone',
        <String, dynamic>{'phone': clean},
      );
      return ok == true;
    } catch (_) {
      return false;
    }
  }

  Map<String, dynamic> _unwrap(Map<String, dynamic> res) {
    final dynamic data = res['data'];
    if (data is Map<String, dynamic>) return data;
    return res;
  }

  /// Tải danh sách người cao tuổi thuộc Family Member kèm Camera & Smartwatch (ID + Serial) đang gắn.
  Future<List<ElderPackageStatus>> loadElderPackages() async {
    final List<ElderProfileModel> elders =
        await CareNestSession.instance.listElders();

    final List<ElderPackageStatus> results = <ElderPackageStatus>[];
    for (final ElderProfileModel elder in elders) {
      if (elder.id.isEmpty) continue;
      final List<LinkedDeviceInfo> cameras = await _loadCameras(elder.id);
      final LinkedDeviceInfo? watch = await _loadSmartwatch(elder.id);

      final ServicePackagePlan? plan = _purchasedPlanByElder[elder.id];

      results.add(
        ElderPackageStatus(
          elderId: elder.id,
          elderName: elder.displayName,
          homeAddress: elder.homeAddress ?? '',
          contactPhone: elder.localEmergencyPhone ?? elder.phone ?? '',
          cameras: cameras,
          smartwatch: watch,
          packageName: plan?.name,
          packageCode: plan?.code,
        ),
      );
    }
    return results;
  }

  Future<List<LinkedDeviceInfo>> _loadCameras(String elderId) async {
    try {
      final Map<String, dynamic> res =
          await _apiClient.get('/cameras?elderId=$elderId&page=0&size=10');
      final Map<String, dynamic> data = _unwrap(res);
      final List<dynamic> list =
          (data['items'] as List<dynamic>?) ?? const <dynamic>[];
      return list.whereType<Map<String, dynamic>>().map((Map<String, dynamic> c) {
        return LinkedDeviceInfo(
          id: (c['id'] ?? '').toString(),
          serialNumber: (c['serialNumber'] ?? '').toString(),
          type: 'CAMERA',
          label: 'Camera AI',
          status: (c['status'] ?? 'ONLINE').toString(),
          roomName: (c['roomName'] ?? 'Phòng khách').toString(),
        );
      }).toList();
    } catch (_) {
      return const <LinkedDeviceInfo>[];
    }
  }

  Future<LinkedDeviceInfo?> _loadSmartwatch(String elderId) async {
    try {
      final Map<String, dynamic> res =
          await _apiClient.get('/smartwatches?elderId=$elderId&page=0&size=5');
      final Map<String, dynamic> data = _unwrap(res);
      final List<dynamic> list =
          (data['items'] as List<dynamic>?) ?? const <dynamic>[];
      if (list.isEmpty || list.first is! Map<String, dynamic>) return null;
      final Map<String, dynamic> w = list.first as Map<String, dynamic>;
      return LinkedDeviceInfo(
        id: (w['id'] ?? '').toString(),
        serialNumber: (w['serialNumber'] ?? '').toString(),
        type: 'SMARTWATCH',
        label: 'Smartwatch AI',
        status: w['isConnected'] == false ? 'OFFLINE' : 'ONLINE',
        batteryPercent: (w['batteryPercent'] as num?)?.toInt(),
      );
    } catch (_) {
      return null;
    }
  }

  /// Xác nhận thanh toán QR giả lập → gọi `POST /api/v1/device-packages/purchase`
  /// để Backend rút 1 Camera + 1 Smartwatch có ID & mã Serial riêng gắn trực tiếp vào hồ sơ người cao tuổi.
  Future<PackagePurchaseReceipt> confirmSimulatedPaymentAndProvision(
    ServiceOrderDraft draft,
  ) async {
    final Map<String, dynamic> res = await _apiClient.post(
      '/device-packages/purchase',
      body: <String, dynamic>{
        'elderId': draft.elderId,
        'packageName': '${draft.plan.name} (${draft.orderNo})',
        'packageCode': draft.plan.codeName,
        'amountPaidVnd': draft.amountDue,
        'cameraCount': 1,
        'includeSmartwatch': true,
        'roomNames': <String>[
          draft.roomName.trim().isEmpty ? 'Phòng khách' : draft.roomName.trim(),
        ],
      },
    );

    final Map<String, dynamic> data = _unwrap(res);

    final List<LinkedDeviceInfo> cameras = ((data['cameras'] as List<dynamic>?) ??
            const <dynamic>[])
        .whereType<Map<String, dynamic>>()
        .map(
          (Map<String, dynamic> c) => LinkedDeviceInfo(
            id: (c['id'] ?? '').toString(),
            serialNumber: (c['serialNumber'] ?? '').toString(),
            type: 'CAMERA',
            label: 'Camera AI',
            status: (c['status'] ?? 'ONLINE').toString(),
            roomName: (c['roomName'] ?? draft.roomName).toString(),
          ),
        )
        .toList();

    final Map<String, dynamic>? rawWatch =
        data['smartwatch'] as Map<String, dynamic>?;
    final LinkedDeviceInfo? smartwatch = rawWatch == null
        ? null
        : LinkedDeviceInfo(
            id: (rawWatch['id'] ?? '').toString(),
            serialNumber: (rawWatch['serialNumber'] ?? '').toString(),
            type: 'SMARTWATCH',
            label: 'Smartwatch AI',
            status: rawWatch['isConnected'] == false ? 'OFFLINE' : 'ONLINE',
            batteryPercent: (rawWatch['batteryPercent'] as num?)?.toInt() ?? 100,
          );

    _purchasedPlanByElder[draft.elderId] = draft.plan;

    return PackagePurchaseReceipt(
      orderNo: draft.orderNo,
      elderId: (data['elderId'] ?? draft.elderId).toString(),
      elderName: (data['elderName'] ?? draft.elderName).toString(),
      packageName: (data['packageName'] ?? draft.plan.name).toString(),
      amountPaid: draft.amountDue,
      confirmedAt: DateTime.now(),
      cameras: cameras,
      smartwatch: smartwatch,
    );
  }

  /// Trả thiết bị & thu hồi toàn bộ serial Camera + Smartwatch về kho (`DELETE /api/v1/device-packages/{elderId}`).
  Future<void> returnDevicesAndCancelPackage(String elderId) async {
    await _apiClient.delete('/device-packages/$elderId');
    _purchasedPlanByElder.remove(elderId);
  }
}
