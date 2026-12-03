const express = require('express');

const { authenticateToken } = require('../../middlewares/auth.middleware');
const medicationController = require('./medication.controller');

const router = express.Router();

router.use(authenticateToken);
router.get('/', medicationController.getMedications);
router.get('/:id', medicationController.getMedicationById);
router.post('/', medicationController.createMedication);
router.patch('/:id/taken', medicationController.markMedicationTaken);

module.exports = router;
