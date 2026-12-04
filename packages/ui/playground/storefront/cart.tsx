import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Cancel01Icon, DiscountTagIcon, ShoppingBag02Icon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { formatFCFA } from "../../src/lib/utils"
import { cartCount, setLineQty, setProto, useProto } from "../store"
import { FreeShippingMeter, NB, StoreFrame, StoreTitle } from "./frame"
import { cartSubtotal, checkPromo, optionText, productOf, Stepper, useTotals } from "./lib"

export { cartSubtotal, optionText, productOf }

/** Panier : modifier les quantités, voir le total, passer commande. */
export function CartPage() {
  const { cart } = useProto()
  const subtotal = cartSubtotal(cart)
  const count = cartCount(cart)
  const t = useTotals({ name: "", phone: "", mode: "livraison", city: "", area: "", landmark: "" })

  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-5xl flex-col gap-6 px-4 pt-5 pb-36 md:px-8 md:pt-10 md:pb-16">
        <StoreTitle back={{ href: "#/boutique", label: "Continuer mes achats" }}>Panier</StoreTitle>

        {cart.length === 0 ? (
          <div className="flex flex-col items-center gap-3 rounded-3xl bg-card px-6 py-16 text-center shadow-card">
            <HugeiconsIcon icon={ShoppingBag02Icon} strokeWidth={1.6} className="size-10 text-muted-foreground" />
            <p className="text-lg font-medium">Votre panier est vide</p>
            <p className="max-w-xs text-muted-foreground">Ajoutez un produit depuis sa page, il apparaîtra ici.</p>
            <Button asChild className="mt-2 h-11 rounded-full px-6">
              <a href="#/boutique/collection">Voir les produits</a>
            </Button>
          </div>
        ) : (
          <div className="grid grid-cols-[minmax(0,1fr)] gap-6 md:grid-cols-[minmax(0,1fr)_340px] md:items-start">
            <ul className="overflow-hidden rounded-2xl bg-card shadow-card">
              {cart.map((l) => {
                const p = productOf(l)
                return (
                  <li key={l.key} className="flex gap-3 border-b border-border/70 p-3 last:border-0 md:gap-4 md:p-4">
                    <a href={`#/boutique/produit/${p.id}`} tabIndex={-1} aria-label={p.name} className="shrink-0 rounded-xl focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
                      <img src={p.images[0]?.src} alt="" width={96} height={96} className="size-20 rounded-xl bg-muted object-cover md:size-24" />
                    </a>
                    <div className="flex min-w-0 flex-1 flex-col gap-2">
                      <div className="flex items-start justify-between gap-3">
                        <div className="min-w-0">
                          <a href={`#/boutique/produit/${p.id}`} className="leading-snug font-medium hover:underline">{p.name}</a>
                          {optionText(l) && <p className="text-sm text-muted-foreground">{optionText(l)}</p>}
                        </div>
                        <span className="shrink-0 font-medium tabular">{formatFCFA(p.price * l.qty)}</span>
                      </div>
                      <div className="flex items-center justify-between gap-3">
                        <Stepper value={l.qty} max={p.stock} label={p.name} onChange={(v) => setLineQty(l.key, v)} />
                        {l.qty >= p.stock && <span className="text-xs text-muted-foreground">Stock maximum</span>}
                      </div>
                    </div>
                  </li>
                )
              })}
            </ul>

            <section aria-label="Récapitulatif" className="flex flex-col gap-3 rounded-2xl bg-card p-5 shadow-card md:sticky md:top-20">
              <FreeShippingMeter subtotal={subtotal} />
              <dl className="flex flex-col gap-2 border-t border-border/70 pt-3 text-sm">
                <div className="flex justify-between">
                  <dt className="text-muted-foreground">Articles ({count})</dt>
                  <dd className="tabular">{formatFCFA(subtotal)}</dd>
                </div>
                <div className="flex justify-between">
                  <dt className="text-muted-foreground">Livraison</dt>
                  <dd className="text-muted-foreground">À l’étape suivante</dd>
                </div>
                {t.promo && (
                  <div className="flex justify-between text-success">
                    <dt>Code {t.promo.code}</dt>
                    <dd className="tabular">{t.promo.kind === "livraison" ? "Livraison offerte" : `−${formatFCFA(t.discount)}`}</dd>
                  </div>
                )}
              </dl>
              <PromoField />
              <div className="flex items-baseline justify-between border-t border-border/70 pt-3">
                <span className="font-medium">Sous-total</span>
                <span className="text-xl font-semibold tabular">{formatFCFA(subtotal - (t.promo?.kind === "livraison" ? 0 : t.discount))}</span>
              </div>
              <Button asChild size="lg" className="hidden h-12 rounded-full text-base md:inline-flex">
                <a href="#/boutique/commande">Commander</a>
              </Button>
              <p className="text-xs text-muted-foreground">Paiement à l’étape suivante{NB}: vous ne payez rien maintenant.</p>
            </section>
          </div>
        )}
      </div>

      {cart.length > 0 && (
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-border/60 bg-background/85 px-4 pt-3 pb-[calc(0.75rem+env(safe-area-inset-bottom))] backdrop-blur-xl md:hidden">
          <Button asChild size="lg" className="h-12 w-full rounded-full text-base">
            <a href="#/boutique/commande">Commander pour {formatFCFA(subtotal - (t.promo?.kind === "livraison" ? 0 : t.discount))}</a>
          </Button>
        </div>
      )}
    </StoreFrame>
  )
}

