const { asyncHandler } = require('../../middlewares/error.middleware');
const cameraService = require('./camera.service');

const getCameras = asyncHandler(async (req, res) => {
  const cameras = await cameraService.listCameras(
    req.query.userId ? Number(req.query.userId) : null,
  );
  res.json({ success: true, data: cameras });
});

const getCameraById = asyncHandler(async (req, res) => {
  const camera = await cameraService.getCameraById(Number(req.params.id));
  res.json({ success: true, data: camera });
});

const createCamera = asyncHandler(async (req, res) => {
  const camera = await cameraService.createCamera(req.body);
  res.status(201).json({ success: true, data: camera });
});

module.exports = {
  getCameras,
  getCameraById,
  createCamera,
};
