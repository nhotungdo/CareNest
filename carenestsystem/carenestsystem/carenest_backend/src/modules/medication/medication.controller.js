const { asyncHandler } = require('../../middlewares/error.middleware');
const medicationService = require('./medication.service');

const getMedications = asyncHandler(async (req, res) => {
  const schedules = await medicationService.listMedicationSchedules(
    req.query.userId ? Number(req.query.userId) : null,
  );
  res.json({ success: true, data: schedules });
});

const getMedicationById = asyncHandler(async (req, res) => {
  const schedule = await medicationService.getMedicationById(Number(req.params.id));
  res.json({ success: true, data: schedule });
});

const createMedication = asyncHandler(async (req, res) => {
  const schedule = await medicationService.createMedicationSchedule(req.body);
  res.status(201).json({ success: true, data: schedule });
});

const markMedicationTaken = asyncHandler(async (req, res) => {
  const schedule = await medicationService.markAsTaken(Number(req.params.id));
  res.json({ success: true, data: schedule });
});

module.exports = {
  getMedications,
  getMedicationById,
  createMedication,
  markMedicationTaken,
};
