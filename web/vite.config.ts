import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// `base: './'` keeps the build relocatable (Firebase Hosting, GitHub Pages, any sub-path).
export default defineConfig({
  base: './',
  plugins: [react()],
  // Firestore (~580 kB) is only downloaded in Firebase mode, as a lazy chunk.
  build: { target: 'es2020', sourcemap: false, chunkSizeWarningLimit: 700 },
  test: { environment: 'node' },
});
