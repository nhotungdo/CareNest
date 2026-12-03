const jwt = require('jsonwebtoken');
const { AppError } = require('./error.middleware');

/**
 * Xác thực Bearer JWT token từ header Authorization.
 */
function authenticateToken(req, _res, next) {
  const authHeader = req.headers.authorization || '';
  const [scheme, token] = authHeader.split(' ');

  if (scheme !== 'Bearer' || !token) {
    return next(new AppError('Yêu cầu xác thực token hợp lệ', 401));
  }

  try {
    const secret = process.env.JWT_SECRET || 'carenest_dev_secret';
    req.user = jwt.verify(token, secret);
    return next();
  } catch (_error) {
    return next(new AppError('Token không hợp lệ hoặc đã hết hạn', 401));
  }
}

/**
 * Phân quyền truy cập theo vai trò người dùng.
 */
function authorizeRoles(...allowedRoles) {
  return (req, _res, next) => {
    if (!req.user || !allowedRoles.includes(req.user.role)) {
      return next(new AppError('Bạn không có quyền thực hiện thao tác này', 403));
    }
    return next();
  };
}

module.exports = {
  authenticateToken,
  authorizeRoles,
};
