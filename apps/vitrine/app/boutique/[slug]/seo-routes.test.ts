// @vitest-environment node
import { beforeEach, describe, expect, it, vi } from "vitest"

const state = vi.hoisted(() => ({
  shop: null as Record<string, unknown> | null,
  pages: [] as { items: { id: string }[]; totalPages: number }[],
}))
vi.mock("../../../lib/storefront", () => ({
  loadShop: async () => state.shop,
  loadProducts: async (_slug: string, query: { page?: number }) => state.pages[query.page ?? 0],
}))

const { GET: robots } = await import("./robots.txt/route")
const { GET: sitemap } = await import("./sitemap.xml/route")
const ctx = { params: Promise.resolve({ slug: "chez-awa" }) }
const request = new Request("https://chez-awa.butiki.ci/")

const online = { slug: "chez-awa", name: "Chez Awa", status: "PUBLISHED", published: true }

beforeEach(() => {
  state.shop = online
  state.pages = [
    { items: [{ id: "p1" }], totalPages: 2 },
    { items: [{ id: "p2" }], totalPages: 2 },
  ]
})

describe("robots.txt de la boutique", () => {
  it("ouvre une boutique en ligne et ferme panier, commande, paiement, suivi", async () => {
    const text = await (await robots(request, ctx)).text()
    expect(text).toContain("Allow: /")
    expect(text).toMatch(
      /Disallow: \/panier[\s\S]*Disallow: \/commande[\s\S]*Disallow: \/paiement[\s\S]*Disallow: \/suivi/,
    )
  })

  it("ferme tout pour un brouillon, répond 404 pour une boutique inconnue", async () => {
    state.shop = { ...online, status: "DRAFT", published: false }
    expect(await (await robots(request, ctx)).text()).toContain("Disallow: /\n")
    state.shop = null
    expect((await robots(request, ctx)).status).toBe(404)
  })
})

describe("sitemap.xml de la boutique", () => {
  it("rassemble les produits de toutes les pages", async () => {
    const response = await sitemap(request, ctx)
    const xml = await response.text()
    expect(response.headers.get("content-type")).toContain("application/xml")
    expect(xml).toContain("/produits/p1")
    expect(xml).toContain("/produits/p2")
  })

  it("est introuvable pour un brouillon, une boutique suspendue ou inconnue", async () => {
    for (const shop of [
      { ...online, status: "DRAFT", published: false },
      { ...online, status: "SUSPENDED", published: false },
      null,
    ]) {
      state.shop = shop
      expect((await sitemap(request, ctx)).status).toBe(404)
    }
  })
})
