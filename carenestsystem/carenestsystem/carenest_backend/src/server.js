require('dotenv').config();

const app = require('./app');
const { testConnection } = require('./config/database');

const port = Number(process.env.PORT || 3000);

async function startServer() {
  try {
    await testConnection();
    console.log('Connected to MySQL nestcare_db');
  } catch (error) {
    console.warn('Database connection skipped at startup:', error.message);
  }

  app.listen(port, () => {
    console.log(`CareNest backend listening on port ${port}`);
  });
}

startServer();
