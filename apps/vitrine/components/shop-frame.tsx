import { useTranslations } from "next-intl"
import { CartLink } from "./cart-link"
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
export function ShopFrame({ shop, children }: { shop: PublicShop; children: ReactNode }) {
  const t = useTranslations("vitrine.shop")
  const theme = shop.theme ?? {}
  const contact = theme.contact
  const year = new Date().getFullYear()
  return (
    <div style={shopStyle(shop)} className="flex min-h-svh flex-col">
      <header className="border-b border-border/60">
        <div className="mx-auto flex h-16 w-full max-w-7xl items-center justify-between gap-4 px-5 md:px-10">
          <a href="/" className="flex min-w-0 items-center gap-2.5 font-semibold tracking-tight">
            {theme.logoUrl ? (
              <img src={theme.logoUrl} alt="" className="size-9 rounded-md object-cover" />
            ) : (
              <span aria-hidden className="grid size-9 place-items-center rounded-md bg-[var(--shop-color)] text-white">
                {(shop.name ?? "").slice(0, 1).toUpperCase()}
              </span>
            )}
            <span className="truncate text-lg">{shop.name}</span>
          </a>
          <nav aria-label={t("nav")} className="hidden items-center gap-6 text-sm md:flex">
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
          <div className="flex shrink-0 items-center gap-2">
            <form action="/produits" role="search" className="w-28 sm:w-56">
              <label htmlFor="shop-search" className="sr-only">
                {t("search")}
              </label>
              <input
                id="shop-search"
                name="q"
                type="search"
                placeholder={t("search")}
                className="h-10 w-full rounded-full border border-input bg-card px-4 text-base outline-none focus-visible:border-[var(--shop-color)] focus-visible:ring-2 focus-visible:ring-[var(--shop-color)]/30 md:text-sm"
              />
            </form>
            <CartLink />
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
        <p className="mx-auto w-full max-w-7xl px-5 pb-8 text-xs text-muted-foreground md:px-10">
          {t("legal", { year, seller: shop.sellerName ?? shop.name ?? "" })}
        </p>
      </footer>
    </div>
  )
}
