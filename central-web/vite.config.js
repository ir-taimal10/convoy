import { defineConfig, loadEnv } from 'vite';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const apiTarget = env.VITE_API_BASE_URL || env.CONVOY_SERVER_URL || `http://localhost:${env.VITE_BACKEND_PORT || 8090}`;

  return {
    root: '.',
    publicDir: 'static',
    build: {
      outDir: '../service-api/public',
      emptyOutDir: true,
      sourcemap: false
    },
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: apiTarget,
          changeOrigin: true
        },
        '/assets': {
          target: apiTarget,
          changeOrigin: true
        }
      }
    }
  };
});
