const express = require('express');

const { authenticateToken } = require('../../middlewares/auth.middleware');
const emergencyController = require('./emergency.controller');

const router = express.Router();

router.use(authenticateToken);
router.get('/', emergencyController.getEmergencyAlerts);
router.get('/:id', emergencyController.getEmergencyAlertById);
router.post('/', emergencyController.createEmergencyAlert);
router.patch('/:id/resolve', emergencyController.resolveEmergencyAlert);

module.exports = router;
