"use server"

import type { CartLine, PricedCart } from "../../../../../lib/cart"
import { visitorFetch } from "../../../../../lib/visitor"

const SLUG = /^[a-z0-9-]{1,63}$/
const UUID = /^[0-9a-f-]{36}$/i

/** `promoTooMany` : trop de codes essayés (429) ; le panier est alors rendu sans code. */
export type CartResult =
  { ok: true; cart: PricedCart; promoTooMany?: true } | { ok: false; cart?: PricedCart; promoTooMany?: true }

const withPromo = (path: string, promo?: string) =>
  promo ? `${path}${path.includes("?") ? "&" : "?"}promo=${encodeURIComponent(promo)}` : path

async function call(slug: string, cartId: string, path: string, init: RequestInit): Promise<CartResult> {
  if (!SLUG.test(slug) || !UUID.test(cartId)) return { ok: false }
  const response = await visitorFetch(`/public/shops/${slug}/carts/${cartId}${path}`, init, {
    "Content-Type": "application/json",
  })
  // 409 : le panier est renvoyé avec la ligne à corriger.
  if (response.ok || response.status === 409) {
    const cart = (await response.json()) as PricedCart
    return response.ok ? { ok: true, cart } : { ok: false, cart }
  }
  if (response.status === 429) {
    // Seul le refus des codes promo se dit au client ; les autres 429 laissent le panier tel quel.
    const problem = (await response.json().catch(() => null)) as { code?: string } | null
    return problem?.code === "promo.too-many" ? { ok: false, promoTooMany: true } : { ok: false }
  }
  return { ok: false }
}

/**
 * Enregistre le panier complet et le renvoie recalculé (prix et stock du moment). Avec un code promo, le panier
 * est relu avec le code : Commerce rend la remise, ou le motif du refus.
 */
export async function saveCart(slug: string, cartId: string, lines: CartLine[], promo?: string) {
  const saved = await call(slug, cartId, "", { method: "PUT", body: JSON.stringify({ lines }) })
  if (!promo || !saved.ok || lines.length === 0) return saved
  const priced = await call(slug, cartId, withPromo("", promo), { method: "GET" })
  if (priced.ok) return priced
  // Trop d'essais de codes : le panier enregistré reste valable, sans remise.
  return priced.promoTooMany ? { ...saved, promoTooMany: true as const } : saved
}

/** Dernière vérification avant la commande : prix inchangés et stock suffisant. */
export async function validateCart(slug: string, cartId: string, promo?: string) {
  return call(slug, cartId, withPromo("/validate", promo), { method: "POST" })
}
