import "@testing-library/jest-dom/vitest"
import { createI18n } from "@butiki/i18n/react"
import { cleanup } from "@testing-library/react"
import { afterEach } from "vitest"

// Les tests lisent l'interface en français, la langue par défaut.
const i18n = createI18n("fr")

afterEach(async () => {
  cleanup()
  await i18n.changeLanguage("fr")
})
