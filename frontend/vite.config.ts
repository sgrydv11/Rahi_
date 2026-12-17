import {readFileSync} from 'node:fs';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  return {
    plugins: [react(), {
      name: 'development-react-scan',
      apply: 'serve',
      transformIndexHtml() {
        if (mode !== 'scan') return [];
        return [{ tag: 'script', attrs: {
          src: 'https://unpkg.com/react-scan@0.5.7/dist/auto.global.js',
          crossorigin: 'anonymous',
        }, injectTo: 'head-prepend' }];
      },
    }],
    build: { sourcemap: false, minify: true },
    define:{'import.meta.env.VITE_APP_VERSION':JSON.stringify(JSON.parse(readFileSync(new URL('../mobile/app.json',import.meta.url),'utf8')).expo.version)},
    server: {
      port: 5173,
      strictPort: true,
      proxy: { '/api': {
        target: env.API_PROXY_TARGET || 'http://localhost:8080', changeOrigin: true,
        // Explicit opt-in for a loopback preview using the hosted API.
        // Production CORS and origin validation remain enforced on the API.
        ...(env.API_PROXY_HOSTED_PREVIEW === 'true' && env.API_PROXY_TARGET?.startsWith('https://') ? {
          configure(proxy) {
            proxy.on('proxyReq', (request, incoming) => {
              if (incoming.headers.origin && /^https?:\/\/(127\.0\.0\.1|localhost)(:\d+)?$/.test(incoming.headers.origin)) {
                request.setHeader('Origin', new URL(env.API_PROXY_TARGET).origin);
              }
            });
          },
        } : {}),
      } },
    },
  };
});