/** Saisie d'un code promo dans le panier. */
function PromoField() {
  const proto = useProto()
  const [code, setCode] = useState("")
  const [error, setError] = useState<string | null>(null)
  if (proto.promo)
    return (
      <div className="flex items-center gap-2 rounded-xl bg-success-soft px-3 py-2 text-sm text-success">
        <HugeiconsIcon icon={DiscountTagIcon} strokeWidth={2} className="size-4 shrink-0" />
        <span className="flex-1 font-medium">{proto.promo} appliqué</span>
        <button
          type="button"
          onClick={() => setProto({ promo: null })}
          aria-label={`Retirer le code ${proto.promo}`}
          className="-mr-1.5 grid size-8 place-items-center rounded-full hover:bg-success/10 focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
        >
          <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-4" />
        </button>
      </div>
    )
  return (
    <form
      noValidate
      className="flex flex-col gap-1.5"
      onSubmit={(e) => {
        e.preventDefault()
        const r = checkPromo(code, proto.promos, cartSubtotal(proto.cart))
        if (r.ok) {
          setProto({ promo: r.promo.code })
          setError(null)
          setCode("")
        } else setError(r.error)
      }}
    >
      <label htmlFor="promo" className="text-sm font-medium">Code promo</label>
      <div className="flex gap-2">
        <input
          id="promo"
          value={code}
          onChange={(e) => {
            setCode(e.target.value.toUpperCase())
            setError(null)
          }}
          autoComplete="off"
          autoCapitalize="characters"
          aria-invalid={!!error || undefined}
          aria-describedby={error ? "promo-error" : undefined}
          placeholder="Votre code"
          className="h-11 min-w-0 flex-1 rounded-full bg-background px-4 text-base uppercase shadow-[inset_0_0_0_1px_var(--border)] outline-none placeholder:normal-case placeholder:text-muted-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 aria-invalid:shadow-[inset_0_0_0_1px_var(--danger)] md:h-10 md:text-sm"
        />
        <Button type="submit" variant="outline" className="h-11 rounded-full px-4 md:h-10" disabled={!code.trim()}>Appliquer</Button>
      </div>
      {error && <p id="promo-error" role="alert" className="text-sm text-danger">{error}</p>}
    </form>
  )
}
