import { defineConfig } from "vite"
import react from "@vitejs/plugin-react"
import tailwindcss from "@tailwindcss/vite"

// Le serveur de dev sert le prototype et la galerie de composants (playground/).
export default defineConfig({
  root: "playground",
  plugins: [react(), tailwindcss()],
  build: { outDir: "../dist-playground", emptyOutDir: true },
})
