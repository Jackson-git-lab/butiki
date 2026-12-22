import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { render, screen } from "@testing-library/react"
import { createMemoryRouter, RouterProvider } from "react-router"
import { expect, it, vi } from "vitest"
import { routes } from "./routes"

vi.mock("./api", () => ({
  api: {
    commerce: {
      GET: async () => ({ data: { items: [], total: 0, limit: 20, offset: 0 }, response: { ok: true, status: 200 } }),
    },
  },
}))

it("affiche la liste des boutiques à l'accueil", () => {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={createMemoryRouter(routes)} />
    </QueryClientProvider>,
  )
  expect(screen.getByRole("heading", { name: "Boutiques" })).toBeInTheDocument()
})
