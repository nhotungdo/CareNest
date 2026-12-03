const { AppError } = require('../../middlewares/error.middleware');
const cameraModel = require('./camera.model');

async function listCameras(userId) {
  return cameraModel.findAllCameras(userId);
}

async function getCameraById(id) {
  const camera = await cameraModel.findById(id);
  if (!camera || camera.device_type !== 'camera') {
    throw new AppError('Không tìm thấy camera', 404);
  }
  return camera;
}

async function createCamera(payload) {
  return cameraModel.create({
    user_id: payload.userId,
    device_type: 'camera',
    device_name: payload.deviceName,
    serial_number: payload.serialNumber,
    stream_url: payload.streamUrl || null,
    status: payload.status || 'online',
  });
}

module.exports = {
  listCameras,
  getCameraById,
  createCamera,
};
