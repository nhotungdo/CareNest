const mysql = require('mysql2/promise');

const pool = mysql.createPool({
  host: process.env.DB_HOST || 'localhost',
  port: Number(process.env.DB_PORT || 3306),
  user: process.env.DB_USER || 'root',
  password: process.env.DB_PASSWORD || '',
  database: process.env.DB_NAME || 'nestcare_db',
  waitForConnections: true,
  connectionLimit: 10,
  queueLimit: 0,
});

/**
 * Thực thi câu truy vấn tham số hóa trên pool MySQL.
 */
async function query(sql, params = []) {
  const [rows] = await pool.execute(sql, params);
  return rows;
}

/**
 * Tạo tập thao tác CRUD dùng chung cho bảng có cột khóa chính `id`.
 */
function createBaseModel(tableName, orderBy = 'id DESC') {
  return {
    async findAll(limit = 50, offset = 0) {
      return query(
        `SELECT * FROM ${tableName} ORDER BY ${orderBy} LIMIT ? OFFSET ?`,
        [Number(limit), Number(offset)],
      );
    },

    async findById(id) {
      const rows = await query(
        `SELECT * FROM ${tableName} WHERE id = ? LIMIT 1`,
        [id],
      );
      return rows[0] || null;
    },

    async create(data) {
      const keys = Object.keys(data);
      const placeholders = keys.map(() => '?').join(', ');
      const values = keys.map((key) => data[key]);
      const result = await query(
        `INSERT INTO ${tableName} (${keys.join(', ')}) VALUES (${placeholders})`,
        values,
      );
      return this.findById(result.insertId);
    },

    async updateById(id, data) {
      const keys = Object.keys(data);
      if (keys.length === 0) {
        return this.findById(id);
      }
      const setClause = keys.map((key) => `${key} = ?`).join(', ');
      const values = [...keys.map((key) => data[key]), id];
      await query(
        `UPDATE ${tableName} SET ${setClause} WHERE id = ?`,
        values,
      );
      return this.findById(id);
    },
  };
}

async function testConnection() {
  await query('SELECT 1');
}

module.exports = {
  pool,
  query,
  createBaseModel,
  testConnection,
};
