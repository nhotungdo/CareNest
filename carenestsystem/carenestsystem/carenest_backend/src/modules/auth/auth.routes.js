const express = require('express');

const authController = require('./auth.controller');

const router = express.Router();

router.post('/login', authController.login);
router.post('/register', authController.register);
router.post('/forgot-password', authController.forgotPassword);
router.post('/verify-pin', authController.verifyPin);
router.post('/reset-password', authController.resetPassword);

module.exports = router;
