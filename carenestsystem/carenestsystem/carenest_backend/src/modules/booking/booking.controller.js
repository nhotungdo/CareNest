const { asyncHandler } = require('../../middlewares/error.middleware');
const bookingService = require('./booking.service');

const getBookings = asyncHandler(async (req, res) => {
  const bookings = await bookingService.listBookings({
    limit: req.query.limit || 50,
    offset: req.query.offset || 0,
  });
  res.json({ success: true, data: bookings });
});

const getBookingById = asyncHandler(async (req, res) => {
  const booking = await bookingService.getBookingById(Number(req.params.id));
  res.json({ success: true, data: booking });
});

const createBooking = asyncHandler(async (req, res) => {
  const booking = await bookingService.createBooking(req.body);
  res.status(201).json({ success: true, data: booking });
});

const updateBookingStatus = asyncHandler(async (req, res) => {
  const booking = await bookingService.updateBookingStatus(
    Number(req.params.id),
    req.body.status,
  );
  res.json({ success: true, data: booking });
});

module.exports = {
  getBookings,
  getBookingById,
  createBooking,
  updateBookingStatus,
};
