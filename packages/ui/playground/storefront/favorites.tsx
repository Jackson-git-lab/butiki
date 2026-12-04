import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { FavouriteIcon } from "@hugeicons/core-free-icons"

import { products, type ExampleProduct } from "../data"
import { useProto } from "../store"
import { collectionHref, StoreFrame } from "./frame"
import { ProductCard, QuickView, RecentlyViewed } from "./cards"

/** Favoris du client : gardés sur cet appareil, sans compte obligatoire. */
export function FavoritesPage() {
  const { favorites, template } = useProto()
  const [quick, setQuick] = useState<ExampleProduct | null>(null)
  const items = favorites.map((id) => products.find((p) => p.id === id)).filter((p): p is ExampleProduct => !!p && p.status === "actif")
  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-7xl flex-col gap-8 px-5 pt-8 md:px-10 md:pt-12">
        <div className="flex flex-col gap-2">
          <h1 className="sf-display text-[2.25rem] leading-tight md:text-[3rem]">Mes favoris</h1>
          <p className="text-muted-foreground" aria-live="polite">
            {items.length ? `${items.length} produit${items.length > 1 ? "s" : ""} gardé${items.length > 1 ? "s" : ""} sur cet appareil.` : "Gardez ici les produits qui vous plaisent pour les retrouver plus tard."}
          </p>
        </div>
        {items.length ? (
          <ul className="grid grid-cols-2 gap-x-3 gap-y-8 md:gap-x-5 lg:grid-cols-4">
            {items.map((p) => (
              <li key={p.id}>
                <ProductCard product={p} template={template} onQuickView={setQuick} />
              </li>
            ))}
          </ul>
        ) : (
          <div className="sf-r flex flex-col items-center gap-4 bg-card px-6 py-16 text-center shadow-card">
            <span className="grid size-14 place-items-center rounded-full bg-muted">
              <HugeiconsIcon icon={FavouriteIcon} strokeWidth={1.7} className="size-7" />
            </span>
            <p className="max-w-sm text-pretty text-muted-foreground">Touchez le cœur sur un produit pour l’ajouter à vos favoris.</p>
            <a href={collectionHref()} className="sf-btn-r inline-flex h-12 items-center bg-foreground px-6 font-semibold text-background">Parcourir la boutique</a>
          </div>
        )}
        <div className="mt-8">
          <RecentlyViewed template={template} onQuickView={setQuick} />
        </div>
      </div>
      <QuickView product={quick} template={template} onClose={() => setQuick(null)} />
    </StoreFrame>
  )
}
