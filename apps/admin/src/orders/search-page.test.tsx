import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { SearchPage } from "./search-page"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ GET: vi.fn(), POST: vi.fn() }))
vi.mock("../api", () => ({ api: { commerce: api } }))

const summary = {
  shopId: "s1",
  shopName: "Chez Awa",
  id: "o1",
  number: "1001",
  status: "PAID",
  paymentMethod: "WAVE",
  createdAt: "2026-12-20T10:00:00Z",
  totalAmount: 10000,
  currency: "XOF",
  customerName: "Awa",
  maskedPhone: "+225 •••• 78",
}
const detail = {
  summary,
  deliveryMethod: "HOME",
  deliveryArea: "Cocody",
  lines: [{ productName: "Pagne", quantity: 2, unitPriceAmount: 5000 }],
  subtotalAmount: 10000,
  deliveryAmount: 0,
  discountAmount: 0,
  history: [{ to: "PENDING_PAYMENT", actor: "CUSTOMER", changedAt: "2026-12-20T10:00:00Z" }],
}
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <SearchPage />
    </QueryClientProvider>,
  )
}

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

beforeEach(() => {
  api.GET.mockReset()
  api.POST.mockReset()
})

it("cherche par téléphone, sans le mettre dans l'adresse, puis ouvre la commande", async () => {
  api.POST.mockResolvedValue(ok({ items: [summary] }))
  api.GET.mockResolvedValue(ok(detail))
  renderPage()
  type("Téléphone du client (numéro complet)", "0712345678")
  fireEvent.click(screen.getByRole("button", { name: "Chercher par téléphone" }))
  await waitFor(() => expect(api.POST).toHaveBeenCalledWith("/admin/orders/search", { body: { phone: "0712345678" } }))
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir la commande 1001" }))
  expect(await screen.findByRole("heading", { name: "Commande 1001" })).toBeInTheDocument()
  expect(screen.getByText("Cocody")).toBeInTheDocument()
  expect(api.GET).toHaveBeenCalledWith("/admin/orders/{shopId}/{orderId}", {
    params: { path: { shopId: "s1", orderId: "o1" } },
  })
})

it("cherche par boutique et numéro de commande", async () => {
  api.GET.mockResolvedValue(ok({ items: [{ id: "s1", slug: "chez-awa" }], total: 1, limit: 100, offset: 0 }))
  api.POST.mockResolvedValue(ok({ items: [] }))
  renderPage()
  type("Adresse de la boutique", "Chez-Awa")
  type("Numéro de commande", "1001")
  fireEvent.click(screen.getByRole("button", { name: "Chercher la commande" }))
  expect(await screen.findByText("Aucune commande trouvée sur les 90 derniers jours.")).toBeInTheDocument()
  expect(api.POST).toHaveBeenCalledWith("/admin/orders/search", { body: { shopId: "s1", number: "1001" } })
})

it("signale un numéro incomplet", async () => {
  api.POST.mockResolvedValue({ error: {}, response: { ok: false, status: 400 } })
  renderPage()
  type("Téléphone du client (numéro complet)", "0712")
  fireEvent.click(screen.getByRole("button", { name: "Chercher par téléphone" }))
  expect(await screen.findByRole("alert")).toHaveTextContent("numéro de téléphone complet")
})
