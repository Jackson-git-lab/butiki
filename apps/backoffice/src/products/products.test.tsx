import { render, screen, waitFor } from "@testing-library/react"
import userEvent from "@testing-library/user-event"
import { createMemoryRouter, RouterProvider } from "react-router"
import { afterEach, describe, expect, it, vi } from "vitest"
import { routes } from "../routes"
import { combinations, emptyForm, fromProduct, toRequest } from "./form-model"

const SHOP_ID = "0193a8f2-7c1e-7d4a-9b1c-aaaaaaaaaaaa"
const PRODUCT_ID = "0193a8f2-7c1e-7d4a-9b1c-cccccccccccc"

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
    find: (key: string) => requests.find((r) => keyOf(r) === key),
    all: (key: string) => requests.filter((r) => keyOf(r) === key),
  }
}

const me = () => Response.json({ accountId: "a", roles: ["CUSTOMER", "SHOP_OWNER"], shopId: SHOP_ID })
const shop = () => Response.json({ id: SHOP_ID, slug: "chez-awa", name: "Chez Awa", status: "DRAFT" })
const user = userEvent.setup({ delay: null })
const page = (items: unknown[]) =>
  Response.json({ items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 })

const robe = {
  id: PRODUCT_ID,
  name: "Robe en wax",
  priceAmount: 15000,
  status: "ACTIVE" as const,
  stockQuantity: 2,
  lowStock: true,
  lowStockThreshold: 3,
  attributes: { Matière: "Wax" },
  variants: [
    { id: "v1", options: { Taille: "M" }, stockQuantity: 1 },
    { id: "v2", options: { Taille: "L" }, priceAmount: 16000, stockQuantity: 1 },
  ],
  images: [{ mediaId: "m1", url: "https://img.test/1600.webp", srcset: "https://img.test/320.webp 320w" }],
  version: 4,
}

function renderAt(path: string) {
  render(<RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />)
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe("liste des produits", () => {
  it("invite à ajouter un premier produit quand le catalogue est vide", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [`GET /shops/${SHOP_ID}/categories`]: () => Response.json([]),
      [`GET /shops/${SHOP_ID}/products`]: () => page([]),
    })
    renderAt("/produits")

    expect(await screen.findByText("Pas encore de produit")).toBeInTheDocument()
  })

  it("affiche les produits et cherche par nom", async () => {
    const api = fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [`GET /shops/${SHOP_ID}/categories`]: () => Response.json([]),
      [`GET /shops/${SHOP_ID}/products`]: () => page([robe]),
    })
    renderAt("/produits")

    expect((await screen.findAllByText("Robe en wax")).length).toBeGreaterThan(0)
    expect(screen.getAllByText("2 en stock").length).toBeGreaterThan(0)

    await user.type(screen.getByRole("searchbox", { name: "Rechercher un produit" }), "robe")
    await waitFor(() =>
      expect(
        api.all(`GET /shops/${SHOP_ID}/products`).some((r) => new URL(r.url).searchParams.get("q") === "robe"),
      ).toBe(true),
    )
  })

  it("propose de réessayer quand la liste ne se charge pas", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [`GET /shops/${SHOP_ID}/categories`]: () => Response.json([]),
      [`GET /shops/${SHOP_ID}/products`]: () => new Response(null, { status: 503 }),
    })
    renderAt("/produits")

    expect(await screen.findByRole("button", { name: "Réessayer" })).toBeInTheDocument()
  })
})

