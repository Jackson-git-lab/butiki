import react from "@vitejs/plugin-react"
import { defineConfig } from "vitest/config"

export default defineConfig({
  plugins: [react()],
  test: {
    environment: "jsdom",
    setupFiles: ["./test-setup.ts"],
    // Le premier rendu charge tout le design system : 5 s par défaut, c'est court sur une machine chargée.
    testTimeout: 15_000,
  },
})
