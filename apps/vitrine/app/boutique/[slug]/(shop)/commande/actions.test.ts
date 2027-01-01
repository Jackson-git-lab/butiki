import { afterEach, beforeEach, expect, it, vi } from "vitest"

const cookieValue = vi.fn<() => string | undefined>()
const forwardedFor = vi.fn<() => string | null>()
vi.mock("next/headers", () => ({
  headers: async () => ({ get: (name: string) => (name === "x-forwarded-for" ? forwardedFor() : null) }),
  cookies: async () => ({
    get: (name: string) => (name === "butiki_client" && cookieValue() ? { value: cookieValue() } : undefined),
  }),
}))

const { placeOrder, quoteCart } = await import("./actions")

const fetchMock = vi.fn()
const CART = "6f9619ff-8b86-4011-b42d-00c04fc964ff"
const KEY = "0a1b2c3d-1111-4222-8333-444455556666"

const input = {
  slug: "chez-awa",
  cartId: CART,
  idempotencyKey: KEY,
  lines: [{ productId: "p1", quantity: 2, seenPriceAmount: 5000 }],
  customer: { name: "Awa K.", phone: "+2250712345678" },
  delivery: { method: "HOME" as const, area: "Cocody", district: "Riviera 2", landmark: "portail bleu" },
  paymentMethod: "CASH_ON_DELIVERY" as const,
  expectedPayableAmount: 11500,
  smsMarketingConsent: false,
}

const token = (exp: number) => `e30.${Buffer.from(JSON.stringify({ sub: "u1", exp })).toString("base64url")}.signature`
const inOneHour = () => Math.floor(Date.now() / 1000) + 3600

const reply = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } })

beforeEach(() => {
  fetchMock.mockReset()
  cookieValue.mockReturnValue(undefined)
  forwardedFor.mockReturnValue("203.0.113.7")
  vi.stubGlobal("fetch", fetchMock)
})
afterEach(() => vi.unstubAllGlobals())

const sentHeaders = (call = 0) => fetchMock.mock.calls[call]![1].headers as Record<string, string>

it("envoie la commande avec la clé d'idempotence, sans jeton pour un invité", async () => {
  fetchMock.mockResolvedValue(reply(201, { id: "o1", number: "1001" }))

  const result = await placeOrder(input)

  expect(result).toEqual({ ok: true, order: { id: "o1", number: "1001" } })
  expect(fetchMock.mock.calls[0]![0]).toMatch(/\/orders$/)
  expect(sentHeaders()["Idempotency-Key"]).toBe(KEY)
  expect(sentHeaders().Authorization).toBeUndefined()
  const body = JSON.parse(fetchMock.mock.calls[0]![1].body as string)
  expect(body).toMatchObject({
    shopSlug: "chez-awa",
    cartId: CART,
    paymentMethod: "CASH_ON_DELIVERY",
    expectedPayableAmount: 11500,
    lines: [{ productId: "p1", variantId: null, quantity: 2, seenPriceAmount: 5000 }],
  })
  expect(body.accountId).toBeUndefined()
})

it("transmet le consentement SMS avec sa version, et la version seulement s'il est donné", async () => {
  fetchMock.mockResolvedValue(reply(201, { id: "o1" }))

  await placeOrder({ ...input, smsMarketingConsent: true, smsConsentVersion: "2026-12" })
  await placeOrder({ ...input, smsMarketingConsent: false, smsConsentVersion: "2026-12" })

  const given = JSON.parse(fetchMock.mock.calls[0]![1].body as string)
  expect(given).toMatchObject({ smsMarketingConsent: true, smsConsentVersion: "2026-12" })
  const refused = JSON.parse(fetchMock.mock.calls[1]![1].body as string)
  expect(refused.smsMarketingConsent).toBe(false)
  expect(refused.smsConsentVersion).toBeUndefined()
})

it("envoie une commande à payer avec Wave", async () => {
  fetchMock.mockResolvedValue(reply(201, { id: "o1", nextAction: "PAY", paymentToken: "jeton" }))

  await placeOrder({ ...input, paymentMethod: "WAVE", expectedPayableAmount: 11_911 })

  const body = JSON.parse(fetchMock.mock.calls[0]![1].body as string)
  expect(body).toMatchObject({ paymentMethod: "WAVE", expectedPayableAmount: 11_911 })
})

it("transmet le jeton de connexion seulement s'il n'est pas expiré", async () => {
  fetchMock.mockResolvedValue(reply(201, { id: "o1" }))
  const valid = token(inOneHour())
  cookieValue.mockReturnValue(valid)
  await placeOrder(input)
  expect(sentHeaders().Authorization).toBe(`Bearer ${valid}`)

  fetchMock.mockClear()
  cookieValue.mockReturnValue(token(Math.floor(Date.now() / 1000) - 10))
  await placeOrder(input)
  expect(sentHeaders().Authorization).toBeUndefined()

  fetchMock.mockClear()
  cookieValue.mockReturnValue("pas-un-jeton")
  await placeOrder(input)
  expect(sentHeaders().Authorization).toBeUndefined()
})

it("recommence une seule fois en invité, avec la même clé, si le jeton est refusé", async () => {
  cookieValue.mockReturnValue(token(inOneHour()))
  fetchMock
    .mockResolvedValueOnce(reply(401, { code: "auth.revoked" }))
    .mockResolvedValueOnce(reply(201, { id: "o1", number: "1001" }))

  const result = await placeOrder(input)

  expect(result.ok).toBe(true)
  expect(fetchMock).toHaveBeenCalledTimes(2)
  expect(sentHeaders(0).Authorization).toMatch(/^Bearer /)
  expect(sentHeaders(1).Authorization).toBeUndefined()
  expect(sentHeaders(1)["Idempotency-Key"]).toBe(KEY)
})

