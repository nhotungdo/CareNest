const { createBaseModel, query } = require('../../config/database');

const baseModel = createBaseModel('devices', 'id DESC');

async function findAllCameras(userId = null) {
  if (userId) {
    return query(
      "SELECT * FROM devices WHERE device_type = 'camera' AND user_id = ? ORDER BY id DESC",
      [userId],
    );
  }
  return query("SELECT * FROM devices WHERE device_type = 'camera' ORDER BY id DESC");
}

module.exports = {
  ...baseModel,
  findAllCameras,
};
