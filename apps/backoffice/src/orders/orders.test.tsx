import { fireEvent, render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { matchesSearch, whatsappUrl } from "./orders-api"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const ORDER_ID = "0193a8f2-7c1e-7d4a-9b1c-dddddddddddd"

const summary = (extra: Record<string, unknown> = {}) => ({
  id: ORDER_ID,
  number: "BK-1042",
  status: "PAID",
  paymentMethod: "WAVE",
  createdAt: "2026-12-10T09:30:00Z",
  customerName: "Awa Traoré",
  customerPhone: "+2250712345678",
  itemCount: 3,
  totalAmount: 25000,
  currency: "XOF",
  ...extra,
})
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: 1 })
const detail = (extra: Record<string, unknown> = {}) => ({
  id: ORDER_ID,
  number: "BK-1042",
  status: "PAID",
  paymentMethod: "WAVE",
  createdAt: "2026-12-10T09:30:00Z",
  customer: { name: "Awa Traoré", phone: "+2250712345678" },
  delivery: { method: "HOME", area: "Koumassi", landmark: "Près de la pharmacie", feeAmount: 1500, free: false },
  lines: [
    { productId: "p1", name: "Robe wax", variantLabel: "M", quantity: 2, unitPriceAmount: 10000, totalAmount: 20000 },
    { productId: "p2", name: "Pagne", quantity: 1, unitPriceAmount: 3500, totalAmount: 3500 },
  ],
  subtotalAmount: 23500,
  deliveryAmount: 1500,
  totalAmount: 25000,
  currency: "XOF",
  history: [
    { to: "PENDING_PAYMENT", actor: "CUSTOMER", changedAt: "2026-12-10T09:30:00Z" },
    { from: "PENDING_PAYMENT", to: "PAID", actor: "SYSTEM", changedAt: "2026-12-10T09:31:00Z" },
  ],
  nextStatuses: ["PREPARING"],
  ...extra,
})

type Handler = (request: Request) => Response | Promise<Response>

function fakeApi(handlers: Record<string, Handler>) {
  const requests: Request[] = []
  const keyOf = (r: Request) => `${r.method} ${new URL(r.url).pathname.replace(/^\/api/, "")}`
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      requests.push(request.clone())
      if (keyOf(request) === "GET /auth/csrf") {
        document.cookie = "XSRF-TOKEN=jeton-csrf; path=/"
        return new Response(null, { status: 204 })
      }
      const handler = handlers[keyOf(request)]
      return handler ? handler(request) : Response.json({ status: 401, code: "auth.required" }, { status: 401 })
    }),
  )
  return {
    all: (key: string) => requests.filter((r) => keyOf(r) === key),
    find: (key: string) => requests.find((r) => keyOf(r) === key),
  }
}

const base = {
  "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID }),
  [`GET /shops/${SHOP_ID}`]: () =>
    Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT", country: "CI", currency: "XOF" }),
  [`GET /shops/${SHOP_ID}/legal`]: () =>
    Response.json({ sellerName: "Awa", address: "Cocody", email: "a@b.ci", phone: "+2250700000000" }),
}

const user = userEvent.setup({ delay: null })
const open = (path: string) =>
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
const ordersKey = `GET /shops/${SHOP_ID}/orders`
const orderKey = `GET /shops/${SHOP_ID}/orders/${ORDER_ID}`
const statusKey = `POST /shops/${SHOP_ID}/orders/${ORDER_ID}/status`
const refundKey = `POST /shops/${SHOP_ID}/orders/${ORDER_ID}/refund`
const refundsKey = `GET /shops/${SHOP_ID}/refunds`

afterEach(() => vi.unstubAllGlobals())

