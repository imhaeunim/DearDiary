import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api/health': { target: 'http://localhost:8080', rewrite: () => '/actuator/health' },
      '/api': 'http://localhost:8080',
      '/actuator': 'http://localhost:8080',
      '/login': 'http://localhost:8080',
      '/oauth2': 'http://localhost:8080',
    },
  },
})
