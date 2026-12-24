import tailwindcss from "@tailwindcss/vite"
import react from "@vitejs/plugin-react"
import { defineConfig } from "vitest/config"

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5175,
    // En dev, /api est relayé vers la passerelle : même origine, donc ni CORS ni cookies tiers.
    proxy: { "/api": { target: "http://localhost:8080", rewrite: (path) => path.replace(/^\/api/, "") } },
  },
  test: {
    environment: "jsdom",
    setupFiles: ["./src/test-setup.ts"],
    // Le fetch de Node n'accepte que des adresses complètes.
    env: { VITE_API_URL: "http://localhost/api" },
    // Le premier rendu charge tout le design system : 5 s par défaut, c'est court sur une machine chargée.
    testTimeout: 15_000,
  },
})
