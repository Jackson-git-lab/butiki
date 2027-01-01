import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, render, screen } from "@testing-library/react"
import { createMemoryRouter, RouterProvider } from "react-router"
import { expect, it, vi } from "vitest"
import { routes } from "./routes"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

vi.mock("./api", () => ({
  onSessionLost: () => () => {},
  api: {
    identity: {
      GET: async () => ({
        data: { staff: true, mfaEnabled: true, mfaRequired: false },
        response: { ok: true, status: 200 },
      }),
    },
    commerce: {
      GET: async (path: string) =>
        path === "/admin/shops"
          ? { data: { items: [], total: 0, limit: 20, offset: 0 }, response: { ok: true, status: 200 } }
          : { response: { ok: false, status: 503 } },
    },
    payments: { GET: async () => ({ response: { ok: false, status: 503 } }) },
  },
}))

it("affiche la liste des boutiques à l'accueil", async () => {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={createMemoryRouter(routes)} />
    </QueryClientProvider>,
  )
  expect(await screen.findByRole("heading", { name: "Boutiques" })).toBeInTheDocument()
})
