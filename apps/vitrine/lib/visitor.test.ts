import { afterEach, beforeEach, expect, it, vi } from "vitest"

const incoming = vi.fn<() => Headers>()
vi.mock("next/headers", () => ({ headers: async () => incoming() }))

const { visitorFetch } = await import("./visitor")

const fetchMock = vi.fn()

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal("fetch", fetchMock)
})
afterEach(() => vi.unstubAllGlobals())

const from = (forwardedFor: string | null) =>
  incoming.mockReturnValue(new Headers(forwardedFor ? { "x-forwarded-for": forwardedFor } : {}))

const sent = (call = 0) => fetchMock.mock.calls[call]![1].headers as Record<string, string>

it("transmet à chaque appel l'adresse de son visiteur, sans cache", async () => {
  from("203.0.113.7")
  await visitorFetch("/public/tracking/abc")
  from("198.51.100.4")
  await visitorFetch("/orders", { method: "POST" }, { "Idempotency-Key": "k" })

  expect(sent(0)["X-Forwarded-For"]).toBe("203.0.113.7")
  expect(sent(1)).toEqual({ Accept: "application/json", "Idempotency-Key": "k", "X-Forwarded-For": "198.51.100.4" })
  expect(fetchMock.mock.calls[1]![1]).toMatchObject({ method: "POST", cache: "no-store" })
})

it("ignore les adresses que le visiteur ajoute lui-même devant la sienne", async () => {
  from("10.0.0.1, 192.0.2.9, 203.0.113.7")
  await visitorFetch("/public/tracking/abc")

  expect(sent()["X-Forwarded-For"]).toBe("203.0.113.7")
})

it("n'envoie pas d'en-tête quand l'adresse est inconnue", async () => {
  from(null)
  await visitorFetch("/public/tracking/abc")

  expect(sent()["X-Forwarded-For"]).toBeUndefined()
})
