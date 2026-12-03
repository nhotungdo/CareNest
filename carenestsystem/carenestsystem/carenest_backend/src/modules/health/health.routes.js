const express = require('express');

const { authenticateToken } = require('../../middlewares/auth.middleware');
const healthController = require('./health.controller');

const router = express.Router();

router.use(authenticateToken);
router.get('/', healthController.getHealthRecords);
router.get('/:id', healthController.getHealthRecordById);
router.post('/', healthController.createHealthRecord);

module.exports = router;
