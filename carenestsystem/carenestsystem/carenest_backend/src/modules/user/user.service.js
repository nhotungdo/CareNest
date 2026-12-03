const { AppError } = require('../../middlewares/error.middleware');
const userModel = require('./user.model');

function sanitizeUser(user) {
  if (!user) return null;
  const { password_hash: _passwordHash, reset_pin_hash: _pinHash, ...safeUser } = user;
  return safeUser;
}

async function listUsers({ limit, offset }) {
  return userModel.listPublicUsers(limit, offset);
}

async function getUserById(id) {
  const user = await userModel.findById(id);
  if (!user) {
    throw new AppError('Không tìm thấy người dùng', 404);
  }
  return sanitizeUser(user);
}

async function updateUser(id, payload) {
  await getUserById(id);
  const allowedFields = {};
  if (payload.fullName !== undefined) allowedFields.full_name = payload.fullName;
  if (payload.email !== undefined) allowedFields.email = payload.email;
  if (payload.avatarUrl !== undefined) allowedFields.avatar_url = payload.avatarUrl;
  if (payload.address !== undefined) allowedFields.address = payload.address;

  const updated = await userModel.updateById(id, allowedFields);
  return sanitizeUser(updated);
}

module.exports = {
  sanitizeUser,
  listUsers,
  getUserById,
  updateUser,
};
