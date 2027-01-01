import { QueryClient, QueryClientProvider } from "@tanstack/react-query"
import { configure, fireEvent, render, screen, waitFor } from "@testing-library/react"
import { beforeEach, expect, it, vi } from "vitest"
import { AdminRole } from "../auth/role"
import { ShopsPage } from "./shops-page"

// Machine chargée : le premier rendu peut dépasser la seconde par défaut.
configure({ asyncUtilTimeout: 10_000 })

const api = vi.hoisted(() => ({ GET: vi.fn(), POST: vi.fn() }))
vi.mock("../api", () => ({ api: { commerce: api } }))

const summary = {
  id: "s1",
  slug: "chez-awa",
  name: "Chez Awa",
  country: "CI",
  status: "PUBLISHED",
  paused: false,
  moderation: "ACTIVE",
  createdAt: "2026-12-01T10:00:00Z",
}
const detail = { summary, category: "FOOD", template: "GROCERY", ownerAccountId: "o1", history: [] }
const ok = (data: unknown) => ({ data, response: { ok: true, status: 200 } })

function renderPage({ admin = true } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AdminRole value={admin}>
        <ShopsPage />
      </AdminRole>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  api.GET.mockReset()
  api.POST.mockReset()
  api.GET.mockImplementation(async (path: string) =>
    ok(path === "/admin/shops" ? { items: [summary], total: 41, limit: 20, offset: 0 } : detail),
  )
})

it("liste les boutiques, avec la pagination et les filtres", async () => {
  renderPage()
  expect(await screen.findByText("Chez Awa")).toBeInTheDocument()
  expect(screen.getByText("1 à 1 sur 41")).toBeInTheDocument()

  fireEvent.click(screen.getByRole("button", { name: "Suivant" }))
  await waitFor(() =>
    expect(api.GET).toHaveBeenLastCalledWith("/admin/shops", {
      params: { query: { limit: 20, offset: 20 } },
    }),
  )
  fireEvent.change(screen.getByLabelText("Modération"), { target: { value: "SUSPENDED" } })
  await waitFor(() =>
    expect(api.GET).toHaveBeenLastCalledWith("/admin/shops", {
      params: { query: { moderationStatus: "SUSPENDED", limit: 20, offset: 0 } },
    }),
  )
  fireEvent.change(screen.getByLabelText("Rechercher par nom ou adresse"), { target: { value: "awa" } })
  fireEvent.click(screen.getByRole("button", { name: "Rechercher" }))
  await waitFor(() =>
    expect(api.GET).toHaveBeenLastCalledWith("/admin/shops", {
      params: { query: { q: "awa", moderationStatus: "SUSPENDED", limit: 20, offset: 0 } },
    }),
  )
})

it("annonce une liste vide", async () => {
  api.GET.mockResolvedValue(ok({ items: [], total: 0, limit: 20, offset: 0 }))
  renderPage()
  expect(await screen.findByText("Aucune boutique pour ces filtres")).toBeInTheDocument()
})

it("demande une confirmation en deux temps avant de suspendre", async () => {
  api.POST.mockResolvedValue(
    ok({
      ...detail,
      summary: { ...summary, moderation: "SUSPENDED" },
      history: [
        {
          id: "h1",
          action: "SUSPEND",
          previousStatus: "ACTIVE",
          newStatus: "SUSPENDED",
          reason: "Produits interdits",
          actorAccountId: "a1",
          createdAt: "2026-12-22T10:00:00Z",
        },
      ],
    }),
  )
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir Chez Awa" }))
  fireEvent.click(await screen.findByLabelText("Suspendre"))
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Produits interdits" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  expect(api.POST).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  await waitFor(() =>
    expect(api.POST).toHaveBeenCalledWith("/admin/shops/{id}/moderation", {
      params: { path: { id: "s1" } },
      body: { action: "SUSPEND", reason: "Produits interdits" },
    }),
  )
  expect(await screen.findByText(/Produits interdits/)).toBeInTheDocument()
  expect(screen.getByLabelText("Réactiver")).toBeInTheDocument()
})

it("permet d'annuler à la confirmation", async () => {
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir Chez Awa" }))
  fireEvent.click(await screen.findByLabelText("Bannir"))
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Fraude avérée" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  fireEvent.click(screen.getByRole("button", { name: "Annuler" }))
  expect(screen.getByRole("button", { name: "Décider" })).toBeInTheDocument()
  expect(api.POST).not.toHaveBeenCalled()
})

it("annonce par une alerte qu'il faut se réauthentifier", async () => {
  api.POST.mockResolvedValue({
    error: { code: "auth.reauthentication-required" },
    response: { ok: false, status: 403 },
  })
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir Chez Awa" }))
  fireEvent.click(await screen.findByLabelText("Suspendre"))
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Fraude avérée" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  expect(await screen.findByText(/Confirmez à nouveau votre identité/)).toBeInTheDocument()
})

it("refuse sans rôle ADMIN avec un message clair", async () => {
  api.POST.mockResolvedValue({ error: { code: "auth.forbidden" }, response: { ok: false, status: 403 } })
  renderPage()
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir Chez Awa" }))
  fireEvent.click(await screen.findByLabelText("Suspendre"))
  fireEvent.change(screen.getByLabelText("Motif"), { target: { value: "Fraude avérée" } })
  fireEvent.click(screen.getByRole("button", { name: "Décider" }))
  fireEvent.click(screen.getByRole("button", { name: "Confirmer" }))
  expect(await screen.findByText("Votre rôle ne permet pas cette action.")).toBeInTheDocument()
})

it("montre au support les contacts et les dernières commandes, sans aucune décision", async () => {
  api.GET.mockImplementation(async (path: string) =>
    ok(
      path === "/admin/shops"
        ? { items: [summary], total: 1, limit: 20, offset: 0 }
        : {
            ...detail,
            contacts: { sellerName: "Awa Koné", address: "Cocody", email: "awa@example.com", phone: "+2250700000000" },
          },
    ),
  )
  api.POST.mockResolvedValue(ok({ items: [] }))
  renderPage({ admin: false })
  fireEvent.click(await screen.findByRole("button", { name: "Ouvrir Chez Awa" }))
  expect(await screen.findByText(/awa@example\.com/)).toBeInTheDocument()
  expect(screen.queryByLabelText("Suspendre")).not.toBeInTheDocument()
  fireEvent.click(screen.getByRole("button", { name: "Voir les dernières commandes" }))
  expect(await screen.findByText("Aucune commande trouvée sur les 90 derniers jours.")).toBeInTheDocument()
  expect(api.POST).toHaveBeenCalledWith("/admin/orders/search", { body: { shopId: "s1" } })
})
