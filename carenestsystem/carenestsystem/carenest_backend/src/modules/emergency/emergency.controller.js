const { asyncHandler } = require('../../middlewares/error.middleware');
const emergencyService = require('./emergency.service');

const getEmergencyAlerts = asyncHandler(async (req, res) => {
  const alerts = await emergencyService.listEmergencyAlerts({
    limit: req.query.limit || 50,
    offset: req.query.offset || 0,
  });
  res.json({ success: true, data: alerts });
});

const getEmergencyAlertById = asyncHandler(async (req, res) => {
  const alert = await emergencyService.getEmergencyAlertById(Number(req.params.id));
  res.json({ success: true, data: alert });
});

const createEmergencyAlert = asyncHandler(async (req, res) => {
  const alert = await emergencyService.createEmergencyAlert(req.body);
  res.status(201).json({ success: true, data: alert });
});

const resolveEmergencyAlert = asyncHandler(async (req, res) => {
  const alert = await emergencyService.resolveEmergencyAlert(
    Number(req.params.id),
    req.user?.id,
  );
  res.json({ success: true, data: alert });
});

module.exports = {
  getEmergencyAlerts,
  getEmergencyAlertById,
  createEmergencyAlert,
  resolveEmergencyAlert,
};
