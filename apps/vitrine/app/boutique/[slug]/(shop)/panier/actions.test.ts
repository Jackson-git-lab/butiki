import { afterEach, beforeEach, expect, test, vi } from "vitest"
import { saveCart, validateCart } from "./actions"

vi.mock("next/headers", () => ({ headers: async () => new Headers() }))

const fetchMock = vi.fn()
const cartId = "11111111-1111-4111-8111-111111111111"
const refused = (code: string) => new Response(JSON.stringify({ code }), { status: 429 })

beforeEach(() => vi.stubGlobal("fetch", fetchMock))
afterEach(() => {
  vi.unstubAllGlobals()
  fetchMock.mockReset()
})

test("trop de codes promo : signalé au client", async () => {
  fetchMock.mockResolvedValue(refused("promo.too-many"))
  expect(await validateCart("chez-awa", cartId, "DIX")).toEqual({ ok: false, promoTooMany: true })
})

test("trop de nouveaux paniers : échec sans message de code promo", async () => {
  fetchMock.mockResolvedValue(refused("cart.too-many"))
  expect(await saveCart("chez-awa", cartId, [])).toEqual({ ok: false })
})
