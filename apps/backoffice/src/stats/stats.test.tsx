import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { isValidRange } from "./stats-api"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const STATS = `/shops/${SHOP_ID}/stats/overview`

const stats = (extra: Record<string, unknown> = {}) => ({
  currency: "XOF",
  timeZone: "Africa/Abidjan",
  generatedAt: "2026-12-10T10:00:00Z",
  from: "2026-12-04",
  to: "2026-12-10",
  granularity: "DAY",
  totals: { orderCount: 4, revenue: 60000, averageBasket: 15000 },
  previousTotals: { orderCount: 5, revenue: 40000, averageBasket: 8000 },
  previousFrom: "2026-11-27",
  previousTo: "2026-12-03",
  revenueChangeBps: 5000,
  orderCountChangeBps: -2000,
  series: [
    { start: "2026-12-04", orderCount: 0, revenue: 0 },
    { start: "2026-12-05", orderCount: 3, revenue: 45000 },
    { start: "2026-12-06", orderCount: 1, revenue: 15000 },
  ],
  byStatus: [
    { status: "PENDING_PAYMENT", count: 1 },
    { status: "PAID", count: 2 },
    { status: "PREPARING", count: 0 },
    { status: "SHIPPED", count: 0 },
    { status: "DELIVERED", count: 2 },
    { status: "CANCELLED", count: 3 },
    { status: "REFUNDED", count: 1 },
  ],
  onlinePayments: { paid: 3, abandoned: 1, pending: 1, paidRateBps: 7500 },
  topProducts: [{ id: "p1", name: "Pagne wax", quantity: 5, revenue: 25000 }],
  lowStock: { total: 1, items: [{ id: "p2", name: "Sandales", stockQuantity: 0, threshold: 5 }] },
  ...extra,
})

function fakeApi(handler: (url: URL) => Response) {
  const calls: URL[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const url = new URL(request.url)
      const path = url.pathname.replace(/^\/api/, "")
      if (path === "/me") return Response.json({ accountId: "a", roles: ["SHOP_OWNER"], shopId: SHOP_ID })
      if (path === `/shops/${SHOP_ID}`)
        return Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", country: "CI", currency: "XOF" })
      if (path === STATS) {
        calls.push(url)
        return handler(url)
      }
      return new Response(null, { status: 204 })
    }),
  )
  return calls
}

const open = () => render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/statistiques"] })} />)
const text = (element: Element) => element.textContent!.replace(/\s+/g, " ")

afterEach(() => vi.unstubAllGlobals())

