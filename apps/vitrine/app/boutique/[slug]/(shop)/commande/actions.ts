"use server"

import { cookies } from "next/headers"
import type { CartLine, PricedCart } from "../../../../../lib/cart"
import type { PlacedOrder, Reception } from "../../../../../lib/checkout"
import type { PaymentMethod } from "../../../../../lib/payment"
import { visitorFetch } from "../../../../../lib/visitor"

const SLUG = /^[a-z0-9-]{1,63}$/
const UUID = /^[0-9a-f-]{36}$/i
const ACCESS_COOKIE = "butiki_access"
/** Marge avant l'expiration : un jeton qui expire pendant l'envoi serait refusé. */
const TOKEN_MARGIN_SECONDS = 30

export interface DeliveryChoice {
  method: Reception
  area?: string
  pickupPointId?: string
}

export type QuoteResult =
  | { ok: true; cart: PricedCart; promoTooMany?: true }
  | { ok: false; reason: "unknown-area" | "pickup-unavailable" | PickupPointProblem | "error" }

type PickupPointProblem = "pickup-point-required" | "pickup-point-unavailable"

export interface PlaceOrderInput {
  slug: string
  cartId: string
  idempotencyKey: string
  /** Lignes telles que le client les a vues, avec le prix affiché. */
  lines: CartLine[]
  customer: { name: string; phone: string }
  delivery: { method: Reception; area?: string; district?: string; landmark?: string; pickupPointId?: string }
  paymentMethod: PaymentMethod
  expectedPayableAmount: number
  smsMarketingConsent: boolean
  /** Version du libellé de consentement vue par le client ; facultative. */
  smsConsentVersion?: string
  /** Code promo que Commerce a accepté au dernier calcul du panier. */
  promoCode?: string
}

export type PlaceOrderResult =
  | { ok: true; order: PlacedOrder }
  | { ok: false; reason: "cart-changed"; cart?: PricedCart }
  | { ok: false; reason: "total-changed"; payableAmount: number }
  | {
      ok: false
      reason: "promo-rejected"
      promoReason?: string
      minOrderAmount?: number
      /** Le panier recalculé, sans remise. */
      cart?: PricedCart
    }
  | {
      ok: false
      reason:
        | "invalid"
        | "unknown-area"
        | "pickup-unavailable"
        | PickupPointProblem
        | "method-unavailable"
        | "key-reused"
        | "too-many"
        | "shop-unavailable"
        | "failed"
    }

/**
 * Panier validé avec les frais de livraison du choix du client : frais et total à payer de chaque moyen de paiement
 * viennent de Commerce.
 */
export async function quoteCart(
  slug: string,
  cartId: string,
  delivery: DeliveryChoice,
  promo?: string,
): Promise<QuoteResult> {
  if (!SLUG.test(slug) || !UUID.test(cartId)) return { ok: false, reason: "error" }
  const point = delivery.pickupPointId
  const query =
    delivery.method === "PICKUP"
      ? `pickup=true${point && UUID.test(point) ? `&pickupPointId=${point}` : ""}`
      : `area=${encodeURIComponent(delivery.area ?? "")}`
  try {
    const ask = (code?: string) =>
      visitorFetch(
        `/public/shops/${slug}/carts/${cartId}/validate?${query}${code ? `&promo=${encodeURIComponent(code)}` : ""}`,
        { method: "POST" },
      )
    let response = await ask(promo)
    // Trop d'essais de codes (429) : le panier est relu sans code plutôt que de bloquer la commande.
    const promoTooMany = promo !== undefined && response.status === 429
    if (promoTooMany) response = await ask()
    // 409 : le panier est renvoyé avec la ligne à corriger (`ready` faux), sauf refus du point de retrait (`code`).
    let code: string | undefined
    if (response.ok || response.status === 409) {
      const body = (await response.json()) as PricedCart & { code?: string }
      code = body.code
      const cart: PricedCart = body
      if (!code) return promoTooMany ? { ok: true, cart, promoTooMany: true } : { ok: true, cart }
    } else {
      code = (await problem(response)).code
    }
    if (code === "delivery.pickup-point-required") return { ok: false, reason: "pickup-point-required" }
    if (code === "delivery.pickup-point-unavailable") return { ok: false, reason: "pickup-point-unavailable" }
    if (code === "delivery.unknown-area") return { ok: false, reason: "unknown-area" }
    if (code === "delivery.pickup-unavailable") return { ok: false, reason: "pickup-unavailable" }
  } catch {
    // Passerelle injoignable : le client réessaiera.
  }
  return { ok: false, reason: "error" }
}

