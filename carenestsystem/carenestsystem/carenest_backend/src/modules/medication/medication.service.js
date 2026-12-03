const { AppError } = require('../../middlewares/error.middleware');
const medicationModel = require('./medication.model');

async function listMedicationSchedules(userId) {
  if (userId) {
    return medicationModel.findByUserId(userId);
  }
  return medicationModel.findAll(50, 0);
}

async function getMedicationById(id) {
  const schedule = await medicationModel.findById(id);
  if (!schedule) {
    throw new AppError('Không tìm thấy lịch uống thuốc', 404);
  }
  return schedule;
}

async function createMedicationSchedule(payload) {
  return medicationModel.create({
    user_id: payload.userId,
    medication_name: payload.medicationName,
    dosage: payload.dosage,
    schedule_time: payload.scheduleTime,
    frequency: payload.frequency || 'Hàng ngày',
    instructions: payload.instructions || null,
    is_taken_today: false,
    is_active: true,
  });
}

async function markAsTaken(id) {
  await getMedicationById(id);
  return medicationModel.updateById(id, { is_taken_today: true });
}

module.exports = {
  listMedicationSchedules,
  getMedicationById,
  createMedicationSchedule,
  markAsTaken,
};