describe("fiche produit", () => {
  it("signale les champs manquants, garde un brouillon et enregistre", async () => {
    const api = fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [`GET /shops/${SHOP_ID}/categories`]: () => Response.json([]),
      [`POST /shops/${SHOP_ID}/products`]: () => Response.json(robe, { status: 201 }),
      [`GET /shops/${SHOP_ID}/products`]: () => page([robe]),
    })
    renderAt("/produits/nouveau")

    await user.click(await screen.findByRole("button", { name: "Enregistrer le produit" }))
    expect(screen.getByText("Indiquez le prix payé par le client.")).toBeInTheDocument()
    expect(api.find(`POST /shops/${SHOP_ID}/products`)).toBeUndefined()

    await user.type(screen.getByLabelText("Nom du produit"), "Sac cabas")
    await user.type(screen.getByLabelText("Prix"), "12500")
    expect(JSON.parse(localStorage.getItem(`butiki.produit.${SHOP_ID}.nouveau`)!).name).toBe("Sac cabas")

    await user.click(screen.getByRole("button", { name: "Enregistrer le produit" }))
    await waitFor(() => expect(api.find(`POST /shops/${SHOP_ID}/products`)).toBeDefined())
    const body = await api.find(`POST /shops/${SHOP_ID}/products`)!.json()
    expect(body).toMatchObject({ name: "Sac cabas", priceAmount: 12500, status: "ACTIVE", stockQuantity: 0 })
    await waitFor(() => expect(localStorage.getItem(`butiki.produit.${SHOP_ID}.nouveau`)).toBeNull())
  })

  it("renvoie la version lue et signale une modification faite ailleurs", async () => {
    const api = fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [`GET /shops/${SHOP_ID}/categories`]: () => Response.json([]),
      [`GET /shops/${SHOP_ID}/products/${PRODUCT_ID}`]: () => Response.json(robe),
      [`PUT /shops/${SHOP_ID}/products/${PRODUCT_ID}`]: () =>
        Response.json(
          { status: 409, code: "product.conflict" },
          { status: 409, headers: { "Content-Type": "application/problem+json" } },
        ),
    })
    renderAt(`/produits/${PRODUCT_ID}`)

    expect(await screen.findByRole("heading", { name: "Robe en wax" })).toBeInTheDocument()
    await user.click(screen.getByRole("button", { name: "Enregistrer les modifications" }))

    await waitFor(() => expect(api.find(`PUT /shops/${SHOP_ID}/products/${PRODUCT_ID}`)).toBeDefined())
    const body = await api.find(`PUT /shops/${SHOP_ID}/products/${PRODUCT_ID}`)!.json()
    expect(body.version).toBe(4)
    expect(body.variants).toEqual([
      { id: "v1", options: { Taille: "M" }, stockQuantity: 1 },
      { id: "v2", options: { Taille: "L" }, priceAmount: 16000, stockQuantity: 1 },
    ])
    expect(body.images).toEqual(robe.images)
  })

  it("montre le motif d'un produit retiré par Butiki", async () => {
    fakeApi({
      "GET /me": me,
      [`GET /shops/${SHOP_ID}`]: shop,
      [`GET /shops/${SHOP_ID}/categories`]: () => Response.json([]),
      [`GET /shops/${SHOP_ID}/products/${PRODUCT_ID}`]: () =>
        Response.json({ ...robe, status: "DRAFT", moderationStatus: "REMOVED", moderationReason: "Contrefaçon" }),
    })
    renderAt(`/produits/${PRODUCT_ID}`)

    expect(await screen.findByText("Produit retiré par Butiki")).toBeInTheDocument()
    expect(screen.getByText(/Contrefaçon/)).toBeInTheDocument()
  })
})

describe("modèle du formulaire", () => {
  it("croise les options en variantes", () => {
    expect(
      combinations([
        { name: "Taille", values: ["M", "L"] },
        { name: "Coloris", values: ["Rouge"] },
        { name: "", values: ["ignoré"] },
      ]),
    ).toEqual(["M · Rouge", "L · Rouge"])
  })

  it("relit un produit enregistré sans rien perdre", () => {
    const form = fromProduct(robe)
    expect(form.options).toEqual([{ name: "Taille", values: ["M", "L"] }])
    expect(form.details).toEqual([{ label: "Matière", value: "Wax" }])
    expect(toRequest(form, 4).attributes).toEqual({ Matière: "Wax" })
    expect(toRequest(emptyForm()).variants).toEqual([])
  })
})
