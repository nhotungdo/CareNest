import { useCallback, useEffect, useState } from 'react';
import { carenestApi } from './api.js';
import { getAuthToken } from '../services/apiClient.js';
import { useStore } from '../store.jsx';

export const CAM_NEXT_STATUS = { ONLINE: 'MAINTENANCE', MAINTENANCE: 'ONLINE', OFFLINE: 'ONLINE' };
export const CAM_STATUS_LABEL = { ONLINE: 'ONLINE', OFFLINE: 'OFFLINE', MAINTENANCE: 'Bảo trì' };
export const CAM_ACTION_LABEL = {
  ONLINE: 'Bảo trì',
  MAINTENANCE: 'Kết thúc bảo trì',
  OFFLINE: 'Đặt lại ONLINE',
};

export function fmtTime(iso) {
  if (!iso) return 'Chưa đồng bộ';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? String(iso) : d.toLocaleString('vi-VN');
}

export function useDeviceScope() {
  const {
    elders, setElders, selectedElderId, setSelectedElderId,
    mockCameras, setMockCameras, mockWatches, setMockWatches,
    mockVitals, setMockVitals, mockVitalAlerts, setMockVitalAlerts,
    session, notify,
  } = useStore();

  const isLive = (session?.mode === 'api' && Boolean(session?.token)) || Boolean(getAuthToken());
  const [cameras, setCameras] = useState([]);
  const [watches, setWatches] = useState([]);
  const [vitals, setVitals] = useState([]);
  const [vitalAlerts, setVitalAlerts] = useState([]);
  const [inventory, setInventory] = useState(null);
  const [latestSheetMetrics, setLatestSheetMetrics] = useState(null);
  const [loading, setLoading] = useState(false);

  const activeElder = elders.find((e) => e.id === selectedElderId) || elders[0];
  const activeWatch = watches.find((w) => !activeElder || w.elderId === activeElder.id) || null;

  const loadLocal = useCallback((elderId = selectedElderId) => {
    setCameras(mockCameras.filter((c) => c.elderId === elderId));
    setWatches(mockWatches.filter((w) => w.elderId === elderId));
    setVitals(mockVitals.filter((v) => v.elderId === elderId));
    setVitalAlerts(mockVitalAlerts.filter((a) => a.elderId === elderId));
    setLatestSheetMetrics(null);
  }, [selectedElderId, mockCameras, mockWatches, mockVitals, mockVitalAlerts]);

  const refreshLive = useCallback(async (elderId = selectedElderId) => {
    setLoading(true);
    try {
      const elderPage = await carenestApi.listElders(0, 50);
      const elderItems = elderPage?.items || [];
      if (elderItems.length > 0) setElders(elderItems);
      const targetId = elderItems.some((e) => e.id === elderId) ? elderId : (elderItems[0]?.id || elderId);
      setSelectedElderId(targetId);

      const [camRes, watchRes, vitalRes, alertRes, invRes, sheetRes] = await Promise.all([
        carenestApi.listCameras(targetId, 0, 50),
        carenestApi.listSmartwatches(targetId, 0, 10),
        carenestApi.listVitalRecords(targetId, 0, 20),
        carenestApi.listEmergencyAlerts(targetId, 0, 20),
        carenestApi.getDeviceInventory().catch(() => null),
        carenestApi.getLatestMedicalSheetMetrics(targetId).catch(() => null),
      ]);
      setCameras(camRes?.items || []);
      setWatches(watchRes?.items || []);
      setVitals(vitalRes?.items || []);
      setVitalAlerts(alertRes?.items || []);
      if (invRes) setInventory(invRes);
      setLatestSheetMetrics(sheetRes || null);
    } catch (err) {
      setCameras([]);
      setWatches([]);
      setVitals([]);
      setVitalAlerts([]);
      setLatestSheetMetrics(null);
      notify(`Lỗi tải dữ liệu API: ${err.message}`);
    } finally {
      setLoading(false);
    }
  }, [selectedElderId, setElders, setSelectedElderId, notify]);

  useEffect(() => {
    const timer = setTimeout(() => {
      if (isLive) {
        refreshLive(selectedElderId);
      } else {
        loadLocal(selectedElderId);
      }
    }, 0);
    return () => clearTimeout(timer);
  }, [isLive, selectedElderId, refreshLive, loadLocal]);

  const linkCamera = async (payload) => {
    if (isLive) {
      await carenestApi.linkCamera(payload);
      await refreshLive(selectedElderId);
    } else {
      if (mockCameras.some((c) => c.serialNumber === payload.serialNumber)) {
        throw new Error('Mã Serial Camera đã tồn tại.');
      }
      setMockCameras((prev) => [{
        id: crypto.randomUUID(),
        ...payload,
        status: 'ONLINE',
        installedAt: new Date().toISOString(),
      }, ...prev]);
    }
    notify(`Đã gắn Camera ${payload.serialNumber}.`);
  };

  const linkSmartwatch = async (payload) => {
    if (isLive) {
      await carenestApi.linkSmartwatch(payload);
      await refreshLive(selectedElderId);
    } else {
      if (mockWatches.some((w) => w.elderId === payload.elderId)) {
        throw new Error('Hồ sơ này đã gắn Smartwatch rồi (tối đa 1 đồng hồ mỗi hồ sơ).');
      }
      if (mockWatches.some((w) => w.serialNumber === payload.serialNumber)) {
        throw new Error('Mã Serial Smartwatch đã tồn tại.');
      }
      setMockWatches((prev) => [{
        id: crypto.randomUUID(),
        ...payload,
        minHeartRateSetup: 50,
        maxHeartRateSetup: 100,
        minSpo2Setup: 94,
        lastSyncAt: new Date().toISOString(),
      }, ...prev]);
    }
    notify(`Đã gắn Smartwatch ${payload.serialNumber}.`);
  };

  const toggleCameraStatus = async (cam) => {
    const nextStatus = CAM_NEXT_STATUS[cam.status] || 'ONLINE';
    if (isLive) {
      await carenestApi.updateCameraStatus(cam.id, { status: nextStatus });
      await refreshLive(selectedElderId);
    } else {
      setMockCameras((prev) => prev.map((c) => (c.id === cam.id ? { ...c, status: nextStatus } : c)));
    }
    notify(`Camera ${cam.serialNumber} → ${CAM_STATUS_LABEL[nextStatus] || nextStatus}`);
  };

  const unlinkCamera = async (cam) => {
    if (!window.confirm(`Gỡ Camera ${cam.serialNumber}?`)) return;
    if (isLive) {
      await carenestApi.unlinkCamera(cam.id);
      await refreshLive(selectedElderId);
    } else {
      setMockCameras((prev) => prev.filter((c) => c.id !== cam.id));
    }
    notify(`Đã gỡ Camera ${cam.serialNumber}.`);
  };

  const toggleWatchConnection = async (watch, batteryOverride = null) => {
    const nextConnected = !watch.isConnected;
    const battery = batteryOverride ?? watch.batteryPercent;
    if (isLive) {
      await carenestApi.updateSmartwatchStatus(watch.id, { isConnected: nextConnected, batteryPercent: battery });
      await refreshLive(selectedElderId);
    } else {
      setMockWatches((prev) => prev.map((w) => (w.id === watch.id ? { ...w, isConnected: nextConnected, batteryPercent: battery } : w)));
    }
    notify(`${watch.serialNumber}: ${nextConnected ? 'Đã kết nối lại' : 'Đã ngắt kết nối'}`);
  };

  const unlinkSmartwatch = async (watch) => {
    if (!window.confirm(`Gỡ Smartwatch ${watch.serialNumber}?`)) return;
    if (isLive) {
      await carenestApi.unlinkSmartwatch(watch.id);
      await refreshLive(selectedElderId);
    } else {
      setMockWatches((prev) => prev.filter((w) => w.id !== watch.id));
    }
    notify(`Đã gỡ Smartwatch ${watch.serialNumber}.`);
  };

  const updateThresholds = async (watchId, minH, maxH, spo2) => {
    if (isLive) {
      await carenestApi.updateSmartwatchThresholds(watchId, {
        minHeartRateSetup: minH,
        maxHeartRateSetup: maxH,
        minSpo2Setup: spo2,
      });
      await refreshLive(selectedElderId);
    } else {
      setMockWatches((prev) => prev.map((w) => (
        w.id === watchId ? { ...w, minHeartRateSetup: minH, maxHeartRateSetup: maxH, minSpo2Setup: spo2 } : w
      )));
    }
    notify(`Đã lưu ngưỡng sức khỏe: ${minH}–${maxH} bpm · SpO2 >= ${spo2}%`);
  };

  const syncVitalSigns = async (watch, hr, spo2, bat) => {
    if (isLive) {
      const result = await carenestApi.syncVitalSigns({
        smartwatchId: watch.id,
        heartRate: hr,
        spo2,
        batteryPercent: bat,
      });
      await refreshLive(selectedElderId);
      return result;
    }

    if (!watch.isConnected) {
      throw new Error('Lỗi kết nối: Smartwatch đang ngoại tuyến, không thể đồng bộ.');
    }
    if (!Number.isInteger(hr) || hr < 0 || hr > 300 || !Number.isInteger(spo2) || spo2 < 0 || spo2 > 100) {
      throw new Error('Dữ liệu cảm biến không hợp lệ: Nhịp tim phải từ 0–300 bpm và SpO2 từ 0–100%.');
    }

    const now = new Date().toISOString();
    const violated = hr < watch.minHeartRateSetup || hr > watch.maxHeartRateSetup || spo2 < watch.minSpo2Setup;
    setMockVitals((prev) => [{ id: crypto.randomUUID(), elderId: selectedElderId, heartRate: hr, spo2, isViolated: violated, measuredAt: now }, ...prev]);
    setMockWatches((prev) => prev.map((w) => (w.id === watch.id ? { ...w, batteryPercent: bat, lastSyncAt: now } : w)));
    let alertId = null;
    if (violated) {
      alertId = crypto.randomUUID();
      setMockVitalAlerts((prev) => [{
        id: alertId,
        elderId: selectedElderId,
        triggerSource: 'WATCH_VITAL_VIOLATION',
        alertStatus: 'NEW',
        createdAt: now,
      }, ...prev]);
    }
    return { isViolated: violated, alertTriggered: violated, emergencyAlertId: alertId };
  };

  const purchasePackage = async (payload) => {
    if (isLive) {
      const res = await carenestApi.purchaseDevicePackage(payload);
      await refreshLive(payload.elderId || selectedElderId);
      const camSerials = (res?.cameras || []).map((c) => c.serialNumber).join(', ');
      const watchSerial = res?.smartwatch?.serialNumber;
      notify(`Đã cấp gói thiết bị (${[camSerials, watchSerial].filter(Boolean).join(' · ')})`);
      return res;
    }
    throw new Error('Cần kết nối Backend Spring Boot để cấp phát từ kho thiết bị.');
  };

  const cancelPackage = async (elderId = selectedElderId) => {
    if (!isLive) {
      throw new Error('Cần kết nối Backend Spring Boot để hủy gói và thu hồi thiết bị.');
    }
    await carenestApi.cancelDevicePackage(elderId);
    await refreshLive(elderId);
    notify('Đã hủy gói dịch vụ và thu hồi toàn bộ thiết bị về kho.');
  };

  return {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
    cameras, watches, mockWatches, vitals, vitalAlerts, inventory, latestSheetMetrics, loading, refreshLive,
    linkCamera, linkSmartwatch, purchasePackage, cancelPackage, toggleCameraStatus, unlinkCamera,
    toggleWatchConnection, unlinkSmartwatch, updateThresholds, syncVitalSigns,
  };
}
