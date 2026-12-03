const { AppError } = require('../../middlewares/error.middleware');
const healthModel = require('./health.model');

async function listHealthRecords({ userId, limit, offset }) {
  if (userId) {
    return healthModel.findByUserId(userId, limit);
  }
  return healthModel.findAll(limit, offset);
}

async function getHealthRecordById(id) {
  const record = await healthModel.findById(id);
  if (!record) {
    throw new AppError('Không tìm thấy bản ghi sức khỏe', 404);
  }
  return record;
}

async function createHealthRecord(payload) {
  return healthModel.create({
    user_id: payload.userId,
    device_id: payload.deviceId || null,
    heart_rate: payload.heartRate,
    systolic_bp: payload.systolicBp,
    diastolic_bp: payload.diastolicBp,
    spo2: payload.spo2,
    temperature: payload.temperature,
    steps: payload.steps || 0,
    recorded_at: payload.recordedAt || new Date(),
  });
}

module.exports = {
  listHealthRecords,
  getHealthRecordById,
  createHealthRecord,
};
