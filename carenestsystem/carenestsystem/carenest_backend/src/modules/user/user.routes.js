const express = require('express');

const { authenticateToken } = require('../../middlewares/auth.middleware');
const userController = require('./user.controller');

const router = express.Router();

router.use(authenticateToken);
router.get('/', userController.getUsers);
router.get('/:id', userController.getUserById);
router.patch('/:id', userController.updateUser);

module.exports = router;
