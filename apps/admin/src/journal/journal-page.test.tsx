import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { AdminRole } from "../auth/role"
import type { Entry } from "./journal-api"
import { JournalPage } from "./journal-page"
import { merge } from "./merge"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ commerce: vi.fn(), payments: vi.fn(), identity: vi.fn() }))
vi.mock("../api", () => ({
  api: { commerce: { GET: api.commerce }, payments: { GET: api.payments }, identity: { GET: api.identity } },
}))

const entry = (id: string, day: number, source = "PLAN", action = "ACTIVATED"): Entry => ({
  id,
  at: `2027-01-${String(day).padStart(2, "0")}T12:00:00Z`,
  source,
  action,
  actor: "compte-1",
})
const page = (items: Entry[], hasMore = false) => ({ data: { items, hasMore }, response: { ok: true, status: 200 } })

function renderPage({ admin = true } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AdminRole value={admin}>
        <JournalPage />
      </AdminRole>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  api.commerce.mockReset().mockResolvedValue(page([]))
  api.payments.mockReset().mockResolvedValue(page([]))
  api.identity.mockReset().mockResolvedValue(page([]))
})

it("ne montre pas une ligne plus ancienne que ce qu'un service n'a pas fini d'envoyer", () => {
  const merged = merge({
    commerce: { items: [entry("a", 20), entry("b", 10)], hasMore: true },
    payments: { items: [entry("c", 15), entry("d", 5)], hasMore: false },
  })
  expect(merged.items.map((e) => e.id)).toEqual(["a", "c", "b"])
  expect(merged.next).toEqual(["commerce"])
})

it("réunit les services par date et demande la suite à celui qui en a", async () => {
  api.commerce.mockResolvedValueOnce(page([entry("a", 20), entry("b", 10)], true))
  api.commerce.mockResolvedValueOnce(page([entry("c", 8, "SHOP_MODERATION", "BAN")]))
  api.identity.mockResolvedValue(page([entry("d", 15, "PLATFORM_ROLE", "SUPPORT")]))
  renderPage()

  expect(await screen.findByText(/Rôle support donné/)).toBeInTheDocument()
  fireEvent.click(screen.getByRole("button", { name: "Voir plus ancien" }))

  expect(await screen.findByText(/Bannissement/)).toBeInTheDocument()
  expect(api.commerce).toHaveBeenLastCalledWith("/admin/audit", {
    params: { query: { before: "2027-01-10T12:00:00Z", beforeId: "b" } },
  })
})

it("signale un service en panne sans masquer les autres", async () => {
  api.payments.mockResolvedValue({ response: { ok: false, status: 503 } })
  api.identity.mockResolvedValue(page([entry("d", 15, "ACCOUNT_SEARCH", "SEARCH")]))
  renderPage()

  expect(await screen.findByText("Paiements ne répond pas : le journal est incomplet.")).toBeInTheDocument()
  expect(await screen.findByText(/Recherche de compte/)).toBeInTheDocument()
})

it("ne demande rien pour le support", async () => {
  renderPage({ admin: false })
  expect(screen.getByText("Le journal est réservé aux administrateurs.")).toBeInTheDocument()
  await waitFor(() => expect(api.commerce).not.toHaveBeenCalled())
})