describe("liste des commandes", () => {
  it("affiche les commandes, filtre par onglet et recherche", async () => {
    const api = fakeApi({
      ...base,
      [ordersKey]: (r) => {
        const status = new URL(r.url).searchParams.get("status")
        if (status === "SHIPPED")
          return Response.json(
            page([summary({ id: "x2", number: "BK-2000", status: "SHIPPED", customerName: "Koffi" })]),
          )
        return Response.json(
          page([
            summary(),
            summary({ id: "x3", number: "BK-1043", customerName: "Moussa", customerPhone: "+2250101010101" }),
          ]),
        )
      },
    })
    open("/commandes")

    expect((await screen.findAllByText("n° BK-1042")).length).toBeGreaterThan(0)
    expect(screen.getAllByText(/25.000/).length).toBeGreaterThan(0)
    expect(screen.getByRole("tablist", { name: "Afficher les commandes" })).toBeInTheDocument()
    expect(screen.getByRole("tab", { name: "Toutes", selected: true })).toBeInTheDocument()

    await user.type(screen.getByRole("searchbox", { name: "Rechercher une commande" }), "moussa")
    await waitFor(() => expect(screen.queryAllByText("n° BK-1042")).toHaveLength(0))
    expect(screen.getAllByText("n° BK-1043").length).toBeGreaterThan(0)
    await user.clear(screen.getByRole("searchbox"))

    await user.click(screen.getByRole("tab", { name: "Expédiées" }))
    expect((await screen.findAllByText("n° BK-2000")).length).toBeGreaterThan(0)
    expect(screen.getByRole("tab", { name: "Expédiées", selected: true })).toBeInTheDocument()
    expect(api.all(ordersKey).some((r) => new URL(r.url).searchParams.get("status") === "SHIPPED")).toBe(true)
  })

  it("onglet à traiter : paiement à la livraison seulement pour les commandes en attente", async () => {
    fakeApi({
      ...base,
      [ordersKey]: (r) => {
        const status = new URL(r.url).searchParams.get("status")
        if (status === "PENDING_PAYMENT")
          return Response.json(
            page([
              summary({ id: "w", number: "BK-3001", status: "PENDING_PAYMENT" }),
              summary({ id: "c", number: "BK-3002", status: "PENDING_PAYMENT", paymentMethod: "CASH_ON_DELIVERY" }),
            ]),
          )
        return Response.json(page([]))
      },
    })
    open("/commandes")
    await user.click(await screen.findByRole("tab", { name: "À traiter" }))
    expect((await screen.findAllByText("n° BK-3002")).length).toBeGreaterThan(0)
    expect(screen.queryAllByText("n° BK-3001")).toHaveLength(0)
  })

  it("montre l'état vide et l'état d'erreur avec un bouton pour réessayer", async () => {
    let fail = true
    fakeApi({
      ...base,
      [ordersKey]: () => (fail ? Response.json({ code: "x" }, { status: 503 }) : Response.json(page([]))),
    })
    open("/commandes")
    expect(await screen.findByRole("alert")).toHaveTextContent("Le serveur ne répond pas")
    fail = false
    await user.click(screen.getByRole("button", { name: "Réessayer" }))
    expect(await screen.findByText("Pas encore de commande")).toBeInTheDocument()
  })

  it("signale l'absence de réseau", async () => {
    fakeApi({
      ...base,
      [ordersKey]: () => {
        throw new TypeError("Failed to fetch")
      },
    })
    open("/commandes")
    expect(await screen.findByRole("alert")).toHaveTextContent("hors connexion")
  })
})

