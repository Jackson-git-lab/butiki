import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { describe, expect, it } from "vitest"
import { routes } from "./routes"

function renderAt(path: string) {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
}

describe("back-office", () => {
  it("salue le commerçant à l'accueil", async () => {
    renderAt("/")
    expect(await screen.findByRole("heading", { name: /^(Bonjour|Bonsoir)$/ })).toBeInTheDocument()
  })

  it("affiche une page introuvable pour une adresse inconnue", async () => {
    renderAt("/nimporte-quoi")
    expect(await screen.findByRole("heading", { name: "Page introuvable" })).toBeInTheDocument()
  })

  it("passe en anglais quand on choisit EN", async () => {
    renderAt("/")
    await userEvent.click(await screen.findByRole("radio", { name: "English" }))

    expect(screen.getByRole("heading", { name: /^(Hello|Good evening)$/ })).toBeInTheDocument()
    expect(document.documentElement.lang).toBe("en")
    expect(localStorage.getItem("butiki.langue")).toBe("en")
  })
})
