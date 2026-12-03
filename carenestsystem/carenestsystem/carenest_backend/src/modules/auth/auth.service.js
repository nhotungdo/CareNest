const bcrypt = require('bcryptjs');
const crypto = require('crypto');
const jwt = require('jsonwebtoken');

const { AppError } = require('../../middlewares/error.middleware');
const userModel = require('../user/user.model');
const { sanitizeUser } = require('../user/user.service');

function signAccessToken(user) {
  const secret = process.env.JWT_SECRET || 'carenest_dev_secret';
  const expiresIn = process.env.JWT_EXPIRES_IN || '7d';
  return jwt.sign({ id: user.id, role: user.role }, secret, { expiresIn });
}

function normalizePhone(phone) {
  return String(phone || '').replace(/\s+/g, '').trim();
}

async function login({ phone, password }) {
  const normalizedPhone = normalizePhone(phone);
  if (!normalizedPhone || !password) {
    throw new AppError('Vui lòng nhập đầy đủ số điện thoại và mật khẩu', 400);
  }

  const user = await userModel.findByPhone(normalizedPhone);
  if (!user) {
    throw new AppError('Số điện thoại hoặc mật khẩu không chính xác', 401);
  }

  const isPasswordMatch = await bcrypt.compare(password, user.password_hash);
  if (!isPasswordMatch) {
    throw new AppError('Số điện thoại hoặc mật khẩu không chính xác', 401);
  }

  return {
    token: signAccessToken(user),
    user: sanitizeUser(user),
  };
}

async function register({ fullName, phone, password, email, role = 'relative' }) {
  const normalizedPhone = normalizePhone(phone);
  if (!fullName || !normalizedPhone || !password) {
    throw new AppError('Thiếu thông tin đăng ký bắt buộc', 400);
  }

  const existing = await userModel.findByPhone(normalizedPhone);
  if (existing) {
    throw new AppError('Số điện thoại đã được đăng ký', 409);
  }

  const passwordHash = await bcrypt.hash(password, 10);
  const created = await userModel.create({
    full_name: fullName,
    phone: normalizedPhone,
    email: email || null,
    password_hash: passwordHash,
    role,
  });

  return {
    token: signAccessToken(created),
    user: sanitizeUser(created),
  };
}

async function requestPasswordReset({ phone }) {
  const normalizedPhone = normalizePhone(phone);
  const user = await userModel.findByPhone(normalizedPhone);
  if (!user) {
    throw new AppError('Không tìm thấy tài khoản với số điện thoại này', 404);
  }

  const pinCode = String(crypto.randomInt(100000, 1000000));
  const pinHash = await bcrypt.hash(pinCode, 8);
  const expiresAt = new Date(Date.now() + 10 * 60 * 1000);

  await userModel.updateById(user.id, {
    reset_pin_hash: pinHash,
    reset_pin_expires_at: expiresAt,
  });

  return {
    phone: normalizedPhone,
    expiresInSeconds: 600,
    ...(process.env.NODE_ENV === 'development' ? { debugPin: pinCode } : {}),
  };
}

async function verifySecurityPin({ phone, pin }) {
  const normalizedPhone = normalizePhone(phone);
  const user = await userModel.findByPhone(normalizedPhone);
  if (!user || !user.reset_pin_hash || !user.reset_pin_expires_at) {
    throw new AppError('Mã xác minh không hợp lệ hoặc đã hết hạn', 400);
  }

  if (new Date(user.reset_pin_expires_at).getTime() < Date.now()) {
    throw new AppError('Mã xác minh đã hết hạn', 400);
  }

  const isPinValid = await bcrypt.compare(String(pin || ''), user.reset_pin_hash);
  if (!isPinValid) {
    throw new AppError('Mã xác minh không chính xác', 400);
  }

  return { verified: true };
}

async function resetPassword({ phone, pin, newPassword }) {
  if (!newPassword || newPassword.length < 6) {
    throw new AppError('Mật khẩu mới phải có ít nhất 6 ký tự', 400);
  }

  await verifySecurityPin({ phone, pin });
  const normalizedPhone = normalizePhone(phone);
  const user = await userModel.findByPhone(normalizedPhone);
  const passwordHash = await bcrypt.hash(newPassword, 10);

  await userModel.updateById(user.id, {
    password_hash: passwordHash,
    reset_pin_hash: null,
    reset_pin_expires_at: null,
  });

  return { updated: true };
}

module.exports = {
  login,
  register,
  requestPasswordReset,
  verifySecurityPin,
  resetPassword,
};
