import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor, within } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { AdminRole } from "../auth/role"
import { PlansPage } from "./plans-page"
import { earliestDate, toMinor } from "./price-input"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ GET: vi.fn(), POST: vi.fn(), PUT: vi.fn() }))
vi.mock("../api", () => ({ api: { commerce: api } }))

const plan = {
  code: "PRO",
  name: "Pro",
  active: false,
  maxProducts: 1000,
  maxStaff: 3,
  periodMonths: 1,
  features: ["TEAM"],
  prices: [{ currency: "XOF", amount: 15000, validFrom: "2026-01-01T00:00:00Z", upcoming: false }],
}
const list = { plans: [plan], currencies: [{ code: "XOF", exponent: 0 }], trialDays: 14, noticeDays: 30 }
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })
const refusal = (status: number, code: string) => ({ error: { code }, response: { ok: false, status } })

function renderPage({ admin = true } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AdminRole value={admin}>
        <PlansPage />
      </AdminRole>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  api.GET.mockReset()
  api.POST.mockReset()
  api.PUT.mockReset()
  api.GET.mockResolvedValue(ok(list))
})

it("montre au support les offres sans aucune action", async () => {
  renderPage({ admin: false })
  expect(await screen.findByRole("heading", { name: "Pro" })).toBeInTheDocument()
  expect(screen.getByText("Non proposée")).toBeInTheDocument()
  expect(screen.getByText("En vigueur")).toBeInTheDocument()
  expect(screen.queryByRole("button")).not.toBeInTheDocument()
})

it("annonce un prix après confirmation", async () => {
  api.POST.mockResolvedValue(
    ok({
      ...plan,
      prices: [...plan.prices, { currency: "XOF", amount: 16000, validFrom: "2099-01-01T00:00:00Z", upcoming: true }],
    }),
  )
  renderPage()
  const form = within(await screen.findByRole("form", { name: "Nouveau prix de l’offre Pro" }))
  const date = earliestDate(30, false)
  fireEvent.change(form.getByLabelText("Montant"), { target: { value: "16000" } })
  fireEvent.change(form.getByLabelText("Motif"), { target: { value: "Nouveau tarif" } })
  expect(form.getByRole("button", { name: "Annoncer le prix" })).toBeDisabled()
  fireEvent.change(form.getByLabelText("À partir du"), { target: { value: date } })
  fireEvent.click(form.getByRole("button", { name: "Annoncer le prix" }))
  expect(api.POST).not.toHaveBeenCalled()
  fireEvent.click(form.getByRole("button", { name: /^Confirmer\s: ce prix ne se supprime pas$/ }))

  await waitFor(() =>
    expect(api.POST).toHaveBeenCalledWith("/admin/plans/{code}/prices", {
      params: { path: { code: "PRO" } },
      body: { currency: "XOF", amount: 16000, validFrom: `${date}T00:00:00Z`, reason: "Nouveau tarif" },
    }),
  )
  expect(await screen.findByText("À venir")).toBeInTheDocument()
})

it("explique le refus de proposer une offre sans prix", async () => {
  api.PUT.mockResolvedValue(refusal(409, "plans.no-price"))
  renderPage()
  const form = within(await screen.findByRole("form", { name: "Vente de l’offre Pro" }))
  fireEvent.change(form.getByLabelText("Motif"), { target: { value: "Ouverture" } })
  fireEvent.click(form.getByRole("button", { name: "Proposer l’offre" }))
  fireEvent.click(form.getByRole("button", { name: "Confirmer la mise en vente" }))

  expect(await screen.findByRole("alert")).toHaveTextContent("Une offre sans prix en vigueur")
  expect(api.PUT).toHaveBeenCalledWith("/admin/plans/{code}/availability", {
    params: { path: { code: "PRO" } },
    body: { active: true, reason: "Ouverture" },
  })
})

it("convertit les montants saisis et calcule la première date possible", () => {
  expect(toMinor("15 000", 0)).toBe(15000)
  expect(toMinor("12,5", 2)).toBe(1250)
  expect(toMinor("12,5", 0)).toBeNull()
  expect(toMinor("0", 0)).toBeNull()
  expect(toMinor("abc", 2)).toBeNull()
  const now = Date.parse("2026-12-17T08:00:00Z")
  expect(earliestDate(30, false, now)).toBe("2027-01-17")
  expect(earliestDate(30, true, now)).toBe("2026-12-18")
})

it("écrit « sans limite » plutôt que le plafond d'une offre illimitée", async () => {
  api.GET.mockResolvedValue(ok({ ...list, plans: [{ ...list.plans[0], maxProducts: 1_000_000 }] }))
  renderPage({ admin: false })

  expect(await screen.findByText("Produits : sans limite")).toBeInTheDocument()
})