it("ne réessaie pas sans jeton", async () => {
  fetchMock.mockResolvedValue(reply(401, {}))

  expect(await placeOrder(input)).toEqual({ ok: false, reason: "failed" })
  expect(fetchMock).toHaveBeenCalledTimes(1)
})

it("rend le panier à corriger quand Commerce répond 409", async () => {
  const cart = { cartId: CART, lines: [{ productId: "p1", status: "INSUFFICIENT_STOCK" }] }
  fetchMock.mockResolvedValue(reply(409, { code: "order.cart-changed", cart }))

  expect(await placeOrder(input)).toEqual({ ok: false, reason: "cart-changed", cart })
})

it("rend le nouveau total quand il a changé", async () => {
  fetchMock.mockResolvedValue(reply(409, { code: "order.total-changed", payableAmount: 12000 }))

  expect(await placeOrder(input)).toEqual({ ok: false, reason: "total-changed", payableAmount: 12000 })
})

it.each([
  [400, "order.invalid", "invalid"],
  [400, "delivery.unknown-area", "unknown-area"],
  [400, "delivery.pickup-unavailable", "pickup-unavailable"],
  [404, "shop.not-found", "shop-unavailable"],
  [422, "order.payment-method-unavailable", "method-unavailable"],
  [422, "order.idempotency-key-reused", "key-reused"],
  [429, "order.too-many", "too-many"],
  [500, "autre", "failed"],
])("traduit %s %s en %s", async (status, code, reason) => {
  fetchMock.mockResolvedValue(reply(status, { code }))

  expect(await placeOrder(input)).toEqual({ ok: false, reason })
})

it("répond « failed » quand la passerelle est injoignable", async () => {
  fetchMock.mockRejectedValue(new Error("ECONNREFUSED"))

  expect(await placeOrder(input)).toEqual({ ok: false, reason: "failed" })
})

it("refuse une boutique ou un identifiant mal formés sans appeler l'API", async () => {
  expect(await placeOrder({ ...input, slug: "../admin" })).toEqual({ ok: false, reason: "invalid" })
  expect(await placeOrder({ ...input, idempotencyKey: "pas-un-uuid" })).toEqual({ ok: false, reason: "invalid" })
  expect(await quoteCart("../admin", CART, { method: "PICKUP" })).toEqual({ ok: false, reason: "error" })
  expect(fetchMock).not.toHaveBeenCalled()
})

it("calcule le panier avec la commune ou le retrait", async () => {
  fetchMock.mockResolvedValue(reply(200, { cartId: CART, payableAmount: 11500 }))

  await quoteCart("chez-awa", CART, { method: "HOME", area: "Port-Bouët" })
  await quoteCart("chez-awa", CART, { method: "PICKUP" })

  expect(fetchMock.mock.calls[0]![0]).toContain("/validate?area=Port-Bou%C3%ABt")
  expect(fetchMock.mock.calls[0]![1].method).toBe("POST")
  expect(fetchMock.mock.calls[1]![0]).toContain("/validate?pickup=true")
})

it("rend le panier à corriger que la validation refuse", async () => {
  fetchMock.mockResolvedValue(reply(409, { cartId: CART, ready: false, lines: [] }))

  expect(await quoteCart("chez-awa", CART, { method: "PICKUP" })).toEqual({
    ok: true,
    cart: { cartId: CART, ready: false, lines: [] },
  })
})

it("dit pourquoi une commune ou le retrait sont refusés", async () => {
  fetchMock.mockResolvedValueOnce(reply(400, { code: "delivery.unknown-area" }))
  fetchMock.mockResolvedValueOnce(reply(400, { code: "delivery.pickup-unavailable" }))

  expect(await quoteCart("chez-awa", CART, { method: "HOME", area: "Ailleurs" })).toEqual({
    ok: false,
    reason: "unknown-area",
  })
  expect(await quoteCart("chez-awa", CART, { method: "PICKUP" })).toEqual({ ok: false, reason: "pickup-unavailable" })
})

it("transmet l'adresse du visiteur avec la commande et le calcul du panier", async () => {
  fetchMock.mockImplementation(async () => reply(200, { id: "o1" }))

  await placeOrder(input)
  forwardedFor.mockReturnValue("198.51.100.4")
  await quoteCart("chez-awa", CART, { method: "PICKUP" })

  expect(sentHeaders(0)["X-Forwarded-For"]).toBe("203.0.113.7")
  expect(sentHeaders(1)["X-Forwarded-For"]).toBe("198.51.100.4")
})

it("calcule le panier avec le point de retrait et dit pourquoi il est refusé", async () => {
  const point = "7f9619ff-8b86-4011-b42d-00c04fc964ff"
  fetchMock.mockResolvedValueOnce(reply(409, { code: "delivery.pickup-point-required" }))
  fetchMock.mockResolvedValueOnce(reply(409, { code: "delivery.pickup-point-unavailable" }))

  expect(await quoteCart("chez-awa", CART, { method: "PICKUP" })).toEqual({
    ok: false,
    reason: "pickup-point-required",
  })
  expect(await quoteCart("chez-awa", CART, { method: "PICKUP", pickupPointId: point })).toEqual({
    ok: false,
    reason: "pickup-point-unavailable",
  })
  expect(fetchMock.mock.calls[1]![0]).toContain(`/validate?pickup=true&pickupPointId=${point}`)
})

it.each(["pickup-point-required", "pickup-point-unavailable"])("traduit le refus de commande %s", async (reason) => {
  fetchMock.mockResolvedValue(reply(409, { code: `delivery.${reason}` }))

  expect(await placeOrder(input)).toEqual({ ok: false, reason })
})
