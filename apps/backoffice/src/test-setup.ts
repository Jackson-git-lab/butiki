import "@testing-library/jest-dom/vitest"
import { createI18n } from "@butiki/i18n/react"
import { cleanup, configure } from "@testing-library/react"
import { afterEach } from "vitest"

// findBy… attend 1 s par défaut : trop court quand la machine est chargée (lint, services lancés en parallèle).
configure({ asyncUtilTimeout: 10_000 })

// Les tests lisent l'interface en français, la langue par défaut.
const i18n = createI18n("fr")

afterEach(async () => {
  cleanup()
  await i18n.changeLanguage("fr")
})

// jsdom n'a pas ResizeObserver ; les composants Radix (boutons radio, interrupteurs) s'en servent pour leur taille.
globalThis.ResizeObserver ??= class {
  observe() {}
  unobserve() {}
  disconnect() {}
}

// Ni la capture du pointeur ni le défilement, dont les listes déroulantes Radix se servent à l'ouverture.
Element.prototype.hasPointerCapture ??= () => false
Element.prototype.scrollIntoView ??= () => {}
