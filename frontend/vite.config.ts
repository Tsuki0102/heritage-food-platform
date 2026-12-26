import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '0.0.0.0',
    port: 3000,
    strictPort: true,
    proxy: {
      '/api': { target: 'http://localhost:8088', changeOrigin: true },
      '/file': { target: 'http://localhost:8088', changeOrigin: true },
      '/agent-api': {
        target: 'http://127.0.0.1:8090',
        changeOrigin: true,
        rewrite: path => path.replace(/^\/agent-api/, '')
      }
    }
  },
  build: {
    target: 'es2022',
    sourcemap: true,
    chunkSizeWarningLimit: 900
  }
})
