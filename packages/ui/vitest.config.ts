import { defineConfig } from "vitest/config"

// Le vite.config.ts sert le playground (root: playground) ; les tests sont dans src/.
export default defineConfig({
  test: { include: ["src/**/*.test.ts"] },
})
