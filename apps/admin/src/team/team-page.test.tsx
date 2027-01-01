import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { AdminRole } from "../auth/role"
import { TeamPage } from "./team-page"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ POST: vi.fn(), PUT: vi.fn() }))
vi.mock("../api", () => ({ api: { identity: api } }))

const account = { id: "compte-2", email: "awa@example.com", status: "ACTIVE" }
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })
const refusal = (status: number, code: string) => ({ error: { code }, response: { ok: false, status } })

function renderPage({ admin = true } = {}) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <AdminRole value={admin}>
        <TeamPage />
      </AdminRole>
    </QueryClientProvider>,
  )
}

async function search() {
  fireEvent.change(screen.getByLabelText("Adresse e-mail exacte"), { target: { value: "awa@example.com" } })
  fireEvent.click(screen.getByRole("button", { name: "Chercher" }))
}

beforeEach(() => {
  api.POST.mockReset().mockResolvedValue(ok({ items: [account] }))
  api.PUT.mockReset()
})

it("ne propose rien au support", () => {
  renderPage({ admin: false })
  expect(screen.queryByRole("button")).not.toBeInTheDocument()
})

it("donne un rôle avec un motif, après confirmation", async () => {
  api.PUT.mockResolvedValue(ok({ accountId: "compte-2", role: "SUPPORT", changed: true }))
  renderPage()
  await search()
  expect(await screen.findByRole("heading", { name: "awa@example.com" })).toBeInTheDocument()
  expect(api.POST).toHaveBeenCalledWith("/admin/accounts/search", { body: { email: "awa@example.com" } })

  fireEvent.change(screen.getByLabelText("Nouveau rôle"), { target: { value: "SUPPORT" } })
  expect(screen.getByRole("button", { name: "Changer le rôle" })).toBeDisabled()
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Arrivée dans l’équipe" } })
  fireEvent.click(screen.getByRole("button", { name: "Changer le rôle" }))
  expect(api.PUT).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole("button", { name: "Confirmer le changement" }))

  await waitFor(() =>
    expect(api.PUT).toHaveBeenCalledWith("/admin/accounts/{id}/platform-role", {
      params: { path: { id: "compte-2" } },
      body: { role: "SUPPORT", reason: "Arrivée dans l’équipe" },
    }),
  )
  await waitFor(() => expect(screen.getByRole("button", { name: "Changer le rôle" })).toBeDisabled())
})

it("dit qu'aucun compte n'a cette adresse, et explique un refus", async () => {
  api.POST.mockResolvedValueOnce(ok({ items: [] }))
  renderPage()
  await search()
  expect(await screen.findByText("Aucun compte à cette adresse.")).toBeInTheDocument()

  api.POST.mockResolvedValueOnce(refusal(429, "admin.search-limit"))
  await search()
  expect(await screen.findByText("Trop de recherches. Réessayez dans une heure.")).toBeInTheDocument()
})
