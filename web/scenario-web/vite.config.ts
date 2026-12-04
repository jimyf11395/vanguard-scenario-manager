import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// En desarrollo el frontend corre en :5173 y las APIs/Keycloak salen por Traefik en :8090.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': 'http://localhost:8090',
      '/auth': 'http://localhost:8090',
    },
  },
})
