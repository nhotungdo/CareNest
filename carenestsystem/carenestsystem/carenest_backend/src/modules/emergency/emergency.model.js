const { createBaseModel } = require('../../config/database');

const baseModel = createBaseModel('emergency_alerts', 'created_at DESC');

module.exports = {
  ...baseModel,
};
