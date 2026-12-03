const { createBaseModel, query } = require('../../config/database');

const baseModel = createBaseModel('health_records', 'recorded_at DESC');

async function findByUserId(userId, limit = 50) {
  return query(
    'SELECT * FROM health_records WHERE user_id = ? ORDER BY recorded_at DESC LIMIT ?',
    [userId, Number(limit)],
  );
}

module.exports = {
  ...baseModel,
  findByUserId,
};