/**
 * Envoie la commande à Commerce. Le jeton de connexion, s'il y en a un et s'il n'est pas expiré, est transmis
 * pour rattacher la commande au compte ; sinon (ou s'il est refusé) la commande part en invité, avec la même
 * clé d'idempotence. Le jeton n'est jamais journalisé ni renvoyé au navigateur.
 */
export async function placeOrder(input: PlaceOrderInput): Promise<PlaceOrderResult> {
  if (!SLUG.test(input.slug) || !UUID.test(input.cartId) || !UUID.test(input.idempotencyKey)) {
    return { ok: false, reason: "invalid" }
  }
  const body = JSON.stringify({
    shopSlug: input.slug,
    cartId: input.cartId,
    lines: input.lines.map((line) => ({
      productId: line.productId,
      variantId: line.variantId ?? null,
      quantity: line.quantity,
      seenPriceAmount: line.seenPriceAmount,
    })),
    customer: input.customer,
    delivery: input.delivery,
    paymentMethod: input.paymentMethod === "WAVE" ? "WAVE" : "CASH_ON_DELIVERY",
    expectedPayableAmount: input.expectedPayableAmount,
    smsMarketingConsent: input.smsMarketingConsent,
    ...(input.smsMarketingConsent && input.smsConsentVersion ? { smsConsentVersion: input.smsConsentVersion } : {}),
    ...(input.promoCode ? { promoCode: input.promoCode } : {}),
  })
  const send = (token?: string) =>
    visitorFetch(
      "/orders",
      { method: "POST", body },
      {
        "Content-Type": "application/json",
        "Idempotency-Key": input.idempotencyKey,
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
    )
  try {
    const token = usableToken((await cookies()).get(ACCESS_COOKIE)?.value)
    let response = await send(token)
    // Jeton refusé (session fermée entre-temps) : on commande en invité plutôt que de perdre la commande.
    if (response.status === 401 && token) response = await send()
    return await read(response)
  } catch {
    return { ok: false, reason: "failed" }
  }
}

async function read(response: Response): Promise<PlaceOrderResult> {
  if (response.ok) return { ok: true, order: (await response.json()) as PlacedOrder }
  const detail = await problem(response)
  switch (detail.code) {
    case "order.cart-changed":
      return { ok: false, reason: "cart-changed", cart: detail.cart as PricedCart | undefined }
    case "order.total-changed":
      return { ok: false, reason: "total-changed", payableAmount: Number(detail.payableAmount) }
    case "promo.rejected":
      return {
        ok: false,
        reason: "promo-rejected",
        promoReason: typeof detail.reason === "string" ? detail.reason : undefined,
        minOrderAmount: typeof detail.minOrderAmount === "number" ? detail.minOrderAmount : undefined,
        cart: detail.cart as PricedCart | undefined,
      }
    case "promo.too-many":
    case "order.too-many":
      return { ok: false, reason: "too-many" }
    case "order.invalid":
    case "order.idempotency-key-missing":
      return { ok: false, reason: "invalid" }
    case "delivery.unknown-area":
      return { ok: false, reason: "unknown-area" }
    case "delivery.pickup-unavailable":
      return { ok: false, reason: "pickup-unavailable" }
    case "delivery.pickup-point-required":
      return { ok: false, reason: "pickup-point-required" }
    case "delivery.pickup-point-unavailable":
      return { ok: false, reason: "pickup-point-unavailable" }
    case "order.payment-method-unavailable":
      return { ok: false, reason: "method-unavailable" }
    case "order.idempotency-key-reused":
      return { ok: false, reason: "key-reused" }
    case "shop.not-found":
      return { ok: false, reason: "shop-unavailable" }
    default:
      return { ok: false, reason: "failed" }
  }
}

async function problem(response: Response): Promise<{ code?: string; [key: string]: unknown }> {
  try {
    return (await response.json()) as { code?: string }
  } catch {
    return {}
  }
}

/** Le jeton, s'il a la forme d'un JWT et n'est pas expiré (lecture de `exp` seulement, sans le vérifier). */
function usableToken(value: string | undefined) {
  if (!value) return undefined
  const parts = value.split(".")
  if (parts.length !== 3) return undefined
  try {
    const payload = JSON.parse(Buffer.from(parts[1]!, "base64url").toString("utf8")) as { exp?: number }
    return typeof payload.exp === "number" && payload.exp > Date.now() / 1000 + TOKEN_MARGIN_SECONDS ? value : undefined
  } catch {
    return undefined
  }
}
