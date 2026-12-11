"use server"

import type { CartLine, PricedCart } from "../../../../../lib/cart"

const API_URL = process.env.API_URL ?? "http://localhost:8080"
const SLUG = /^[a-z0-9-]{1,63}$/
const UUID = /^[0-9a-f-]{36}$/i

export type CartResult = { ok: true; cart: PricedCart } | { ok: false; cart?: PricedCart }

async function call(slug: string, cartId: string, path: string, init: RequestInit): Promise<CartResult> {
  if (!SLUG.test(slug) || !UUID.test(cartId)) return { ok: false }
  const response = await fetch(`${API_URL}/public/shops/${slug}/carts/${cartId}${path}`, {
    ...init,
    headers: { Accept: "application/json", "Content-Type": "application/json" },
    cache: "no-store",
  })
  // 409 : le panier est renvoyé avec la ligne à corriger.
  if (response.ok || response.status === 409) {
    const cart = (await response.json()) as PricedCart
    return response.ok ? { ok: true, cart } : { ok: false, cart }
  }
  return { ok: false }
}

/** Enregistre le panier complet et le renvoie recalculé (prix et stock du moment). */
export async function saveCart(slug: string, cartId: string, lines: CartLine[]) {
  return call(slug, cartId, "", { method: "PUT", body: JSON.stringify({ lines }) })
}

/** Dernière vérification avant la commande : prix inchangés et stock suffisant. */
export async function validateCart(slug: string, cartId: string) {
  return call(slug, cartId, "/validate", { method: "POST" })
}
