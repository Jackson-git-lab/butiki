import type { Messages } from "@butiki/i18n"
import { cn } from "@butiki/ui/lib/utils"
import { useLocale, useMessages, useTranslations } from "next-intl"
import { CartLink } from "./cart-link"
import { SearchBox } from "./search-box"
import { Ticker } from "./shop-ads"
import { VerifiedBadge } from "./verified-badge"
import type { CSSProperties, ReactNode } from "react"
import type { PublicShop } from "../lib/storefront"

const DEFAULT_COLOR = "#3a2fa8"

/** Couleur et arrondis du modèle, en variables CSS : tous les composants de la boutique les suivent. */
export function shopStyle(shop: PublicShop): CSSProperties {
  return {
    "--shop-color": shop.theme?.primaryColor ?? DEFAULT_COLOR,
    "--shop-radius": shop.template === "FASHION" ? "0px" : shop.template === "GROCERY" ? "18px" : "12px",
  } as CSSProperties
}

/** En-tête (logo ou nom) et pied de page (contact, À propos, vendeur) de chaque page de la boutique. */
export function ShopFrame({
  shop,
  ticker = [],
  children,
}: {
  shop: PublicShop
  ticker?: string[]
  children: ReactNode
}) {
  const t = useTranslations("vitrine.shop")
  const myData = useTranslations("vitrine.myData")
  const buyer = useTranslations("vitrine.buyer")
  const report = useTranslations("vitrine.report")
  const searchLabels = { ...(useMessages() as Messages).vitrine.search, search: t("search") }
  const locale = useLocale()
  const theme = shop.theme ?? {}
  const contact = theme.contact
  const year = new Date().getFullYear()
  // Élégance : nom au centre et menu à gauche sur grand écran.
  const centered = shop.template === "FASHION"
  return (
    <div style={shopStyle(shop)} data-template={shop.template ?? "GENERAL"} className="flex min-h-svh flex-col">
      <Ticker messages={ticker} />
      <header className="border-b border-border/60">
        {/* Sur téléphone, le menu et la recherche passent sous le nom de la boutique, qui garde toute la largeur. */}
        <div
          className={cn(
            "mx-auto flex w-full max-w-7xl flex-wrap items-center justify-between gap-x-4 gap-y-1 px-5 py-2 md:h-16 md:flex-nowrap md:px-10 md:py-0",
            centered && "md:grid md:h-20 md:grid-cols-[1fr_auto_1fr]",
          )}
        >
          <a
            href="/"
            className={cn(
              "flex min-h-11 min-w-0 flex-1 basis-[calc(100%-4rem)] items-center gap-2.5 font-semibold tracking-tight md:flex-none md:basis-auto",
              centered && "md:order-2",
            )}
          >
            {theme.logoUrl ? (
              <img src={theme.logoUrl} alt="" className="size-9 shrink-0 rounded-md object-cover" />
            ) : (
              <span
                aria-hidden
                className="grid size-9 shrink-0 place-items-center rounded-md bg-[var(--shop-color)] text-white"
              >
                {(shop.name ?? "").slice(0, 1).toUpperCase()}
              </span>
            )}
            <span className="line-clamp-2 min-w-0 text-lg leading-tight break-words">{shop.name}</span>
          </a>
          <nav
            aria-label={t("nav")}
            className={cn(
              "order-3 flex flex-wrap items-center gap-x-4 text-sm md:order-none md:gap-6",
              centered && "md:order-1",
            )}
          >
            <a href="/produits" className="inline-flex min-h-11 items-center hover:underline">
              {t("products")}
            </a>
            {theme.about && (
              <a href="/a-propos" className="inline-flex min-h-11 items-center hover:underline">
                {t("about")}
              </a>
            )}
            <a href="/contact" className="inline-flex min-h-11 items-center hover:underline">
              {t("contact")}
            </a>
          </nav>
          <div
            className={cn(
              "contents md:flex md:shrink-0 md:items-center md:gap-2",
              centered && "md:order-3 md:justify-self-end",
            )}
          >
            <div className="order-4 min-w-40 flex-1 md:order-none md:w-56 md:min-w-0 md:flex-none">
              <SearchBox labels={searchLabels} locale={locale} />
            </div>
            <div className="order-2 md:order-none">
              <CartLink />
            </div>
          </div>
        </div>
      </header>
      <main className="flex-1">{children}</main>
      <footer className="mt-16 border-t border-border/60 bg-card">
        <div className="mx-auto grid w-full max-w-7xl gap-8 px-5 py-10 text-sm md:grid-cols-3 md:px-10">
          <div className="flex flex-col gap-2">
            <p className="font-semibold">{shop.name}</p>
            {theme.tagline && <p className="text-muted-foreground">{theme.tagline}</p>}
          </div>
          {contact && (
            <div className="flex flex-col gap-1.5">
              <p className="font-semibold">{t("contact")}</p>
              {contact.phone && (
                <a
                  href={`tel:${contact.phone.replace(/\s+/g, "")}`}
                  className="inline-flex min-h-11 items-center text-muted-foreground hover:text-foreground"
                >
                  {contact.phone}
                </a>
              )}
              {contact.address && <p className="text-muted-foreground">{contact.address}</p>}
              {contact.hours && <p className="text-muted-foreground">{contact.hours}</p>}
            </div>
          )}
          {theme.about && (
            <div className="flex flex-col gap-1.5">
              <p className="font-semibold">{t("about")}</p>
              <p className="line-clamp-4 text-muted-foreground">{theme.about}</p>
            </div>
          )}
        </div>
        <div className="mx-auto flex w-full max-w-7xl flex-wrap items-center gap-x-4 px-5 pb-8 text-xs text-muted-foreground md:px-10">
          <p>{t("legal", { year, seller: shop.sellerName ?? shop.name ?? "" })}</p>
          {shop.identityVerified && <VerifiedBadge />}
          <a href="/compte" className="inline-flex min-h-11 items-center underline hover:text-foreground">
            {buyer("nav")}
          </a>
          <a href="/mes-donnees" className="inline-flex min-h-11 items-center underline hover:text-foreground">
            {myData("nav")}
          </a>
          <a href="/signaler" className="inline-flex min-h-11 items-center underline hover:text-foreground">
            {report("link")}
          </a>
        </div>
      </footer>
    </div>
  )
}
