import { cn } from "@butiki/ui/lib/utils"
import { useTranslations } from "next-intl"
import { shopMarket } from "../lib/market"
import type { PublicProduct, PublicShop, ShopAds } from "../lib/storefront"
import { AdCarousel, AdTiles, FlashSale } from "./shop-ads"
import type { Template } from "./product-card"
import { ProductGrid } from "./product-grid"

/**
 * Accueil d'une boutique en ligne. Élégance : bannière plein écran et titres de magazine. Galerie : panneau clair,
 * sélection puis promotions. Marché : bannière arrondie et nouveautés. Les bannières publicitaires, s'il y en a,
 * remplacent l'image d'accueil.
 */
export function ShopHome({
  shop,
  products,
  ads,
  flashProducts = [],
}: {
  shop: PublicShop
  products: PublicProduct[]
  ads?: ShopAds
  flashProducts?: PublicProduct[]
}) {
  const t = useTranslations("vitrine.shop")
  const template = (shop.template ?? "GENERAL") as Template
  const about = shop.theme?.about
  const currency = shopMarket(shop).currency
  const fashion = template === "FASHION"
  const gallery = template === "GENERAL"
  const slides = ads?.slides ?? []
  const flash = Boolean(ads?.flashSaleEndsAt) && flashProducts.length > 0
  const onSale =
    gallery && !flash ? products.filter((p) => (p.compareAtAmount ?? 0) > (p.priceAmount ?? 0)).slice(0, 8) : []

  return (
    <div className="flex flex-col gap-12">
      {slides.length > 0 ? (
        <>
          <h1 className="sr-only">{shop.name}</h1>
          <AdCarousel slides={slides} />
        </>
      ) : (
        <Hero shop={shop} template={template} />
      )}

      <div className={cn("mx-auto flex w-full max-w-7xl flex-col px-5 md:px-10", fashion ? "gap-20" : "gap-12")}>
        {ads && <FlashSale ads={ads} products={flashProducts} shop={shop} currency={currency} />}

        <section aria-labelledby="nouveautes" className="flex flex-col gap-6">
          <SectionTitle id="nouveautes">{t(fashion ? "collection" : "newest")}</SectionTitle>
          {products.length === 0 ? (
            <p className="text-muted-foreground">{t("empty")}</p>
          ) : (
            <ProductGrid products={products} template={template} currency={currency} />
          )}
        </section>

        <AdTiles tiles={ads?.tiles ?? []} />

        {onSale.length > 0 && (
          <section aria-labelledby="promotions" className="flex flex-col gap-6">
            <SectionTitle id="promotions">{t("sales")}</SectionTitle>
            <ProductGrid products={onSale} template={template} currency={currency} eager={false} />
          </section>
        )}

        {(fashion || gallery) && about && (
          <section
            aria-labelledby="histoire"
            className={cn(
              "flex flex-col items-start gap-4",
              fashion ? "border-y border-border/70 py-12 md:py-20" : "rounded-3xl bg-card p-6 md:p-14",
            )}
          >
            <SectionTitle id="histoire">{t("story")}</SectionTitle>
            <p className="line-clamp-5 max-w-2xl text-pretty text-muted-foreground md:text-lg">{about}</p>
            <a
              href="/a-propos"
              className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4"
            >
              {t("readMore")}
            </a>
          </section>
        )}

        {(fashion || gallery) && (
          <section
            aria-labelledby="question"
            className={cn(
              "flex flex-col items-center gap-3 px-6 py-12 text-center",
              fashion ? "border border-border/70" : "rounded-3xl bg-card",
            )}
          >
            <SectionTitle id="question">{t("askTitle")}</SectionTitle>
            <p className="max-w-md text-pretty text-muted-foreground">{t("askText")}</p>
            <a
              href="/contact"
              className="inline-flex h-12 items-center rounded-[var(--shop-radius)] bg-foreground px-6 font-semibold text-background"
            >
              {t("askCta")}
            </a>
          </section>
        )}
      </div>
    </div>
  )
}

function SectionTitle({ id, children }: { id: string; children: string }) {
  return (
    <h2 id={id} className="text-[1.75rem] leading-tight font-semibold tracking-tight text-balance md:text-[2.25rem]">
      {children}
    </h2>
  )
}

function Hero({ shop, template }: { shop: PublicShop; template: Template }) {
  const t = useTranslations("vitrine.shop")
  const { bannerUrl, tagline } = shop.theme ?? {}
  const gallery = template === "GENERAL"
  // En Galerie, l'image est à côté du texte : celui-ci reste lisible sans voile sombre.
  const overImage = Boolean(bannerUrl) && !gallery
  const image = bannerUrl && (
    <img
      src={bannerUrl}
      alt=""
      className={cn(
        "object-cover",
        gallery ? "aspect-[4/3] w-full md:order-2 md:aspect-auto md:h-full" : "absolute inset-0 size-full",
      )}
      fetchPriority="high"
    />
  )
  return (
    <section
      aria-label={t("welcome")}
      className={cn(
        "relative overflow-hidden",
        template === "FASHION" && "flex min-h-[70svh] flex-col justify-end",
        template === "GROCERY" &&
          "mx-5 mt-6 flex min-h-64 max-w-[75rem] flex-col justify-end rounded-[var(--shop-radius)] md:mx-10 md:mt-10 md:min-h-96 xl:mx-auto xl:w-full",
        gallery && "mx-5 mt-4 grid max-w-[75rem] rounded-3xl md:mx-10 md:mt-6 md:min-h-[30rem] xl:mx-auto xl:w-full",
        gallery && bannerUrl && "md:grid-cols-2",
        overImage ? "text-white" : gallery ? "bg-[#efeeea] text-[#1d1d1f]" : "bg-card",
      )}
    >
      {image}
      {overImage && <span aria-hidden className="absolute inset-0 bg-gradient-to-t from-black/70 to-black/0" />}
      <div
        className={cn(
          "relative flex flex-col gap-4 p-6 md:p-10",
          gallery ? "justify-center md:p-14" : "mx-auto w-full max-w-7xl",
        )}
      >
        <h1
          className={cn(
            "max-w-xl text-[2rem] leading-tight font-semibold tracking-tight text-balance md:text-5xl",
            template === "FASHION" && "text-[2.5rem] md:text-7xl",
          )}
        >
          {shop.name}
        </h1>
        {tagline && <p className="max-w-xl text-lg text-pretty opacity-90">{tagline}</p>}
        <a
          href="#nouveautes"
          className="inline-flex h-12 items-center self-start rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white"
        >
          {t("browse")}
        </a>
      </div>
    </section>
  )
}