describe("détail d'une commande", () => {
  it("affiche la commande, le contact WhatsApp et le lien vers le bon", async () => {
    fakeApi({ ...base, [orderKey]: () => Response.json(detail()) })
    open(`/commandes/${ORDER_ID}`)

    expect(await screen.findByRole("heading", { name: "n° BK-1042" })).toBeInTheDocument()
    expect(screen.getByText("Robe wax")).toBeInTheDocument()
    expect(screen.getByText("Repère : Près de la pharmacie")).toBeInTheDocument()
    expect(screen.getByText("En attente de paiement vers Payée")).toBeInTheDocument()
    const wa = screen.getByRole("link", { name: "Écrire sur WhatsApp à Awa Traoré" })
    expect(wa.getAttribute("href")).toMatch(/^https:\/\/wa\.me\/2250712345678\?text=/)
    expect(screen.getByRole("link", { name: "Bon de livraison" })).toHaveAttribute("href", `/commandes/${ORDER_ID}/bon`)
  })

  it("bloque le numéro après confirmation puis le débloque", async () => {
    const blocksKey = `POST /shops/${SHOP_ID}/blocked-phones`
    const unblockKey = `DELETE /shops/${SHOP_ID}/blocked-phones/b1`
    const api = fakeApi({
      ...base,
      [orderKey]: () => Response.json(detail()),
      [blocksKey]: () =>
        Response.json({ id: "b1", phone: "+2250712345678", createdAt: "2026-12-30T10:00:00Z" }, { status: 201 }),
      [unblockKey]: () => new Response(null, { status: 204 }),
    })
    open(`/commandes/${ORDER_ID}`)

    await user.click(await screen.findByRole("button", { name: "Bloquer ce numéro" }))
    expect(api.find(blocksKey)).toBeUndefined()
    await user.click(screen.getByRole("button", { name: "Bloquer" }))

    expect(await screen.findByText("Les nouvelles commandes de ce numéro sont refusées.")).toBeInTheDocument()
    expect(await api.find(blocksKey)!.json()).toEqual({ phone: "+2250712345678" })
    await user.click(screen.getByRole("button", { name: "Débloquer" }))
    expect(await screen.findByRole("button", { name: "Bloquer ce numéro" })).toBeInTheDocument()
  })

  it("ne propose que les actions de nextStatuses et change le statut", async () => {
    const api = fakeApi({
      ...base,
      [orderKey]: () => Response.json(detail()),
      [statusKey]: () => Response.json(detail({ status: "PREPARING", nextStatuses: ["SHIPPED"] })),
    })
    open(`/commandes/${ORDER_ID}`)

    await screen.findByRole("heading", { name: "n° BK-1042" })
    expect(screen.queryByRole("button", { name: "Marquer comme expédiée" })).not.toBeInTheDocument()
    expect(screen.queryByRole("button", { name: "Annuler la commande" })).not.toBeInTheDocument()

    await user.click(screen.getByRole("button", { name: "Commencer la préparation" }))
    expect(await screen.findByRole("button", { name: "Marquer comme expédiée" })).toBeInTheDocument()
    expect(await api.find(statusKey)!.json()).toEqual({ status: "PREPARING" })
  })

  it("demande confirmation avant d'annuler", async () => {
    const api = fakeApi({
      ...base,
      [orderKey]: () =>
        Response.json(
          detail({ status: "PREPARING", paymentMethod: "CASH_ON_DELIVERY", nextStatuses: ["SHIPPED", "CANCELLED"] }),
        ),
      [statusKey]: () => Response.json(detail({ status: "CANCELLED", nextStatuses: [] })),
    })
    open(`/commandes/${ORDER_ID}`)

    await user.click(await screen.findByRole("button", { name: "Annuler la commande" }))
    expect(api.find(statusKey)).toBeUndefined()
    const dialog = await screen.findByRole("dialog")
    expect(within(dialog).getByText("Annuler la commande n° BK-1042 ?")).toBeInTheDocument()
    await user.click(within(dialog).getByRole("button", { name: "Annuler la commande" }))

    await waitFor(() => expect(api.find(statusKey)).toBeDefined())
    expect(await api.find(statusKey)!.json()).toEqual({ status: "CANCELLED" })
    await waitFor(() => expect(screen.queryByRole("button", { name: "Annuler la commande" })).not.toBeInTheDocument())
  })

  it("explique un refus 409 et recharge la commande", async () => {
    let reads = 0
    fakeApi({
      ...base,
      [orderKey]: () => {
        reads++
        return Response.json(reads === 1 ? detail() : detail({ status: "PREPARING", nextStatuses: ["SHIPPED"] }))
      },
      [statusKey]: () => Response.json({ status: 409, code: "order.transition-forbidden" }, { status: 409 }),
    })
    open(`/commandes/${ORDER_ID}`)

    await user.click(await screen.findByRole("button", { name: "Commencer la préparation" }))
    expect(await screen.findByRole("alert")).toHaveTextContent("n’est plus possible")
    expect(await screen.findByRole("button", { name: "Marquer comme expédiée" })).toBeInTheDocument()
    expect(reads).toBe(2)
  })

  it("explique un conflit de version", async () => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(detail()),
      [statusKey]: () => Response.json({ status: 409, code: "order.conflict" }, { status: 409 }),
    })
    open(`/commandes/${ORDER_ID}`)
    await user.click(await screen.findByRole("button", { name: "Commencer la préparation" }))
    expect(await screen.findByRole("alert")).toHaveTextContent("modifiée entre-temps")
  })
})

