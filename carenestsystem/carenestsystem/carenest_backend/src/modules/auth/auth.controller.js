const { asyncHandler } = require('../../middlewares/error.middleware');
const authService = require('./auth.service');

const login = asyncHandler(async (req, res) => {
  const result = await authService.login(req.body);
  res.json({ success: true, data: result });
});

const register = asyncHandler(async (req, res) => {
  const result = await authService.register(req.body);
  res.status(201).json({ success: true, data: result });
});

const forgotPassword = asyncHandler(async (req, res) => {
  const result = await authService.requestPasswordReset(req.body);
  res.json({ success: true, data: result });
});

const verifyPin = asyncHandler(async (req, res) => {
  const result = await authService.verifySecurityPin(req.body);
  res.json({ success: true, data: result });
});

const resetPassword = asyncHandler(async (req, res) => {
  const result = await authService.resetPassword(req.body);
  res.json({ success: true, data: result });
});

module.exports = {
  login,
  register,
  forgotPassword,
  verifyPin,
  resetPassword,
};
