import { render, screen } from "@testing-library/react"
import { expect, it } from "vitest"
import HomePage from "./page"

it("annonce une boutique en préparation", () => {
  render(<HomePage />)
  expect(screen.getByRole("heading", { name: "Cette boutique ouvre bientôt" })).toBeInTheDocument()
  expect(screen.getByRole("link", { name: "Créer ma boutique avec Butiki" })).toHaveAttribute(
    "href",
    "https://butiki.ci",
  )
})
