import fs from 'node:fs';
import process from 'node:process';
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const preferredBrowsers = [
  'C:\\Program Files\\CocCoc\\Browser\\Application\\browser.exe',
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
];

if (!process.env.BROWSER) {
  const found = preferredBrowsers.find((p) => fs.existsSync(p));
  if (found) process.env.BROWSER = found;
}

export default defineConfig({
  plugins: [react()],
  // Gọi /api/... từ React sẽ được chuyển tới Spring Boot
  server: {
    host: true,
    port: 5173,
    open: true,
    proxy: { '/api': 'http://localhost:8080' },
  },
});
