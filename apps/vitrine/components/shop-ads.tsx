import { cn } from "@butiki/ui/lib/utils"
import { useLocale, useTranslations } from "next-intl"
import type { PublicAd, ShopAds } from "../lib/storefront"
import type { PublicProduct, PublicShop } from "../lib/storefront"
import type { Template } from "./product-card"
import { ProductGrid } from "./product-grid"

/** Page visée par une publicité : toujours une page de la boutique, jamais une adresse reçue de l'API. */
export function adHref({ targetType, targetId }: Pick<PublicAd, "targetType" | "targetId">) {
  if (targetType === "SALES") return "/produits?promo=1"
  if (targetType === "CATEGORY" && targetId) return `/produits?categorie=${encodeURIComponent(targetId)}`
  if (targetType === "PRODUCT" && targetId) return `/produits/${encodeURIComponent(targetId)}`
  return "/produits"
}

/** Texte et voile selon l'image : le contraste reste suffisant sur une photo sombre comme sur une claire. */
const tones = {
  DARK: { text: "text-white", veil: "from-black/80 via-black/40 to-black/0" },
  LIGHT: { text: "text-[#1d1d1f]", veil: "from-white/90 via-white/60 to-white/0" },
}

/** Messages du bandeau, en haut de chaque page. Immobiles : rien ne bouge sans que le client l'ait demandé. */
export function Ticker({ messages }: { messages: string[] }) {
  const t = useTranslations("vitrine.ads")
  if (messages.length === 0) return null
  return (
    // Une zone nommée : tout le contenu de la page reste dans un repère pour les lecteurs d'écran.
    <section aria-label={t("ticker")} className="bg-foreground text-background">
      <ul className="flex flex-wrap justify-center gap-x-6 gap-y-1 px-5 py-2 text-center text-xs font-medium">
        {messages.map((message, i) => (
          <li key={i}>{message}</li>
        ))}
      </ul>
    </section>
  )
}

/**
 * Bannières côte à côte, que le client fait glisser ; les points sont des liens vers chacune. Sans script ni
 * défilement automatique.
 */
export function AdCarousel({ slides }: { slides: PublicAd[] }) {
  const t = useTranslations("vitrine.ads")
  const locale = useLocale()
  const day = new Intl.DateTimeFormat(locale, { day: "numeric", month: "long", timeZone: "UTC" })
  return (
    <section aria-label={t("banners")} className="flex flex-col">
      <ul
        // La zone défile : elle doit pouvoir recevoir le focus du clavier.
        tabIndex={0}
        aria-label={t("banners")}
        className="flex snap-x snap-mandatory overflow-x-auto scroll-smooth [scrollbar-width:none] motion-reduce:scroll-auto"
      >
        {slides.map((ad, i) => {
          const tone = tones[ad.tone ?? "DARK"]
          return (
            <li
              key={ad.id}
              id={`banniere-${i + 1}`}
              className="relative flex min-h-[26rem] w-full shrink-0 snap-start flex-col justify-end md:min-h-[32rem]"
            >
              <img
                src={ad.imageUrl}
                srcSet={ad.srcset}
                sizes="100vw"
                alt=""
                loading={i === 0 ? "eager" : "lazy"}
                fetchPriority={i === 0 ? "high" : "low"}
                decoding="async"
                className="absolute inset-0 size-full object-cover"
              />
              <span aria-hidden className={cn("absolute inset-0 bg-gradient-to-t", tone.veil)} />
              <div className={cn("relative mx-auto flex w-full max-w-7xl flex-col gap-3 p-6 md:p-10", tone.text)}>
                <h2 className="max-w-xl text-[2rem] leading-tight font-semibold tracking-tight text-balance md:text-5xl">
                  {ad.title}
                </h2>
                {ad.body && <p className="max-w-xl text-lg text-pretty">{ad.body}</p>}
                <a
                  href={adHref(ad)}
                  className="inline-flex min-h-12 items-center self-start rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white"
                >
                  {ad.cta ?? t("discover")}
                  <span className="sr-only"> ({ad.title})</span>
                </a>
                {ad.endsOn && <p className="text-sm">{t("until", { date: day.format(new Date(ad.endsOn)) })}</p>}
                {ad.terms && <p className="max-w-xl text-xs">{ad.terms}</p>}
              </div>
            </li>
          )
        })}
      </ul>
      {slides.length > 1 && (
        <nav aria-label={t("pick")} className="flex justify-center">
          {slides.map((ad, i) => (
            <a
              key={ad.id}
              href={`#banniere-${i + 1}`}
              aria-label={t("slide", { number: i + 1, total: slides.length })}
              className="grid size-11 place-items-center"
            >
              <span aria-hidden className="size-2.5 rounded-full bg-foreground/50" />
            </a>
          ))}
        </nav>
      )}
    </section>
  )
}

