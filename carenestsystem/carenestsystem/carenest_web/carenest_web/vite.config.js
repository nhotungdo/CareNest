import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  // Gọi /api/... từ React sẽ được chuyển tới Spring Boot
  server: { port: 5173, proxy: { '/api': 'http://localhost:8080' } },
});
