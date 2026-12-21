import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'
import { VitePWA } from 'vite-plugin-pwa'

// https://vite.dev/config/
export default defineConfig({
  define: { __BUILD__: JSON.stringify(new Date().toISOString()) },
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['apple-touch-icon.png'],
      manifest: {
        name: 'Настолки — библиотека настольных игр',
        short_name: 'Настолки',
        description: 'Каталог твоих настольных игр: поиск, фильтры и случайный выбор.',
        lang: 'ru',
        start_url: '/',
        display: 'standalone',
        orientation: 'portrait',
        background_color: '#070403',
        theme_color: '#1b0f09',
        icons: [
          { src: 'pwa-192.png', sizes: '192x192', type: 'image/png' },
          { src: 'pwa-512.png', sizes: '512x512', type: 'image/png' },
          { src: 'pwa-maskable-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,png,webp,woff2,svg,glb,mp3}'],
        // Модели комнаты и кейса чуть больше 2 МБ: без них приложение офлайн осталось бы плоским.
        maximumFileSizeToCacheInBytes: 3 * 1024 * 1024,
        // API облака никогда не отдаём из кэша и не подменяем страницей приложения.
        navigateFallbackDenylist: [/^\/api\//],
      },
    }),
  ],
  test: {
    environment: 'node',
  },
})
