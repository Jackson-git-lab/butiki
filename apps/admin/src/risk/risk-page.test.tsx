import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { RiskPage } from "./risk-page"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ GET: vi.fn(), POST: vi.fn() }))
vi.mock("../api", () => ({ api: { payments: api } }))

const summary = {
  id: "c1",
  shopId: "s1",
  subjectType: "ORDER",
  subjectId: "o1",
  score: 85,
  level: "REVIEW",
  status: "OPEN",
  shadow: true,
  createdAt: "2026-12-20T10:00:00Z",
  updatedAt: "2026-12-20T10:00:00Z",
}
const detail = {
  summary,
  signals: [
    {
      rule: "AMOUNT_MISMATCH",
      points: 80,
      details: { paidAmount: 9000, expectedAmount: 10411 },
      triggeredAt: "2026-12-20T10:00:00Z",
    },
  ],
  decisions: [],
}
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <RiskPage />
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  api.GET.mockReset()
  api.POST.mockReset()
  api.GET.mockImplementation(async (path: string) => ok(path === "/admin/risk/cases" ? [summary] : detail))
})

it("liste les dossiers et montre règles et compteurs au détail", async () => {
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir" }))
  expect(await screen.findByText("Montant payé différent du montant attendu")).toBeInTheDocument()
  expect(screen.getByText("paidAmount")).toBeInTheDocument()
  expect(screen.getByText("9000")).toBeInTheDocument()
  expect(screen.getByText("Dossier ouvert en mode observation.")).toBeInTheDocument()
})

it("demande une confirmation avant de décider", async () => {
  api.POST.mockResolvedValue(ok({ ...detail, summary: { ...summary, status: "FALSE_POSITIVE" } }))
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir" }))
  fireEvent.change(await screen.findByLabelText("Motif"), { target: { value: "Client connu" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  expect(api.POST).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  await waitFor(() =>
    expect(api.POST).toHaveBeenCalledWith("/admin/risk/cases/{id}/decision", {
      params: { path: { id: "c1" } },
      body: { decision: "FALSE_POSITIVE", reason: "Client connu" },
    }),
  )
})

it("annonce par une alerte qu'il faut se réauthentifier", async () => {
  api.POST.mockResolvedValue({
    error: { code: "auth.reauthentication-required" },
    response: { ok: false, status: 403 },
  })
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir" }))
  fireEvent.change(await screen.findByLabelText("Motif"), { target: { value: "Fraude avérée" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  expect(await screen.findByText(/Confirmez à nouveau votre identité/)).toBeInTheDocument()
})
