import { cn, formatMoney } from "@butiki/ui/lib/utils"
import { useTranslations } from "next-intl"
import type { PublicProduct } from "../lib/storefront"

export type Template = "FASHION" | "GROCERY" | "GENERAL"

/** Carte produit : photo (srcset), nom, prix et prix barré, état du stock. */
export function ProductCard({
  product,
  template,
  currency,
  priority = false,
}: {
  product: PublicProduct
  template: Template
  currency: string
  priority?: boolean
}) {
  const t = useTranslations("vitrine.shop")
  const image = product.images?.[0]
  const portrait = template === "FASHION"
  const onSale = product.compareAtAmount != null && product.compareAtAmount > (product.priceAmount ?? 0)
  return (
    <article className="group relative flex flex-col gap-3">
      <div
        className={cn(
          "relative overflow-hidden rounded-[var(--shop-radius)] bg-[#f3f2ef]",
          portrait ? "aspect-[4/5]" : "aspect-square",
        )}
      >
        {image ? (
          <img
            src={image.url}
            srcSet={image.srcset}
            sizes="(min-width: 1024px) 25vw, 50vw"
            alt=""
            loading={priority ? "eager" : "lazy"}
            decoding="async"
            className={cn(
              "size-full object-cover transition-transform duration-700 group-hover:scale-[1.03] motion-reduce:transition-none",
              !product.inStock && "opacity-60",
            )}
          />
        ) : null}
        {!product.inStock ? (
          <span className="absolute top-2.5 left-2.5 rounded-full bg-background/95 px-2.5 py-1 text-xs font-semibold">
            {t("soldOut")}
          </span>
        ) : onSale ? (
          <span className="absolute top-2.5 left-2.5 rounded-full bg-[var(--shop-color)] px-2.5 py-1 text-xs font-semibold text-white">
            {t("onSale")}
          </span>
        ) : null}
      </div>
      <div className="flex flex-col gap-1">
        <a
          href={`/produits/${product.id}`}
          className={cn(
            "leading-snug after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:rounded-[var(--shop-radius)] focus-visible:after:ring-2 focus-visible:after:ring-[var(--shop-color)]",
            portrait ? "text-[0.9375rem]" : "text-[0.9375rem] font-semibold",
          )}
        >
          {product.name}
        </a>
        <p className="flex flex-wrap items-baseline gap-x-2 text-sm tabular-nums">
          <span className="font-medium">{formatMoney(product.priceAmount ?? 0, currency)}</span>
          {onSale && (
            <s className="text-[0.8125rem] text-muted-foreground">
              <span className="sr-only">{t("priceBefore")}</span>
              {formatMoney(product.compareAtAmount!, currency)}
            </s>
          )}
        </p>
        {product.inStock && product.lowStock && (
          <span className="text-xs font-medium text-warning">{t("lowStock")}</span>
        )}
      </div>
    </article>
  )
}
