import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { AdminRole } from "../auth/role"
import { VerificationsPage } from "./verifications-page"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const commerce = vi.hoisted(() => ({ GET: vi.fn(), POST: vi.fn() }))
const payments = vi.hoisted(() => ({ GET: vi.fn() }))
vi.mock("../api", () => ({ api: { commerce, payments } }))

const entry = {
  shopId: "s1",
  slug: "chez-awa",
  name: "Chez Awa",
  country: "CI",
  state: "NAME_TO_REVIEW",
  sellerName: "Awa Traoré",
  verifiedAt: "2026-12-01T10:00:00Z",
  changedAt: "2026-12-02T10:00:00Z",
}
const account = { shopId: "s2", country: "SN", status: "KYC_FAILED", updatedAt: "2026-12-03T10:00:00Z" }
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })

function renderPage({ admin = true } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AdminRole value={admin}>
        <VerificationsPage />
      </AdminRole>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  commerce.GET.mockReset()
  commerce.POST.mockReset()
  payments.GET.mockReset()
  commerce.GET.mockResolvedValue(ok({ items: [entry], total: 1, limit: 20, offset: 0 }))
  payments.GET.mockResolvedValue(ok({ items: [account], hasMore: false, limit: 20, offset: 0 }))
})

it("confirme le nom examiné avec un motif", async () => {
  commerce.POST.mockResolvedValue(ok({ state: "VERIFIED", identityVerified: true }))
  renderPage()

  fireEvent.click(await screen.findByRole("button", { name: "Confirmer le nom Chez Awa" }))
  const save = screen.getByRole("button", { name: "Enregistrer la décision" })
  expect(save).toBeDisabled()
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Nom concordant" } })
  fireEvent.click(save)

  await waitFor(() =>
    expect(commerce.POST).toHaveBeenCalledWith("/admin/shops/{id}/verification/decision", {
      params: { path: { id: "s1" } },
      body: { decision: "CONFIRM_NAME", reason: "Nom concordant", sellerName: "Awa Traoré" },
    }),
  )
  await waitFor(() => expect(screen.queryByLabelText("Motif")).not.toBeInTheDocument())
})

it("explique qu'une décision dépassée est refusée", async () => {
  commerce.POST.mockResolvedValue({
    error: { code: "shop.verification-not-allowed" },
    response: { ok: false, status: 409 },
  })
  renderPage()

  fireEvent.click(await screen.findByRole("button", { name: "Retirer le badge Chez Awa" }))
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Signalement" } })
  fireEvent.click(screen.getByRole("button", { name: "Enregistrer la décision" }))

  expect(await screen.findByText(/La vérification a changé entre-temps/)).toBeInTheDocument()
})

it("laisse le support consulter, comptes refusés compris, sans décider", async () => {
  renderPage({ admin: false })

  expect(await screen.findByText("s2")).toBeInTheDocument()
  expect(await screen.findByText("Chez Awa")).toBeInTheDocument()
  expect(screen.queryByRole("button", { name: /Retirer le badge/ })).not.toBeInTheDocument()
  expect(payments.GET).toHaveBeenCalledWith("/admin/payments/accounts", {
    params: { query: { status: "KYC_FAILED", limit: 20, offset: 0 } },
  })
})
