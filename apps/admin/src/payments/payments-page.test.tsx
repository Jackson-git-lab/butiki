import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { createMemoryRouter, RouterProvider } from "react-router"
import { beforeEach, expect, it, vi } from "vitest"
import { PaymentsPage } from "./payments-page"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ GET: vi.fn() }))
vi.mock("../api", () => ({ api: { payments: api } }))

const transaction = {
  id: "p1",
  shopId: "s1",
  shopName: "Chez Awa",
  purpose: "ORDER",
  orderId: "o1",
  orderNumber: "CMD-1",
  attempt: 1,
  status: "SUCCEEDED",
  currency: "XOF",
  merchantAmount: 10000,
  grossAmount: 10200,
  reference: "REF-1",
  createdAt: "2026-12-20T10:00:00Z",
}
const summary = {
  payouts: { blocked: { REVIEW_REQUIRED: 2 }, stuck: 0 },
  refunds: { blocked: {}, stuck: 0 },
  platformPayouts: { blocked: {}, stuck: 0 },
  amountMismatches: 0,
  orphanPayments: 0,
  statementGaps: 0,
}
const detail = {
  payment: {
    transaction,
    feeAmount: 200,
    payerNumberMasked: "+225 ** ** ** 89",
    late: false,
    deadlineAt: "2026-12-20T10:10:00Z",
  },
  journal: [],
  payout: null,
  refund: null,
}
const page = (items: unknown[], hasMore = false) => ({ items, hasMore, limit: 20, offset: 0 })
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })
const respond = (items: unknown[], hasMore = false) =>
  api.GET.mockImplementation(async (path: string) => {
    if (path.endsWith("/summary")) return ok(summary)
    if (path.endsWith("/{id}")) return ok(detail)
    return ok(page(items, hasMore))
  })

function renderPage(url = "/") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider
        router={createMemoryRouter([{ path: "/", element: <PaymentsPage /> }], { initialEntries: [url] })}
      />
    </QueryClientProvider>,
  )
}
const lastQuery = () => api.GET.mock.calls.at(-1)?.[1]?.params.query

beforeEach(() => {
  api.GET.mockReset()
  respond([transaction])
})

it("liste les paiements et ne montre le numéro masqué qu'au détail", async () => {
  renderPage()
  const open = await screen.findByLabelText("Ouvrir le paiement de la commande CMD-1")
  expect(screen.queryByText("+225 ** ** ** 89")).not.toBeInTheDocument()
  fireEvent.click(open)
  expect(await screen.findByText("+225 ** ** ** 89")).toBeInTheDocument()
  expect(screen.getByText("Aucun reversement.")).toBeInTheDocument()
})

it("mène de la synthèse à la liste filtrée", async () => {
  respond([])
  renderPage()
  fireEvent.click(await screen.findByText(/^Reversements bloqués/))
  await waitFor(() =>
    expect(api.GET).toHaveBeenCalledWith("/admin/payments/payouts", {
      params: { query: { status: "BLOCKED", blockedReason: "REVIEW_REQUIRED", limit: 20, offset: 0 } },
    }),
  )
  expect(await screen.findByText("Aucune ligne pour ces filtres")).toBeInTheDocument()
})

it("applique les filtres de dates, jour de fin compris, puis pagine", async () => {
  respond([transaction], true)
  renderPage()
  fireEvent.change(await screen.findByLabelText("Du"), { target: { value: "2026-12-01" } })
  fireEvent.change(screen.getByLabelText("Au"), { target: { value: "2026-12-02" } })
  fireEvent.click(screen.getByText("Filtrer"))
  await waitFor(() =>
    expect(lastQuery()).toEqual({
      from: "2026-12-01T00:00:00Z",
      to: "2026-12-03T00:00:00.000Z",
      limit: 20,
      offset: 0,
    }),
  )
  fireEvent.click(await screen.findByText("Suivant"))
  await waitFor(() => expect(lastQuery()?.offset).toBe(20))
})

it("affiche un message selon le refus de l'API", async () => {
  api.GET.mockResolvedValue({ response: { ok: false, status: 403 } })
  renderPage("/?view=platformPayouts")
  // La synthèse et la liste signalent chacune leur refus.
  await waitFor(() =>
    expect(screen.getAllByText("Votre rôle ne permet pas de consulter les paiements.")).toHaveLength(2),
  )
})
