import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// W trybie deweloperskim (npm run dev) żądania /api trafiają do backendu na porcie 8080.
// W Dockerze to samo robi nginx (frontend/nginx.conf).
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
});
