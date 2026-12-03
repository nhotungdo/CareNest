const express = require('express');

const authRoutes = require('../modules/auth/auth.routes');
const userRoutes = require('../modules/user/user.routes');
const healthRoutes = require('../modules/health/health.routes');
const cameraRoutes = require('../modules/camera/camera.routes');
const bookingRoutes = require('../modules/booking/booking.routes');
const medicationRoutes = require('../modules/medication/medication.routes');
const emergencyRoutes = require('../modules/emergency/emergency.routes');

const router = express.Router();

router.get('/health', (_req, res) => {
  res.json({
    success: true,
    message: 'CareNest API is running',
  });
});

router.use('/auth', authRoutes);
router.use('/users', userRoutes);
router.use('/health-records', healthRoutes);
router.use('/cameras', cameraRoutes);
router.use('/bookings', bookingRoutes);
router.use('/medication-schedules', medicationRoutes);
router.use('/emergency-alerts', emergencyRoutes);

module.exports = router;
