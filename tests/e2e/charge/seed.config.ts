import { defineConfig } from "@playwright/test"

/** Préparation des données du test de charge (voir docs/charge.md) : réutilise le seed de la recette. */
export default defineConfig({
  testDir: ".",
  testMatch: "seed.spec.ts",
  workers: 1,
  timeout: 300_000,
  reporter: "list",
})
