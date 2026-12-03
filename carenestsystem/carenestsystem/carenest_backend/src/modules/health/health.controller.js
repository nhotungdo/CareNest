const { asyncHandler } = require('../../middlewares/error.middleware');
const healthService = require('./health.service');

const getHealthRecords = asyncHandler(async (req, res) => {
  const records = await healthService.listHealthRecords({
    userId: req.query.userId ? Number(req.query.userId) : null,
    limit: req.query.limit || 50,
    offset: req.query.offset || 0,
  });
  res.json({ success: true, data: records });
});

const getHealthRecordById = asyncHandler(async (req, res) => {
  const record = await healthService.getHealthRecordById(Number(req.params.id));
  res.json({ success: true, data: record });
});

const createHealthRecord = asyncHandler(async (req, res) => {
  const record = await healthService.createHealthRecord(req.body);
  res.status(201).json({ success: true, data: record });
});

module.exports = {
  getHealthRecords,
  getHealthRecordById,
  createHealthRecord,
};
