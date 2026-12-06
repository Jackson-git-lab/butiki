import { messages, type Locale } from "@butiki/i18n"
import { render, screen } from "@testing-library/react"
import { NextIntlClientProvider } from "next-intl"
import { expect, it } from "vitest"
import HomePage from "./page"

function renderIn(locale: Locale) {
  render(
    <NextIntlClientProvider locale={locale} messages={messages[locale]}>
      <HomePage />
    </NextIntlClientProvider>,
  )
}

it("annonce une boutique en préparation", () => {
  renderIn("fr")
  expect(screen.getByRole("heading", { name: "Cette boutique ouvre bientôt" })).toBeInTheDocument()
  expect(screen.getByRole("link", { name: "Créer ma boutique avec Butiki" })).toHaveAttribute(
    "href",
    "https://butiki.ci",
  )
})

it("s'affiche en anglais pour une boutique anglophone", () => {
  renderIn("en")
  expect(screen.getByRole("heading", { name: "This shop opens soon" })).toBeInTheDocument()
})