describe("remboursement d'une commande", () => {
  const refunded = (reason = "TRANSFER_FROM_STORE") =>
    detail({
      status: "REFUNDED",
      nextStatuses: [],
      history: [{ from: "PAID", to: "REFUNDED", reason, actor: "MERCHANT", changedAt: "2026-12-11T09:00:00Z" }],
    })
  const tracked = (extra: Record<string, unknown> = {}) => ({
    id: "r1",
    orderId: ORDER_ID,
    orderNumber: "BK-1042",
    amount: 25000,
    currency: "XOF",
    mode: "TRANSFER_FROM_STORE",
    status: "BLOCKED",
    blockedReason: "PAYOUT_ALREADY_SENT",
    createdAt: "2026-12-11T09:00:00Z",
    ...extra,
  })

  it("demande le transfert après confirmation seulement, en disant que les frais restent", async () => {
    const api = fakeApi({
      ...base,
      [orderKey]: () => Response.json(detail()),
      [refundKey]: () => Response.json(refunded()),
      [refundsKey]: () => Response.json([]),
    })
    open(`/commandes/${ORDER_ID}`)

    await user.click(await screen.findByRole("button", { name: "Rembourser" }))
    const dialog = await screen.findByRole("dialog")
    expect(within(dialog).getByText("Les frais de paiement ne sont pas rendus au client.")).toBeInTheDocument()
    await user.click(within(dialog).getByRole("button", { name: "Continuer" }))
    expect(api.find(refundKey)).toBeUndefined()
    await user.click(within(dialog).getByRole("button", { name: "Confirmer le remboursement" }))

    expect(await screen.findByText(/en cours de préparation/)).toBeInTheDocument()
    expect(await api.find(refundKey)!.json()).toEqual({ mode: "TRANSFER_FROM_STORE" })
    expect(screen.queryByRole("button", { name: "Déclarer un remboursement" })).not.toBeInTheDocument()
  })

  it("déclare un remboursement fait à la main, avec montant et date", async () => {
    const api = fakeApi({
      ...base,
      [orderKey]: () =>
        Response.json(detail({ status: "DELIVERED", paymentMethod: "CASH_ON_DELIVERY", nextStatuses: [] })),
      [refundKey]: () =>
        Response.json({ ...refunded("DECLARED_BY_MERCHANT"), paymentMethod: "CASH_ON_DELIVERY" as const }),
    })
    open(`/commandes/${ORDER_ID}`)

    await user.click(await screen.findByRole("button", { name: "Rembourser" }))
    const dialog = await screen.findByRole("dialog")
    expect(within(dialog).queryByRole("radio")).not.toBeInTheDocument()
    const amount = within(dialog).getByLabelText("Montant rendu")
    await user.clear(amount)
    await user.type(amount, "30000")
    await user.click(within(dialog).getByRole("button", { name: "Continuer" }))
    expect(within(dialog).getByText(/Saisissez un montant/)).toBeInTheDocument()
    await user.clear(amount)
    await user.type(amount, "20000")
    fireEvent.change(within(dialog).getByLabelText("Date du remboursement"), { target: { value: "2026-01-15" } })
    await user.click(within(dialog).getByRole("button", { name: "Continuer" }))
    await user.click(within(dialog).getByRole("button", { name: "Confirmer le remboursement" }))

    expect(await screen.findByText("Remboursement déclaré par vous.")).toBeInTheDocument()
    expect(await api.find(refundKey)!.json()).toEqual({
      mode: "DECLARED_BY_MERCHANT",
      amount: 20000,
      declaredOn: "2026-01-15",
    })
    expect(api.all(refundsKey)).toHaveLength(0)
  })

  it("propose la déclaration quand le transfert est bloqué", async () => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(refunded()),
      [refundsKey]: () => Response.json([tracked(), tracked({ id: "r2", orderId: "autre", status: "COMPLETED" })]),
    })
    open(`/commandes/${ORDER_ID}`)
    expect(await screen.findByRole("button", { name: "Déclarer un remboursement" })).toBeInTheDocument()
    expect(screen.getByText(/déjà été reversé/)).toBeInTheDocument()
    expect(screen.queryByText("Client remboursé")).not.toBeInTheDocument()
  })

  it.each([
    ["en cours", { status: "SUBMITTED", blockedReason: null }],
    ["à vérifier par l'équipe", { blockedReason: "REVIEW_REQUIRED" }],
  ])("ne propose pas la déclaration pour un transfert %s", async (_, extra) => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(refunded()),
      [refundsKey]: () => Response.json([tracked(extra)]),
    })
    open(`/commandes/${ORDER_ID}`)
    await screen.findByText(/Envoi en cours|vérification par notre équipe/)
    expect(screen.queryByRole("button", { name: "Déclarer un remboursement" })).not.toBeInTheDocument()
  })

  it("signale un suivi illisible sans proposer de déclaration", async () => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(refunded()),
      [refundsKey]: () => Response.json({ code: "x" }, { status: 503 }),
    })
    open(`/commandes/${ORDER_ID}`)
    expect(await screen.findByRole("alert")).toHaveTextContent("suivi du remboursement")
    expect(screen.queryByRole("button", { name: "Déclarer un remboursement" })).not.toBeInTheDocument()
  })

  it("explique un refus de l'API et laisse réessayer", async () => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(detail()),
      [refundKey]: () => Response.json({ status: 403, code: "auth.forbidden" }, { status: 403 }),
    })
    open(`/commandes/${ORDER_ID}`)
    await user.click(await screen.findByRole("button", { name: "Rembourser" }))
    await user.click(screen.getByRole("button", { name: "Continuer" }))
    await user.click(screen.getByRole("button", { name: "Confirmer le remboursement" }))
    expect(await screen.findByRole("alert")).toHaveTextContent("Seul le propriétaire")
    expect(screen.getByRole("button", { name: "Confirmer le remboursement" })).toBeEnabled()
  })

  it("ne montre rien à un employé", async () => {
    const api = fakeApi({
      ...base,
      "GET /me": () =>
        Response.json({
          accountId: "a",
          roles: ["CUSTOMER", "SHOP_STAFF"],
          shopId: SHOP_ID,
          shopPermissions: ["ORDERS"],
        }),
      [orderKey]: () => Response.json(refunded()),
    })
    open(`/commandes/${ORDER_ID}`)
    await screen.findByRole("heading", { name: "n° BK-1042" })
    await waitFor(() => expect(api.all("GET /me").length).toBeGreaterThan(1))
    expect(screen.queryByRole("button", { name: "Rembourser" })).not.toBeInTheDocument()
    expect(api.all(refundsKey)).toHaveLength(0)
  })
})

