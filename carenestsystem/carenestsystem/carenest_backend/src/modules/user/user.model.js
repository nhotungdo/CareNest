const { createBaseModel, query } = require('../../config/database');

const baseModel = createBaseModel('users', 'id DESC');

async function findByPhone(phone) {
  const rows = await query(
    'SELECT * FROM users WHERE phone = ? LIMIT 1',
    [phone],
  );
  return rows[0] || null;
}

async function listPublicUsers(limit = 50, offset = 0) {
  return query(
    'SELECT id, full_name, phone, email, role, avatar_url, is_active, created_at FROM users ORDER BY id DESC LIMIT ? OFFSET ?',
    [Number(limit), Number(offset)],
  );
}

module.exports = {
  ...baseModel,
  findByPhone,
  listPublicUsers,
};
