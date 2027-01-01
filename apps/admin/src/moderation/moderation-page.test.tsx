import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { AdminRole } from "../auth/role"
import { ModerationPage } from "./moderation-page"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ GET: vi.fn(), POST: vi.fn() }))
vi.mock("../api", () => ({ api: { commerce: api } }))

const report = {
  id: "r1",
  shopId: "s1",
  shopName: "Chez Awa",
  shopSlug: "chez-awa",
  productId: "p1",
  productName: "Sac cabas",
  productModeration: "ACTIVE",
  reason: "COUNTERFEIT",
  comment: "Logo copié",
  source: "CUSTOMER",
  status: "OPEN",
  createdAt: "2026-12-20T10:00:00Z",
}
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })

function renderPage({ admin = true } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AdminRole value={admin}>
        <ModerationPage />
      </AdminRole>
    </QueryClientProvider>,
  )
}

const open = async () => fireEvent.click(await screen.findByRole("button", { name: "Ouvrir" }))

beforeEach(() => {
  api.GET.mockReset()
  api.POST.mockReset()
  api.GET.mockResolvedValue(ok({ items: [report], total: 1, limit: 50, offset: 0 }))
})

it("retire le produit après confirmation, avec le motif", async () => {
  api.POST.mockResolvedValue(ok({ ...report, status: "UPHELD", productModeration: "REMOVED" }))
  renderPage()
  await open()
  expect(screen.getByText("Logo copié")).toBeInTheDocument()
  fireEvent.click(screen.getByLabelText("Retirer le produit"))
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Contrefaçon avérée" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  expect(api.POST).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  await waitFor(() =>
    expect(api.POST).toHaveBeenCalledWith("/admin/reports/{id}/decision", {
      params: { path: { id: "r1" } },
      body: { decision: "UPHOLD", reason: "Contrefaçon avérée" },
    }),
  )
  expect(await screen.findByRole("button", { name: "Rétablir" })).toBeInTheDocument()
})

it("ne propose aucune écriture au support", async () => {
  renderPage({ admin: false })
  await open()
  expect(screen.queryByRole("button", { name: "Décider" })).not.toBeInTheDocument()
  expect(screen.queryByRole("button", { name: "Effacer" })).not.toBeInTheDocument()
})

it("annonce qu'un signalement a déjà été traité", async () => {
  api.POST.mockResolvedValue({ error: { code: "report.already-decided" }, response: { ok: false, status: 409 } })
  renderPage()
  await open()
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Vu et classé" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  expect(await screen.findByText("Ce signalement a déjà été traité.")).toBeInTheDocument()
})
