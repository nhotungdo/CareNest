const { AppError } = require('../../middlewares/error.middleware');
const bookingModel = require('./booking.model');

async function listBookings({ limit, offset }) {
  return bookingModel.findAllWithDetails(limit, offset);
}

async function getBookingById(id) {
  const booking = await bookingModel.findById(id);
  if (!booking) {
    throw new AppError('Không tìm thấy lịch đặt', 404);
  }
  return booking;
}

async function createBooking(payload) {
  return bookingModel.create({
    elderly_user_id: payload.elderlyUserId,
    booked_by_user_id: payload.bookedByUserId,
    caregiver_user_id: payload.caregiverUserId || null,
    service_id: payload.serviceId,
    scheduled_at: payload.scheduledAt,
    duration_minutes: payload.durationMinutes || 60,
    total_price: payload.totalPrice || 0,
    status: 'pending',
    notes: payload.notes || null,
    address: payload.address,
  });
}

async function updateBookingStatus(id, status) {
  await getBookingById(id);
  return bookingModel.updateById(id, { status });
}

module.exports = {
  listBookings,
  getBookingById,
  createBooking,
  updateBookingStatus,
};
