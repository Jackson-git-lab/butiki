import { afterEach, beforeEach, expect, it, vi } from "vitest"
import { readPayment, retryPayment } from "./actions"

vi.mock("next/headers", () => ({
  headers: async () => new Headers({ "x-forwarded-for": "198.51.100.1, 203.0.113.7" }),
}))

const fetchMock = vi.fn()
const TOKEN = "AAAAAAAAQACAAAAAAAAAAQ.abcdefghij-_ABCDEFGHIg"

const reply = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } })

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal("fetch", fetchMock)
})
afterEach(() => vi.unstubAllGlobals())

it("lit l'état sans cache et transmet la page de paiement d'un hôte connu", async () => {
  fetchMock.mockResolvedValue(reply(200, { status: "REQUESTED", redirectUrl: "https://pay.wave.com/c/abc" }))

  expect(await readPayment(TOKEN)).toEqual({
    ok: true,
    payment: { status: "REQUESTED", redirectUrl: "https://pay.wave.com/c/abc" },
  })
  expect(fetchMock.mock.calls[0]![0]).toMatch(new RegExp(`/payments/public/${TOKEN.replace(".", "\\.")}$`))
  expect(fetchMock.mock.calls[0]![1]).toMatchObject({ method: "GET", cache: "no-store" })
  expect(fetchMock.mock.calls[0]![1].headers["X-Forwarded-For"]).toBe("203.0.113.7")
})

it("ne donne pas au navigateur une adresse inattendue", async () => {
  fetchMock.mockResolvedValue(reply(200, { status: "REQUESTED", redirectUrl: "https://exemple.net/payer" }))

  expect(await readPayment(TOKEN)).toEqual({ ok: true, payment: { status: "REQUESTED", untrusted: true } })
})

it.each([
  [404, { ok: true, payment: null }],
  [409, { ok: false, reason: "not-retryable" }],
  [429, { ok: false, reason: "busy" }],
  [503, { ok: false, reason: "error" }],
])("traduit la réponse %i", async (status, result) => {
  fetchMock.mockResolvedValue(reply(status, {}))

  expect(await retryPayment(TOKEN)).toEqual(result)
  expect(fetchMock.mock.calls[0]![0]).toMatch(/\/attempts$/)
  expect(fetchMock.mock.calls[0]![1].method).toBe("POST")
})

it("répond « error » quand la passerelle est injoignable, et n'appelle rien pour un jeton mal formé", async () => {
  fetchMock.mockRejectedValue(new Error("ECONNREFUSED"))
  expect(await readPayment(TOKEN)).toEqual({ ok: false, reason: "error" })

  fetchMock.mockClear()
  expect(await readPayment("../admin")).toEqual({ ok: true, payment: null })
  expect(fetchMock).not.toHaveBeenCalled()
})
