import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

const proxy = {
  '/api': process.env.LIKE_API_TARGET || 'http://127.0.0.1:8080',
}

export default defineConfig({
  plugins: [vue()],
  server: { proxy },
  preview: { proxy },
})
