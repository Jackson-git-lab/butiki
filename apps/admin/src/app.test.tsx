import { render, screen } from "@testing-library/react"
import { createMemoryRouter, RouterProvider } from "react-router"
import { expect, it } from "vitest"
import { routes } from "./routes"

it("affiche la liste des boutiques à l'accueil", () => {
  render(<RouterProvider router={createMemoryRouter(routes)} />)
  expect(screen.getByRole("heading", { name: "Boutiques" })).toBeInTheDocument()
})
