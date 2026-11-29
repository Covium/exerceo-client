import { fileURLToPath, URL } from 'node:url';
import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import tailwindcss from '@tailwindcss/vite';
import { VitePWA } from 'vite-plugin-pwa';

export default defineConfig(({ mode }) => {
  const isAndroid = mode === 'android';
  return {
    base: isAndroid ? './' : '/',
    plugins: [
      vue(),
      tailwindcss(),
      VitePWA({
        disable: isAndroid,
        registerType: 'autoUpdate',
        includeManifestIcons: false,
        workbox: {
          globPatterns: ['**/*.{js,css,html,png}'],
          navigateFallback: 'index.html',
          navigateFallbackDenylist: [/^\/api/, /^\/socket.io/],
        },
        manifest: {
          name: 'Exerceo',
          short_name: 'Exerceo',
          description: 'Private exercise tracking',
          theme_color: '#090911',
          background_color: '#090911',
          display: 'standalone',
          start_url: '/',
          icons: [
            {
              src: 'icon-192.png',
              sizes: '192x192',
              type: 'image/png',
              purpose: 'any',
            },
            {
              src: 'icon-512.png',
              sizes: '512x512',
              type: 'image/png',
              purpose: 'any',
            },
            {
              src: 'icon-maskable-512.png',
              sizes: '512x512',
              type: 'image/png',
              purpose: 'maskable',
            },
          ],
        },
      }),
    ],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: 'http://localhost:3000',
          changeOrigin: true,
          ws: true,
          rewrite: (path) => path.replace(/^\/api/, ''),
          configure(proxy) {
            proxy.on('error', (_error, _request, response) => {
              if (
                response &&
                'headersSent' in response &&
                !response.headersSent &&
                'writeHead' in response &&
                typeof response.writeHead === 'function'
              ) {
                response.writeHead(503, { 'Content-Type': 'application/json' });
                response.end(JSON.stringify({ message: 'error-network' }));
              }
            });
          },
        },
      },
    },
  };
});
