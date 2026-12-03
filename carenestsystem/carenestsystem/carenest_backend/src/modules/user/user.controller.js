const { asyncHandler } = require('../../middlewares/error.middleware');
const userService = require('./user.service');

const getUsers = asyncHandler(async (req, res) => {
  const users = await userService.listUsers({
    limit: req.query.limit || 50,
    offset: req.query.offset || 0,
  });
  res.json({ success: true, data: users });
});

const getUserById = asyncHandler(async (req, res) => {
  const user = await userService.getUserById(Number(req.params.id));
  res.json({ success: true, data: user });
});

const updateUser = asyncHandler(async (req, res) => {
  const user = await userService.updateUser(Number(req.params.id), req.body);
  res.json({ success: true, data: user });
});

module.exports = {
  getUsers,
  getUserById,
  updateUser,
};
