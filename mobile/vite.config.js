import { defineConfig } from 'vite'

const local = {
  host: '127.0.0.1',
  port: 5173,
  strictPort: true,
  proxy: { '/api/v1': { target: 'http://127.0.0.1:8080', changeOrigin: true } },
}
export default defineConfig({ server: local, preview: local })
