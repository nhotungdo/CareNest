const { AppError } = require('../../middlewares/error.middleware');
const emergencyModel = require('./emergency.model');

async function listEmergencyAlerts({ limit, offset }) {
  return emergencyModel.findAll(limit, offset);
}

async function getEmergencyAlertById(id) {
  const alert = await emergencyModel.findById(id);
  if (!alert) {
    throw new AppError('Không tìm thấy cảnh báo khẩn cấp', 404);
  }
  return alert;
}

async function createEmergencyAlert(payload) {
  return emergencyModel.create({
    user_id: payload.userId,
    triggered_by_user_id: payload.triggeredByUserId || payload.userId,
    alert_type: payload.alertType || 'sos',
    severity: payload.severity || 'critical',
    latitude: payload.latitude || null,
    longitude: payload.longitude || null,
    location_address: payload.locationAddress || null,
    status: 'active',
  });
}

async function resolveEmergencyAlert(id, resolvedByUserId) {
  await getEmergencyAlertById(id);
  return emergencyModel.updateById(id, {
    status: 'resolved',
    resolved_by_user_id: resolvedByUserId || null,
    resolved_at: new Date(),
  });
}

module.exports = {
  listEmergencyAlerts,
  getEmergencyAlertById,
  createEmergencyAlert,
  resolveEmergencyAlert,
};
