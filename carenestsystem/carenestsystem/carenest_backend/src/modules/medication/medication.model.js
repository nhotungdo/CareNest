const { createBaseModel, query } = require('../../config/database');

const baseModel = createBaseModel('medication_schedules', 'schedule_time ASC');

async function findByUserId(userId) {
  return query(
    'SELECT * FROM medication_schedules WHERE user_id = ? AND is_active = 1 ORDER BY schedule_time ASC',
    [userId],
  );
}

module.exports = {
  ...baseModel,
  findByUserId,
};
