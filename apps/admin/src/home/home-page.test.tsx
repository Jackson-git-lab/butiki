import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, render, screen } from "@testing-library/react"
import { MemoryRouter } from "react-router"
import { expect, it, vi } from "vitest"
import { Overview } from "./overview"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ commerce: vi.fn(), payments: vi.fn() }))
vi.mock("../api", () => ({ api: { commerce: { GET: api.commerce }, payments: { GET: api.payments } } }))

const figures = {
  generatedAt: "2027-01-01T12:00:00Z",
  shops: [{ country: "SN", status: "PUBLISHED", count: 2 }],
  orders: [
    { currency: "XOF", orders: 3, paidOrders: 2, volume: 15000 },
    { currency: "GNF", orders: 1, paidOrders: 1, volume: 90000 },
  ],
  subscriptions: [{ status: "TRIALING", count: 4 }],
  verificationsToReview: 1,
  openReports: 5,
}

function renderOverview() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <Overview />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

it("donne le volume par devise et signale Paiements en panne sans afficher zéro", async () => {
  api.commerce.mockResolvedValue({ data: figures, response: { ok: true, status: 200 } })
  api.payments.mockResolvedValue({ response: { ok: false, status: 503 } })
  renderOverview()

  expect(await screen.findByRole("link", { name: /Signalements\s*5/ })).toBeInTheDocument()
  expect(await screen.findByText(/Paiements ne répond pas/)).toBeInTheDocument()
  expect(screen.getByRole("cell", { name: "Sénégal" })).toBeInTheDocument()
  expect(screen.getByRole("cell", { name: "XOF" })).toBeInTheDocument()
  expect(screen.getByRole("cell", { name: "GNF" })).toBeInTheDocument()
  expect(screen.queryByText("Dossiers de risque ouverts")).not.toBeInTheDocument()
})
