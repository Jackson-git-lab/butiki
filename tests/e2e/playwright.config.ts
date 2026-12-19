import { defineConfig, devices } from "@playwright/test"
import { env } from "./support/env"

/**
 * Recette de bout en bout contre la pile de développement (voir docs/e2e.md).
 * Les scénarios créent chacun leur commerçant et leur boutique : ils peuvent se rejouer sans remise à zéro.
 */
export default defineConfig({
  testDir: "./scenarios",
  // Un seul fichier à la fois : le faux Jèko est partagé (pannes injectées, webhooks) et la machine est modeste.
  workers: 1,
  fullyParallel: false,
  timeout: 120_000,
  expect: { timeout: 20_000 },
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["list"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: env.vitrine,
    locale: "fr-FR",
    trace: "retain-on-failure",
  },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
})
