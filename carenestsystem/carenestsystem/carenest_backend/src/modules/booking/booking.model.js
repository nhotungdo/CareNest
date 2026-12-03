const { createBaseModel, query } = require('../../config/database');

const baseModel = createBaseModel('bookings', 'scheduled_at DESC');

async function findAllWithDetails(limit = 50, offset = 0) {
  return query(
    `SELECT b.*, s.name AS service_name
     FROM bookings b
     LEFT JOIN services s ON s.id = b.service_id
     ORDER BY b.scheduled_at DESC
     LIMIT ? OFFSET ?`,
    [Number(limit), Number(offset)],
  );
}

module.exports = {
  ...baseModel,
  findAllWithDetails,
};
