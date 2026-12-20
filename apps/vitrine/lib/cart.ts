import type { CommerceComponents as components } from "@butiki/api-client"

export type CartLine = components["schemas"]["CartLine"]
export type PricedCart = components["schemas"]["PricedCart"]
export type PricedLine = components["schemas"]["PricedLine"]

/** Ce que le navigateur garde : de quoi afficher le panier hors connexion et le renvoyer ensuite. */
export interface SavedCart {
  cartId: string
  lines: CartLine[]
  /** Dernier calcul de Commerce (prix, stock), affiché tant qu'on ne peut pas recalculer. */
  priced?: PricedCart
  /** Code promo saisi par le client, gardé avec le panier et renvoyé à Commerce, qui seul calcule la remise. */
  promoCode?: string
}

export const MAX_QUANTITY = 99
const storageKey = (slug: string) => `butiki.panier.${slug}`

const sameLine = (a: CartLine, productId: string, variantId?: string) =>
  a.productId === productId && (a.variantId ?? null) === (variantId ?? null)

export function addLine(lines: CartLine[], line: Required<Pick<CartLine, "productId" | "quantity">> & CartLine) {
  const existing = lines.find((l) => sameLine(l, line.productId, line.variantId))
  if (!existing) return [...lines, { ...line, quantity: Math.min(line.quantity, MAX_QUANTITY) }]
  return lines.map((l) =>
    l === existing
      ? {
          ...l,
          quantity: Math.min((l.quantity ?? 0) + line.quantity, MAX_QUANTITY),
          seenPriceAmount: line.seenPriceAmount,
        }
      : l,
  )
}

/** Quantité 0 : la ligne est retirée. */
export function setQuantity(lines: CartLine[], productId: string, variantId: string | undefined, quantity: number) {
  if (quantity <= 0) return lines.filter((l) => !sameLine(l, productId, variantId))
  return lines.map((l) =>
    sameLine(l, productId, variantId) ? { ...l, quantity: Math.min(quantity, MAX_QUANTITY) } : l,
  )
}

/** Le client a vu le nouveau prix : il devient le prix de référence de la ligne. */
export function acceptPrice(lines: CartLine[], productId: string, variantId: string | undefined, price: number) {
  return lines.map((l) => (sameLine(l, productId, variantId) ? { ...l, seenPriceAmount: price } : l))
}

/** Code tel que saisi, sans espaces ; vide si rien n'a été saisi. */
export const cleanPromoCode = (value: string) => value.replace(/\s+/g, "").slice(0, 64)

export function itemCount(lines: CartLine[]) {
  return lines.reduce((sum, l) => sum + (l.quantity ?? 0), 0)
}

export function loadSaved(slug: string): SavedCart {
  try {
    const raw = window.localStorage.getItem(storageKey(slug))
    if (raw) {
      const saved = JSON.parse(raw) as SavedCart
      if (typeof saved.cartId === "string" && Array.isArray(saved.lines)) return saved
    }
  } catch {
    // Stockage indisponible ou contenu illisible : on repart d'un panier vide.
  }
  return { cartId: crypto.randomUUID(), lines: [] }
}

export function storeSaved(slug: string, cart: SavedCart) {
  try {
    window.localStorage.setItem(storageKey(slug), JSON.stringify(cart))
  } catch {
    // Navigation privée pleine : le panier reste en mémoire pour cette visite.
  }
}