describe("statistiques", () => {
  it("affiche les chiffres clés, la comparaison, le graphique décrit et son tableau", async () => {
    const calls = fakeApi(() => Response.json(stats()))
    open()

    const metrics = await screen.findByRole("region", { name: "Chiffres clés" })
    expect(text(metrics)).toContain("60 000 FCFA")
    expect(text(metrics)).toContain("+50 % par rapport à la période précédente")
    expect(text(metrics)).toContain("-20 % par rapport à la période précédente")
    expect(text(metrics)).toContain("15 000 FCFA")
    expect(text(metrics)).toContain("75 %")
    expect(calls[0]!.searchParams.get("days")).toBe("30")

    const chart = screen.getByRole("img", { name: /Graphique du chiffre d’affaires, par jour/ })
    expect(chart.getAttribute("aria-label")).toContain("4 ventes")
    const table = screen.getByRole("table", { name: "Chiffre d’affaires" })
    expect(within(table).getAllByRole("row")).toHaveLength(4)

    expect(screen.getByText("Pagne wax")).toBeInTheDocument()
    expect(screen.getByText(/1 produit en stock bas/)).toBeInTheDocument()
    expect(screen.getByText("Sandales : épuisé")).toBeInTheDocument()
    expect(screen.getByText("Annulée").closest("div")).toHaveTextContent("3")
  })

  it("recharge et annonce la nouvelle période quand on la change", async () => {
    const calls = fakeApi(() => Response.json(stats()))
    open()
    await screen.findByRole("region", { name: "Chiffres clés" })

    await userEvent.click(screen.getByRole("button", { name: "7 jours" }))

    await waitFor(() => expect(calls.at(-1)!.searchParams.get("days")).toBe("7"))
    expect(screen.getByRole("button", { name: "7 jours" })).toHaveAttribute("aria-pressed", "true")
    const status = await screen.findByText(/Période du .* : 4 ventes/)
    expect(status).toHaveAttribute("aria-live", "polite")
  })

  it("envoie une période personnalisée seulement si elle est valide", async () => {
    const calls = fakeApi(() => Response.json(stats()))
    open()
    await screen.findByRole("region", { name: "Chiffres clés" })

    await userEvent.click(screen.getByRole("button", { name: "Personnalisée" }))
    const apply = screen.getByRole("button", { name: "Afficher" })
    expect(apply).toBeDisabled()
    await userEvent.type(screen.getByLabelText("Du"), "2026-12-05")
    await userEvent.type(screen.getByLabelText("Au"), "2026-12-01")
    expect(await screen.findByRole("alert")).toHaveTextContent("Choisissez deux dates")
    expect(apply).toBeDisabled()

    await userEvent.clear(screen.getByLabelText("Au"))
    await userEvent.type(screen.getByLabelText("Au"), "2026-12-08")
    await userEvent.click(apply)

    await waitFor(() => expect(calls.at(-1)!.searchParams.get("from")).toBe("2026-12-05"))
    expect(calls.at(-1)!.searchParams.get("to")).toBe("2026-12-08")
    expect(calls.at(-1)!.searchParams.get("days")).toBeNull()
  })

  it("dit quand il n'y a rien à montrer", async () => {
    fakeApi(() =>
      Response.json(
        stats({
          totals: { orderCount: 0, revenue: 0, averageBasket: 0 },
          revenueChangeBps: undefined,
          orderCountChangeBps: undefined,
          topProducts: [],
          lowStock: { total: 0, items: [] },
          onlinePayments: { paid: 0, abandoned: 0, pending: 0 },
        }),
      ),
    )
    open()

    const metrics = await screen.findByRole("region", { name: "Chiffres clés" })
    expect(text(metrics)).toContain("Aucune vente sur la période précédente")
    expect(text(metrics)).toContain("Aucun paiement en ligne")
    expect(screen.getByText("Aucune vente sur cette période.")).toBeInTheDocument()
    expect(screen.getByText("Aucun produit vendu sur la période.")).toBeInTheDocument()
    expect(screen.getByText("Aucun produit en stock bas.")).toBeInTheDocument()
    expect(screen.getByText("Aucune commande à payer en ligne sur la période.")).toBeInTheDocument()
  })

  it("propose de réessayer quand le serveur est indisponible", async () => {
    let failing = true
    fakeApi(() => (failing ? new Response(null, { status: 503 }) : Response.json(stats())))
    open()

    expect(await screen.findByRole("alert")).toHaveTextContent("Statistiques indisponibles")
    failing = false
    await userEvent.click(screen.getByRole("button", { name: "Réessayer" }))

    expect(await screen.findByRole("region", { name: "Chiffres clés" })).toBeInTheDocument()
  })

  it("est dans le menu", async () => {
    fakeApi(() => Response.json(stats()))
    open()
    expect(await screen.findByRole("link", { name: "Statistiques" })).toHaveAttribute("href", "/statistiques")
  })
})

describe("période personnalisée", () => {
  it("est bornée à 366 jours, sans futur ni dates inversées", () => {
    const today = "2026-12-10"
    expect(isValidRange("2026-12-01", "2026-12-10", today)).toBe(true)
    expect(isValidRange("2025-12-10", "2026-12-10", today)).toBe(true)
    expect(isValidRange("2025-12-09", "2026-12-10", today)).toBe(false)
    expect(isValidRange("2026-12-05", "2026-12-04", today)).toBe(false)
    expect(isValidRange("2026-12-05", "2026-12-11", today)).toBe(false)
    expect(isValidRange("", "2026-12-10", today)).toBe(false)
  })
})
