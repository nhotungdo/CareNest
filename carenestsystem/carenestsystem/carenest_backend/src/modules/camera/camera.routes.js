const express = require('express');

const { authenticateToken } = require('../../middlewares/auth.middleware');
const cameraController = require('./camera.controller');

const router = express.Router();

router.use(authenticateToken);
router.get('/', cameraController.getCameras);
router.get('/:id', cameraController.getCameraById);
router.post('/', cameraController.createCamera);

module.exports = router;
