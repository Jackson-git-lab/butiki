import { render, screen, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const DASHBOARD = `/shops/${SHOP_ID}/dashboard`

const sales = (orderCount: number, revenue: number) => ({ since: "2026-12-10T00:00:00Z", orderCount, revenue })

const dashboard = (extra: Record<string, unknown> = {}) => ({
  currency: "XOF",
  timeZone: "Africa/Abidjan",
  generatedAt: "2026-12-10T10:00:00Z",
  today: sales(2, 15000),
  week: sales(7, 98500),
  toHandle: { total: 3, awaitingCashOnDelivery: 1, paid: 1, preparing: 1 },
  lowStock: {
    total: 2,
    items: [
      { id: "p1", name: "Sandales", stockQuantity: 0, threshold: 5 },
      { id: "p2", name: "Sac", stockQuantity: 2, threshold: 5 },
    ],
  },
  ...extra,
})

const order = {
  id: "0193a8f2-7c1e-7d4a-9b1c-dddddddddddd",
  number: "BK-1042",
  status: "PAID",
  paymentMethod: "CASH_ON_DELIVERY",
  createdAt: "2026-12-10T09:30:00Z",
  customerName: "Awa Traoré",
  customerPhone: "+2250712345678",
  itemCount: 3,
  totalAmount: 25000,
  currency: "XOF",
}

const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: 1 })

type Handler = () => Response | Promise<Response>

function fakeApi(responses: Record<string, Handler>) {
  const handlers: Record<string, Handler> = {
    "/me": () => Response.json({ accountId: "a", roles: ["SHOP_OWNER"], shopId: SHOP_ID }),
    [`/shops/${SHOP_ID}`]: () =>
      Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", country: "CI", currency: "XOF" }),
    [`/shops/${SHOP_ID}/orders`]: () => Response.json(page([order])),
    [DASHBOARD]: () => Response.json(dashboard()),
    ...responses,
  }
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const handler = handlers[new URL(request.url).pathname.replace(/^\/api/, "")]
      return handler ? handler() : new Response(null, { status: 204 })
    }),
  )
}

const open = () => render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/"] })} />)
/** Les montants sont écrits avec des espaces insécables : on les compare avec des espaces simples. */
const text = (element: Element) => element.textContent!.replace(/\s+/g, " ")

afterEach(() => vi.unstubAllGlobals())

describe("accueil", () => {
  it("affiche les ventes, les commandes à traiter, le stock bas et les dernières commandes", async () => {
    fakeApi({})
    open()

    const metrics = await screen.findByRole("region", { name: "Ventes" })
    expect(text(metrics)).toContain("15 000 FCFA")
    expect(text(metrics)).toContain("98 500 FCFA")
    expect(screen.getByRole("link", { name: /3 commandes à traiter/ })).toHaveAttribute(
      "href",
      "/commandes?vue=TO_HANDLE",
    )
    const stock = screen.getByRole("link", { name: /2 produits en stock bas/ })
    expect(text(stock)).toContain("Sandales : épuisé, Sac : 2 restants")
    const recent = screen.getByRole("list", { name: "Dernières commandes" })
    expect(within(recent).getByText("n° BK-1042")).toBeInTheDocument()
    expect(screen.getByRole("navigation", { name: "Raccourcis" })).toBeInTheDocument()
    // Rien n'est inventé : ni abonnement ni paiement échoué tant que l'API ne les donne pas.
    expect(screen.queryByText(/abonnement|échoué/i)).not.toBeInTheDocument()
  })

  it("n'affiche pas d'alerte de stock quand tout va bien", async () => {
    fakeApi({
      [DASHBOARD]: () =>
        Response.json(
          dashboard({
            toHandle: { total: 0, awaitingCashOnDelivery: 0, paid: 0, preparing: 0 },
            lowStock: { total: 0, items: [] },
          }),
        ),
      [`/shops/${SHOP_ID}/orders`]: () => Response.json(page([])),
    })
    open()

    expect(await screen.findByRole("link", { name: /Aucune commande à traiter/ })).toBeInTheDocument()
    expect(screen.queryByText(/stock bas/)).not.toBeInTheDocument()
    expect(screen.getByText(/apparaîtront ici/)).toBeInTheDocument()
  })

  it("montre des squelettes puis une carte d'erreur avec « réessayer »", async () => {
    let calls = 0
    // La première réponse attend : sans cela, l'erreur peut remplacer le squelette avant qu'on l'ait vu.
    let fail = () => {}
    const failure = new Promise<Response>((resolve) => {
      fail = () => resolve(Response.json({ status: 500 }, { status: 500 }))
    })
    fakeApi({ [DASHBOARD]: () => (++calls === 1 ? failure : Response.json(dashboard())) })
    open()
    expect(await screen.findByRole("status", { name: "Chargement de l’accueil…" })).toBeInTheDocument()
    fail()

    const alert = await screen.findByRole("alert")
    expect(alert).toHaveTextContent("Données indisponibles")
    await userEvent.click(within(alert).getByRole("button", { name: "Réessayer" }))

    expect(await screen.findByRole("region", { name: "Ventes" })).toBeInTheDocument()
  })

  it("invite à créer la boutique quand le compte n'en a pas", async () => {
    fakeApi({ "/me": () => Response.json({ accountId: "a", roles: ["CUSTOMER"] }) })
    open()

    expect(await screen.findByRole("link", { name: "Créer ma boutique" })).toBeInTheDocument()
  })
})
