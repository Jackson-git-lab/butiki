import { cn } from "@butiki/ui/lib/utils"
import type { PublicProduct } from "../lib/storefront"
import { ProductCard, type Template } from "./product-card"

/** Grille de produits ; le nombre de colonnes suit le modèle de la boutique. */
export function ProductGrid({
  products,
  template,
  currency,
  eager = true,
}: {
  products: PublicProduct[]
  template: Template
  currency: string
  /** Charge tout de suite les premières photos : à couper pour une grille située plus bas dans la page. */
  eager?: boolean
}) {
  return (
    <ul
      className={cn(
        "grid grid-cols-2 gap-x-3 gap-y-8 md:gap-x-5",
        template === "GROCERY" ? "lg:grid-cols-5" : template === "FASHION" ? "lg:grid-cols-3" : "lg:grid-cols-4",
      )}
    >
      {products.map((p, i) => (
        <li key={p.id}>
          <ProductCard product={p} template={template} currency={currency} priority={eager && i < 2} />
        </li>
      ))}
    </ul>
  )
}
