import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { AdminRole } from "../auth/role"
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
  wouldHold: false,
  holdUntil: null,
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
  shopHoldUntil: null,
}
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })

function renderPage({ admin = true } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AdminRole value={admin}>
        <RiskPage />
      </AdminRole>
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
  expect(screen.getByText("Commande · score 85")).toBeInTheDocument()
  expect(screen.getByText("(80 pts)")).toBeInTheDocument()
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

const held = {
  ...detail,
  summary: { ...summary, status: "CONFIRMED", holdUntil: "2027-01-02T10:00:00Z" },
  shopHoldUntil: "2027-01-02T10:00:00Z",
}

async function openCase(data: unknown) {
  api.GET.mockImplementation(async (path: string) => ok(path === "/admin/risk/cases" ? [summary] : data))
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir" }))
  await screen.findByText("Retenue des reversements")
}

const giveHoldReason = () =>
  fireEvent.change(screen.getByLabelText("Motif de la levée ou de la prolongation"), {
    target: { value: "Commerçant vérifié" },
  })

it("ne propose ni levée ni prolongation sans retenue en cours", async () => {
  await openCase({ ...detail, summary: { ...summary, wouldHold: true } })
  expect(screen.getByText("Aucune retenue en cours sur cette boutique.")).toBeInTheDocument()
  expect(screen.getByText("En observation : ce dossier aurait retenu les reversements.")).toBeInTheDocument()
  expect(screen.getByText("Trancher un dossier ne retient ni ne libère aucun reversement.")).toBeInTheDocument()
  expect(screen.queryByRole("button", { name: "Lever" })).not.toBeInTheDocument()
  expect(screen.queryByRole("button", { name: "Prolonger" })).not.toBeInTheDocument()
})

it("lève la retenue d'un dossier déjà tranché après confirmation", async () => {
  api.POST.mockResolvedValue(ok({ ...held, shopHoldUntil: null }))
  await openCase(held)
  giveHoldReason()
  fireEvent.click(screen.getByRole("button", { name: "Lever" }))
  expect(api.POST).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  expect(await screen.findByText("Aucune retenue en cours sur cette boutique.")).toBeInTheDocument()
  expect(api.POST).toHaveBeenCalledWith("/admin/risk/cases/{id}/decision", {
    params: { path: { id: "c1" } },
    body: { decision: "RELEASE_HOLD", reason: "Commerçant vérifié" },
  })
})

it("prolonge la retenue d'au plus 7 jours, après confirmation", async () => {
  api.POST.mockResolvedValue(ok(held))
  await openCase(held)
  giveHoldReason()
  const hours = screen.getByLabelText(/Prolongation en heures/)
  fireEvent.change(hours, { target: { value: "169" } })
  expect(screen.getByRole("button", { name: "Prolonger" })).toBeDisabled()
  fireEvent.change(hours, { target: { value: "72" } })
  fireEvent.click(screen.getByRole("button", { name: "Prolonger" }))
  expect(screen.getByText("Prolonger la retenue de 72 heures ?")).toBeInTheDocument()
  expect(api.POST).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  await waitFor(() =>
    expect(api.POST).toHaveBeenCalledWith("/admin/risk/cases/{id}/decision", {
      params: { path: { id: "c1" } },
      body: { decision: "EXTEND_HOLD", reason: "Commerçant vérifié", extendHours: 72 },
    }),
  )
})

it.each([
  ["risk.no-hold", 409, /Aucune retenue en cours : elle a déjà été levée/],
  ["risk.invalid-extension", 400, /La durée de prolongation n’est pas acceptée/],
])("affiche le refus %s", async (code, status, message) => {
  api.POST.mockResolvedValue({ error: { code }, response: { ok: false, status } })
  await openCase(held)
  giveHoldReason()
  fireEvent.click(screen.getByRole("button", { name: "Prolonger" }))
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  expect(await screen.findByText(message)).toBeInTheDocument()
})

it("nomme les actions de retenue dans l'historique", async () => {
  const entry = (action: string) => ({
    id: action,
    actorId: "a1",
    action,
    reason: "Motif",
    createdAt: "2026-12-20T10:00:00Z",
  })
  await openCase({ ...detail, decisions: ["HOLD_PLACED", "HOLD_RELEASED", "HOLD_EXTENDED"].map(entry) })
  expect(screen.getByText("Retenue posée")).toBeInTheDocument()
  expect(screen.getByText("Retenue levée")).toBeInTheDocument()
  expect(screen.getByText("Retenue prolongée")).toBeInTheDocument()
})

it("ne propose au support ni note, ni décision, ni levée de retenue", async () => {
  api.GET.mockImplementation(async (path: string) => ok(path === "/admin/risk/cases" ? [summary] : held))
  renderPage({ admin: false })
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir" }))
  await screen.findByText("Retenue des reversements")
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument()
  expect(screen.queryByRole("button", { name: "Lever" })).not.toBeInTheDocument()
})
