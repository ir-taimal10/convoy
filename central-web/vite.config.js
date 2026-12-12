import { defineConfig } from 'vite';

export default defineConfig({
  root: '.',
  publicDir: 'static',
  build: {
    outDir: '../server/public',
    emptyOutDir: true,
    sourcemap: false
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8090',
        changeOrigin: true
      }
    }
  }
});
