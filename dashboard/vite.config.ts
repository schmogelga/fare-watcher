import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

const coreTarget = process.env.FARE_WATCHER_API_PROXY ?? 'http://127.0.0.1:8080'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      // Dashboard calls `/api/...`; Vite forwards to Core on localhost.
      '/api': {
        target: coreTarget,
        changeOrigin: false,
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
    },
  },
  test: {
    environment: 'node',
    include: ['src/**/*.test.ts'],
  },
})