/** Encarts au milieu de l'accueil ; toute la carte est cliquable. */
export function AdTiles({ tiles }: { tiles: PublicAd[] }) {
  const t = useTranslations("vitrine.ads")
  if (tiles.length === 0) return null
  return (
    <section aria-label={t("tiles")}>
      <ul className={cn("grid gap-4", tiles.length > 1 && "md:grid-cols-2")}>
        {tiles.map((ad) => {
          const tone = tones[ad.tone ?? "LIGHT"]
          return (
            <li
              key={ad.id}
              className="relative flex min-h-56 flex-col justify-end overflow-hidden rounded-[var(--shop-radius)] md:min-h-72"
            >
              <img
                src={ad.imageUrl}
                srcSet={ad.srcset}
                sizes={tiles.length > 1 ? "(min-width: 768px) 50vw, 100vw" : "100vw"}
                alt=""
                loading="lazy"
                decoding="async"
                className="absolute inset-0 size-full object-cover"
              />
              <span aria-hidden className={cn("absolute inset-0 bg-gradient-to-t", tone.veil)} />
              <div className={cn("relative flex flex-col gap-1 p-5", tone.text)}>
                <h2 className="text-xl leading-tight font-semibold tracking-tight">
                  <a
                    href={adHref(ad)}
                    className="after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-[var(--shop-color)] focus-visible:after:ring-inset"
                  >
                    {ad.title}
                  </a>
                </h2>
                {ad.body && <p className="text-sm">{ad.body}</p>}
              </div>
            </li>
          )
        })}
      </ul>
    </section>
  )
}

/** Vente flash : les produits au prix barré et la date de fin, sans compte à rebours. */
export function FlashSale({
  ads,
  products,
  shop,
  currency,
}: {
  ads: Pick<ShopAds, "flashSaleEndsAt" | "timeZone">
  products: PublicProduct[]
  shop: PublicShop
  currency: string
}) {
  const t = useTranslations("vitrine.ads")
  const locale = useLocale()
  if (!ads.flashSaleEndsAt || products.length === 0) return null
  const end = new Intl.DateTimeFormat(locale, {
    day: "numeric",
    month: "long",
    hour: "2-digit",
    minute: "2-digit",
    timeZone: ads.timeZone,
  }).format(new Date(ads.flashSaleEndsAt))
  return (
    <section aria-labelledby="vente-flash" className="flex flex-col gap-6">
      <div className="flex flex-col gap-1">
        <h2
          id="vente-flash"
          className="text-[1.75rem] leading-tight font-semibold tracking-tight text-balance md:text-[2.25rem]"
        >
          {t("flashTitle")}
        </h2>
        <p className="text-muted-foreground">{t("until", { date: end })}</p>
      </div>
      <ProductGrid
        products={products.slice(0, 8)}
        template={(shop.template ?? "GENERAL") as Template}
        currency={currency}
        eager={false}
      />
      <a
        href="/produits?promo=1"
        className="inline-flex min-h-11 items-center self-start font-semibold underline underline-offset-4"
      >
        {t("allSales")}
      </a>
    </section>
  )
}
