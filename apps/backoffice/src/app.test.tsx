import { render, screen } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { describe, expect, it, vi } from "vitest"
import { routes } from "./routes"
import { SignInPage } from "./pages/sign-in"

function renderAt(path: string) {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
}

describe("back-office", () => {
  it("affiche le tableau de bord à l'accueil", () => {
    renderAt("/")
    expect(screen.getByRole("heading", { name: "Tableau de bord" })).toBeInTheDocument()
  })

  it("affiche une page introuvable pour une adresse inconnue", () => {
    renderAt("/nimporte-quoi")
    expect(screen.getByRole("heading", { name: "Page introuvable" })).toBeInTheDocument()
  })

  it("refuse un numéro de téléphone incomplet", async () => {
    const onSubmit = vi.fn()
    render(<SignInPage onSubmit={onSubmit} />)

    await userEvent.type(screen.getByLabelText("Numéro de téléphone"), "07 12")
    await userEvent.click(screen.getByRole("button", { name: "Recevoir le code" }))

    expect(await screen.findByText(/Le numéro doit avoir 10 chiffres/)).toBeInTheDocument()
    expect(onSubmit).not.toHaveBeenCalled()
  })

  it("accepte un numéro complet", async () => {
    const onSubmit = vi.fn()
    render(<SignInPage onSubmit={onSubmit} />)

    await userEvent.type(screen.getByLabelText("Numéro de téléphone"), "07 12 34 56 78")
    await userEvent.click(screen.getByRole("button", { name: "Recevoir le code" }))

    expect(onSubmit).toHaveBeenCalledWith({ phone: "07 12 34 56 78" }, expect.anything())
  })
})
