import { cn } from "@butiki/ui/lib/utils"
import { useTranslations } from "next-intl"
import type { PublicProduct, PublicShop } from "../lib/storefront"
import { ProductCard, type Template } from "./product-card"

/** Accueil d'une boutique en ligne : bannière, phrase d'accueil, nouveautés. Mise en page selon le modèle. */
export function ShopHome({ shop, products }: { shop: PublicShop; products: PublicProduct[] }) {
  const t = useTranslations("vitrine.shop")
  const template = (shop.template ?? "GENERAL") as Template
  const theme = shop.theme ?? {}
  return (
    <div className="mx-auto flex w-full max-w-7xl flex-col gap-12 px-5 pt-6 md:px-10 md:pt-10">
      <section
        aria-label={t("welcome")}
        className={cn(
          "relative flex min-h-64 flex-col justify-end overflow-hidden rounded-[var(--shop-radius)] p-6 md:min-h-96 md:p-10",
          theme.bannerUrl ? "text-white" : "bg-card",
        )}
      >
        {theme.bannerUrl && (
          <>
            <img
              src={theme.bannerUrl}
              alt=""
              className="absolute inset-0 size-full object-cover"
              fetchPriority="high"
            />
            <span aria-hidden className="absolute inset-0 bg-gradient-to-t from-black/60 to-black/0" />
          </>
        )}
        <div className="relative flex max-w-xl flex-col gap-4">
          <h1 className="text-[2rem] leading-tight font-semibold tracking-tight text-balance md:text-5xl">
            {shop.name}
          </h1>
          {theme.tagline && <p className="text-lg text-pretty opacity-90">{theme.tagline}</p>}
          <a
            href="#nouveautes"
            className="inline-flex h-12 items-center self-start rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white"
          >
            {t("browse")}
          </a>
        </div>
      </section>

      <section aria-labelledby="nouveautes" className="flex flex-col gap-6">
        <h2 id="nouveautes" className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.25rem]">
          {t("newest")}
        </h2>
        {products.length === 0 ? (
          <p className="text-muted-foreground">{t("empty")}</p>
        ) : (
          <ul
            className={cn(
              "grid grid-cols-2 gap-x-3 gap-y-8 md:gap-x-5",
              template === "GROCERY" ? "lg:grid-cols-5" : template === "FASHION" ? "lg:grid-cols-3" : "lg:grid-cols-4",
            )}
          >
            {products.map((p, i) => (
              <li key={p.id}>
                <ProductCard product={p} template={template} priority={i < 2} />
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
