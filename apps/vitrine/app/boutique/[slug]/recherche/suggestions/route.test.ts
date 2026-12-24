import { afterEach, beforeEach, expect, it, vi } from "vitest"
import { GET } from "./route"

const fetchMock = vi.fn<(url: string, init: RequestInit) => Promise<Response>>()

beforeEach(() => vi.stubGlobal("fetch", fetchMock))
afterEach(() => {
  vi.unstubAllGlobals()
  fetchMock.mockReset()
})

const call = (q: string, headers: Record<string, string> = {}) =>
  GET(new Request(`http://chez-awa.localhost/recherche/suggestions?q=${encodeURIComponent(q)}`, { headers }), {
    params: Promise.resolve({ slug: "chez-awa" }),
  })

it("relaie les suggestions de l'API avec l'adresse du visiteur", async () => {
  fetchMock.mockResolvedValue(Response.json({ suggestions: [{ productId: "p1", name: "Robe" }] }))

  const response = await call("ro", { "x-forwarded-for": "198.51.100.1, 203.0.113.7" })

  expect(await response.json()).toEqual({ suggestions: [{ productId: "p1", name: "Robe" }] })
  expect(response.headers.get("Cache-Control")).toBe("no-store")
  const [url, init] = fetchMock.mock.calls[0]!
  expect(url).toMatch(/\/public\/shops\/chez-awa\/products\/suggest\?q=ro$/)
  expect((init.headers as Record<string, string>)["X-Forwarded-For"]).toBe("203.0.113.7")
})

it("rend le refus d'une offre sans recherche avancée", async () => {
  fetchMock.mockResolvedValue(Response.json({ code: "search.not-included" }, { status: 403 }))

  expect((await call("ro")).status).toBe(403)
})

it("rend la limite de débit avec Retry-After", async () => {
  fetchMock.mockResolvedValue(Response.json({}, { status: 429, headers: { "Retry-After": "12" } }))

  const response = await call("ro")

  expect(response.status).toBe(429)
  expect(response.headers.get("Retry-After")).toBe("12")
})

it("refuse une requête trop longue sans appeler l'API", async () => {
  expect((await call("a".repeat(101))).status).toBe(400)
  expect(fetchMock).not.toHaveBeenCalled()
})

it("répond 502 quand l'API est injoignable", async () => {
  fetchMock.mockRejectedValue(new Error("hors ligne"))

  expect((await call("ro")).status).toBe(502)
})
