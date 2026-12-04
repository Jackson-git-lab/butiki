import { HugeiconsIcon } from "@hugeicons/react"
import { Delete02Icon, MinusSignIcon, PlusSignIcon } from "@hugeicons/core-free-icons"

import { formatMoney } from "../../src/lib/utils"
import { products, promoDiscount, shippingFor, type PromoCode } from "../data"
import { useProto, type CartLine, type Delivery } from "../store"

export const productOf = (l: CartLine) => products.find((p) => p.id === l.productId)!
export const cartSubtotal = (cart: CartLine[]) => cart.reduce((s, l) => s + productOf(l).price * l.qty, 0)
export const optionText = (l: CartLine) => Object.values(l.options).join(", ")

export function Stepper({ value, max, onChange, label }: { value: number; max: number; onChange: (v: number) => void; label: string }) {
  const btn =
    "grid size-11 place-items-center rounded-full hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:text-muted-foreground/50 disabled:hover:bg-transparent md:size-9"
  return (
    <div role="group" aria-label={`Quantité de ${label}`} className="inline-flex items-center rounded-full bg-background shadow-[inset_0_0_0_1px_var(--border)]">
      <button type="button" className={btn} onClick={() => onChange(value - 1)} aria-label={value === 1 ? `Retirer ${label} du panier` : "Retirer un"}>
        <HugeiconsIcon icon={value === 1 ? Delete02Icon : MinusSignIcon} strokeWidth={2} className="size-4" />
      </button>
      <output aria-live="polite" className="w-7 text-center text-sm font-medium tabular">{value}</output>
      <button type="button" className={btn} onClick={() => onChange(value + 1)} disabled={value >= max} aria-label="Ajouter un">
        <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} className="size-4" />
      </button>
    </div>
  )
}


/* ------------------------------ Totaux de commande ------------------------------ */


/** Résultat de la saisie d'un code promo. */
export function checkPromo(code: string, promos: PromoCode[], subtotal: number): { ok: true; promo: PromoCode } | { ok: false; error: string } {
  const p = promos.find((x) => x.code === code.trim().toUpperCase())
  if (!p) return { ok: false, error: "Ce code n’existe pas. Vérifiez l’orthographe." }
  if (!p.active) return { ok: false, error: "Ce code n’est plus valable." }
  if (p.limit != null && p.uses >= p.limit) return { ok: false, error: "Ce code a atteint son nombre d’utilisations." }
  if (subtotal < p.minimum) return { ok: false, error: `Ce code s’applique dès ${formatMoney(p.minimum)} d’articles.` }
  return { ok: true, promo: p }
}

/** Sous-total, livraison, remise et total, calculés au même endroit pour le panier, la commande et le paiement. */
export function useTotals(delivery?: Delivery | null) {
  const proto = useProto()
  const subtotal = cartSubtotal(proto.cart)
  const shipping =
    delivery == null ? null : delivery.mode === "retrait" ? 0 : shippingFor(subtotal, delivery.city || undefined, proto.zones, proto.freeFrom)
  const promo = proto.promo ? proto.promos.find((p) => p.code === proto.promo) ?? null : null
  const disc = promo ? promoDiscount(promo, subtotal, shipping ?? 0) : null
  const discount = disc?.amount ?? 0
  return { subtotal, shipping, promo: disc ? promo : null, discountLabel: disc?.label ?? "", discount, total: subtotal + (shipping ?? 0) - discount }
}
