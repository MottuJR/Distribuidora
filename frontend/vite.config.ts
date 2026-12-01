import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Puerto 5174 (y backend en 8081, Postgres en 5433) para poder correr en paralelo con el ERP de la panadería.
export default defineConfig({
  plugins: [react()],
  server: { port: 5174, strictPort: true },
})
