import { render, screen, waitFor, within } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { areaKey, splitAreas } from "./delivery-api"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const ZONE_ID = "0193a8f2-7c1e-7d4a-9b1c-cccccccccccc"

const south = { id: ZONE_ID, name: "Abidjan sud", areas: ["Koumassi", "Port-Bouët"], feeAmount: 1500, delay: "24 h" }
const delivery = (extra: Record<string, unknown> = {}) => ({
  pickup: true,
  cashOnDelivery: false,
  zones: [south],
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
  return { find: (key: string) => requests.find((r) => keyOf(r) === key) }
}

const base = {
  "GET /me": () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID }),
  [`GET /shops/${SHOP_ID}`]: () => Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT" }),
  [`GET /shops/${SHOP_ID}/legal`]: () =>
    Response.json({ sellerName: "Awa", address: "Cocody Riviera 2", email: "a@b.ci", phone: "+2250712345678" }),
  [`GET /shops/${SHOP_ID}/delivery/pickup-points`]: () => Response.json([]),
}

const user = userEvent.setup({ delay: null })
const open = () => render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/livraison"] })} />)

afterEach(() => vi.unstubAllGlobals())

describe("livraison", () => {
  it("affiche les zones et enregistre les options", async () => {
    const api = fakeApi({
      ...base,
      [`GET /shops/${SHOP_ID}/delivery`]: () => Response.json(delivery()),
      [`PUT /shops/${SHOP_ID}/delivery/options`]: async (r) => Response.json(delivery(await r.json())),
    })
    open()

    expect(await screen.findByText("Abidjan sud")).toBeInTheDocument()
    expect(screen.getByText("Koumassi, Port-Bouët")).toBeInTheDocument()
    expect(await screen.findByText("Gratuit, Cocody Riviera 2")).toBeInTheDocument()

    await user.type(screen.getByLabelText("À partir de"), "30000")
    await user.click(screen.getByRole("switch", { name: /Paiement à la livraison/ }))
    await user.click(screen.getByRole("switch", { name: /Retrait à la boutique/ }))
    await user.click(screen.getByRole("button", { name: "Enregistrer" }))

    await waitFor(() => expect(api.find(`PUT /shops/${SHOP_ID}/delivery/options`)).toBeDefined())
    expect(await api.find(`PUT /shops/${SHOP_ID}/delivery/options`)!.json()).toEqual({
      pickup: false,
      cashOnDelivery: true,
      freeShippingFromAmount: 30000,
    })
  })

  it("ajoute une zone et refuse une commune déjà couverte", async () => {
    const api = fakeApi({
      ...base,
      [`GET /shops/${SHOP_ID}/delivery`]: () => Response.json(delivery()),
      [`POST /shops/${SHOP_ID}/delivery/zones`]: async (r) =>
        Response.json({ id: "0193a8f2-7c1e-7d4a-9b1c-dddddddddddd", ...(await r.json()) }, { status: 201 }),
    })
    open()

    await user.click(await screen.findByRole("button", { name: /Ajouter une zone/ }))
    const dialog = await screen.findByRole("dialog")
    await user.type(within(dialog).getByLabelText("Nom de la zone"), "Est")
    await user.type(within(dialog).getByLabelText("Communes ou quartiers"), "port bouet, Bingerville")
    await user.type(within(dialog).getByLabelText("Prix"), "2000")
    await user.click(within(dialog).getByRole("button", { name: "Ajouter la zone" }))
    expect(within(dialog).getByText(/Déjà dans une autre zone.*port bouet/)).toBeInTheDocument()
    expect(api.find(`POST /shops/${SHOP_ID}/delivery/zones`)).toBeUndefined()

    const areas = within(dialog).getByLabelText("Communes ou quartiers")
    await user.clear(areas)
    await user.type(areas, "Bingerville, Grand-Bassam")
    await user.click(within(dialog).getByRole("button", { name: "Ajouter la zone" }))

    expect(await screen.findByText("Bingerville, Grand-Bassam")).toBeInTheDocument()
    expect(await api.find(`POST /shops/${SHOP_ID}/delivery/zones`)!.json()).toEqual({
      name: "Est",
      areas: ["Bingerville", "Grand-Bassam"],
      feeAmount: 2000,
      delay: "24 h",
    })
  })

  it("supprime une zone", async () => {
    fakeApi({
      ...base,
      [`GET /shops/${SHOP_ID}/delivery`]: () => Response.json(delivery()),
      [`DELETE /shops/${SHOP_ID}/delivery/zones/${ZONE_ID}`]: () => new Response(null, { status: 204 }),
    })
    open()

    await user.click(await screen.findByRole("button", { name: "Modifier la zone Abidjan sud" }))
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Supprimer" }))

    expect(await screen.findByText(/Aucune zone/)).toBeInTheDocument()
  })

  it("ajoute, modifie et supprime un point de retrait", async () => {
    const point = { id: "p1", name: "Marché", address: "Allée 3", area: "Adjamé", active: true }
    const api = fakeApi({
      ...base,
      [`GET /shops/${SHOP_ID}/delivery`]: () => Response.json(delivery()),
      [`POST /shops/${SHOP_ID}/delivery/pickup-points`]: async (r) =>
        Response.json({ ...(await r.json()), id: "p1" }, { status: 201 }),
      [`PUT /shops/${SHOP_ID}/delivery/pickup-points/p1`]: async (r) =>
        Response.json({ ...(await r.json()), id: "p1" }),
      [`DELETE /shops/${SHOP_ID}/delivery/pickup-points/p1`]: () => new Response(null, { status: 204 }),
    })
    open()

    await user.click(await screen.findByRole("button", { name: "Ajouter un point" }))
    let dialog = await screen.findByRole("dialog")
    await user.click(within(dialog).getByRole("button", { name: "Enregistrer" }))
    expect(within(dialog).getByText(/Donnez un nom au point/)).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText("Nom du point"), point.name)
    await user.type(within(dialog).getByLabelText("Adresse"), point.address)
    await user.type(within(dialog).getByLabelText("Commune ou quartier"), point.area)
    await user.click(within(dialog).getByRole("button", { name: "Enregistrer" }))

    expect(await screen.findByText("Allée 3, Adjamé")).toBeInTheDocument()
    expect(await api.find(`POST /shops/${SHOP_ID}/delivery/pickup-points`)!.json()).toMatchObject({
      name: "Marché",
      active: true,
    })

    await user.click(await screen.findByRole("button", { name: "Modifier le point Marché" }))
    dialog = await screen.findByRole("dialog")
    await user.click(within(dialog).getByRole("switch", { name: "Proposé aux clients" }))
    await user.click(within(dialog).getByRole("button", { name: "Enregistrer" }))
    expect(await screen.findByText(/Masqué/)).toBeInTheDocument()

    await user.click(await screen.findByRole("button", { name: "Modifier le point Marché" }))
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Supprimer" }))
    expect(await screen.findByText("Aucun point de retrait.")).toBeInTheDocument()
  })

  it("annonce que les points de retrait demandent l'offre Business", async () => {
    fakeApi({
      ...base,
      [`GET /shops/${SHOP_ID}/delivery`]: () => Response.json(delivery()),
      [`GET /shops/${SHOP_ID}/delivery/pickup-points`]: () =>
        Response.json({ status: 403, code: "plan.feature-unavailable" }, { status: 403 }),
    })
    open()

    expect(await screen.findByRole("link", { name: "Voir les offres" })).toHaveAttribute("href", "/offres")
    expect(screen.queryByRole("button", { name: "Ajouter un point" })).not.toBeInTheDocument()
  })

  it("compare les communes comme l'API", () => {
    expect(areaKey(" Port-Bouët ")).toBe(areaKey("port bouet"))
    expect(splitAreas(" Koumassi ,, Port   Bouët ,")).toEqual(["Koumassi", "Port Bouët"])
  })
})
