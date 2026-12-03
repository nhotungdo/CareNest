const express = require('express');

const { authenticateToken } = require('../../middlewares/auth.middleware');
const bookingController = require('./booking.controller');

const router = express.Router();

router.use(authenticateToken);
router.get('/', bookingController.getBookings);
router.get('/:id', bookingController.getBookingById);
router.post('/', bookingController.createBooking);
router.patch('/:id/status', bookingController.updateBookingStatus);

module.exports = router;