describe("bon de livraison", () => {
  it("présente le bon imprimable avec le montant à encaisser", async () => {
    fakeApi({
      ...base,
      [orderKey]: () => Response.json(detail({ paymentMethod: "CASH_ON_DELIVERY", status: "PREPARING" })),
    })
    open(`/commandes/${ORDER_ID}/bon`)

    const slip = await screen.findByTestId("delivery-slip")
    expect(within(slip).getByText("Chez Awa")).toBeInTheDocument()
    expect(within(slip).getByText("À encaisser")).toBeInTheDocument()
    expect(within(slip).getByText(/25.000/)).toBeInTheDocument()
    expect(within(slip).getByText("2 × Robe wax, M")).toBeInTheDocument()
    expect(screen.getByRole("button", { name: "Imprimer" })).toBeInTheDocument()
  })
})

describe("aides", () => {
  it("construit le lien WhatsApp à partir du numéro E.164", () => {
    expect(whatsappUrl("+225 07 12 34 56 78")).toBe("https://wa.me/2250712345678")
  })

  it("cherche par numéro, nom ou téléphone", () => {
    const o = summary() as never
    expect(matchesSearch(o, "1042")).toBe(true)
    expect(matchesSearch(o, "TRAORÉ")).toBe(true)
    expect(matchesSearch(o, "07 12 34")).toBe(true)
    expect(matchesSearch(o, "zzz")).toBe(false)
  })
})
