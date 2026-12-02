/* global process */
import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { VitePWA } from "vite-plugin-pwa";

// Identité de l'appli installée (PWA), fixée à la construction de l'image.
// Le nom et les couleurs affichés dans l'appli viennent de l'API (/api/config).
const APP_NAME = process.env.VITE_APP_NAME || "Tutti – Espace membres";
const APP_SHORT_NAME = process.env.VITE_APP_SHORT_NAME || "Tutti";
const THEME_COLOR = process.env.VITE_THEME_COLOR || "#0f766e";

export default defineConfig({
  plugins: [
    react(),
    VitePWA({
      registerType: "autoUpdate",
      includeAssets: ["icons/apple-touch-icon.png", "icons/favicon-48.png"],
      manifest: {
        name: APP_NAME,
        short_name: APP_SHORT_NAME,
        description: "L'espace des membres de votre ensemble musical",
        lang: "fr",
        start_url: "/",
        scope: "/",
        display: "standalone",
        orientation: "portrait",
        background_color: THEME_COLOR,
        theme_color: THEME_COLOR,
        icons: [
          { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png" },
          { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png" },
          { src: "/icons/icon-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
        ],
      },
      workbox: {
        // L'API n'est jamais mise en cache par le service worker (données personnelles, sessions)
        navigateFallbackDenylist: [/^\/api\//],
        runtimeCaching: [],
      },
    }),
  ],
  server: {
    port: 5174,
    proxy: {
      "/api": { target: "http://localhost:5100", changeOrigin: true },
    },
  },
});
