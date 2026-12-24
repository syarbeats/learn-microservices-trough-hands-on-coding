import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// The browser only ever talks to its own origin. In development Vite forwards /api to the
// gateway; in Docker nginx does the same (see nginx.conf.template), so no CORS setup is needed.
// owasp-ignore-next-line A02:2021-005 -- development proxy on the same computer
const gateway = process.env.GATEWAY_URL ?? 'http://localhost:8080'
const toGateway = { target: gateway, changeOrigin: true }
const proxy = {
  '/api': toGateway,
  // Google sign-in: start, return from Google, and sign out
  '/oauth2': toGateway,
  '/login/oauth2': toGateway,
  '/logout': toGateway,
}

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true, proxy },
  preview: { port: 4173, proxy },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: './src/test/setup.ts',
    restoreMocks: true,
  },
})
