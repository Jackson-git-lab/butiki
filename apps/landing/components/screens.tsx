// Aperçus illustrés des boutiques : des images d'exemple, jamais de chiffres ni de témoignages.
import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { cn, formatMoney } from "@butiki/ui/lib/utils"
import {
  CheckmarkCircle02Icon,
  CreditCardIcon,
  DeliveryTruck01Icon,
  ShoppingBag02Icon,
  Wallet01Icon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import type { ReactNode } from "react"
import { photos, products, type ProductKey } from "../lib/images"
import { fill } from "../lib/text"
import { Soon } from "./soon"

export type TemplateId = "fashion" | "grocery" | "general"
export const TEMPLATE_IDS: TemplateId[] = ["fashion", "grocery", "general"]

export const price = (amount: number) => formatMoney(amount, "XOF")

/** Fenêtre de navigateur neutre : l'attention reste sur la boutique. */
export function Browser({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <div
      className={cn(
        "overflow-hidden rounded-[14px] bg-white shadow-[0_0_0_1px_rgb(0_0_0/0.06),0_40px_100px_-30px_rgb(0_0_0/0.45)] dark:shadow-[0_0_0_1px_rgb(255_255_255/0.08),0_40px_100px_-30px_rgb(0_0_0/0.9)]",
        className,
      )}
    >
      <div className="flex h-8 items-center gap-1.5 border-b border-black/5 bg-[#f6f6f6] px-3">
        {[0, 1, 2].map((i) => (
          <span key={i} className="size-2.5 rounded-full bg-black/12" />
        ))}
        <span className="mx-auto rounded-md bg-white px-10 py-0.5 text-[10px] text-[#55555a] tabular">
          exemple.butiki.ci
        </span>
      </div>
      {children}
    </div>
  )
}

export function Phone({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <div
      className={cn(
        "relative overflow-hidden rounded-[2.2rem] border-[7px] border-[#1d1d1f] bg-white shadow-[0_30px_80px_-20px_rgb(0_0_0/0.5)] dark:border-[#3a3a3c]",
        className,
      )}
    >
      <div aria-hidden className="absolute top-1.5 left-1/2 z-10 h-4 w-16 -translate-x-1/2 rounded-full bg-[#1d1d1f]" />
      {children}
    </div>
  )
}

const SCREENS: Record<TemplateId, { image: string; dark: boolean; items: ProductKey[] }> = {
  fashion: { image: photos.heroFashion, dark: true, items: ["bag", "dress", "shea", "necklace"] },
  grocery: { image: photos.heroGrocery, dark: false, items: ["candle", "coffee", "bissap", "soap"] },
  general: { image: photos.heroGeneral, dark: false, items: ["basket", "cushion", "honey", "bracelet"] },
}

/** Accueil d'une boutique d'exemple, dans la police et la mise en page de chaque modèle. */
export function StoreScreen({
  locale,
  template,
  compact,
}: {
  locale: Locale
  template: TemplateId
  compact?: boolean
}) {
  const t = siteMessages[locale].home.screens
  const { image, dark, items } = SCREENS[template]
  return (
    <div className="sf bg-white text-[#1d1d1f]" data-template={template} aria-hidden>
      <div
        className={cn(
          "flex items-center justify-between px-4",
          compact ? "pt-7 pb-2" : "py-2.5",
          template === "fashion" && "justify-center",
        )}
      >
        <span className={cn("sf-display", compact ? "text-[13px]" : "text-[15px]")}>{t.shopName}</span>
        {template !== "fashion" && <HugeiconsIcon icon={ShoppingBag02Icon} strokeWidth={1.7} className="size-4" />}
      </div>
      <div
        className={cn(
          "relative overflow-hidden",
          compact ? "h-36 md:h-44" : "h-[210px] md:h-[250px]",
          template !== "fashion" && "sf-r mx-3",
        )}
      >
        <img src={image} alt="" loading="lazy" className="absolute inset-0 size-full object-cover object-[70%_50%]" />
        <div
          className={cn(
            "absolute inset-0",
            dark ? "bg-gradient-to-r from-black/60 to-transparent" : "bg-gradient-to-r from-white/80 to-transparent",
          )}
        />
        <div
          className={cn(
            "absolute bottom-0 left-0 flex flex-col gap-2",
            compact ? "max-w-[78%] p-3" : "max-w-[65%] p-4",
            dark ? "text-white" : "text-[#1d1d1f]",
          )}
        >
          <span
            className={cn(
              "sf-display leading-[1.05]",
              compact ? "text-[11px] md:text-[13px]" : "text-[22px] md:text-[28px]",
            )}
          >
            {t.headlines[template]}
          </span>
          <span
            className={cn(
              "sf-btn-r self-start px-3 py-1.5 text-[10px] font-semibold",
              dark ? "bg-white text-[#1d1d1f]" : "bg-[#1d1d1f] text-white",
            )}
          >
            {t.discover}
          </span>
        </div>
      </div>
      <div className={cn("grid gap-2 p-3", compact ? "grid-cols-2" : "grid-cols-4")}>
        {items.slice(0, compact ? 2 : 4).map((key) => (
          <div key={key} className="flex min-w-0 flex-col gap-1">
            <img
              src={products[key].image}
              alt=""
              loading="lazy"
              className={cn(
                "sf-card-r w-full bg-[#f1eeea] object-cover",
                template === "fashion" ? "aspect-[4/5]" : "aspect-square",
              )}
            />
            <span className="truncate text-[10px] font-medium">{t.products[key]}</span>
            <span className="text-[10px] tabular">{price(products[key].price)}</span>
          </div>
        ))}
      </div>
    </div>
  )
}

/** Scène d'ouverture : la même boutique sur ordinateur et sur téléphone. */
export function HeroStage({ locale }: { locale: Locale }) {
  const t = siteMessages[locale].home.scene
  return (
    <figure className="relative mx-auto w-full max-w-5xl px-2">
      <div className="hero-rise">
        <Browser className="w-[92%] md:w-[80%]">
          <StoreScreen locale={locale} template="fashion" />
        </Browser>
      </div>
      <div className="hero-rise-late absolute -right-1 -bottom-16 w-[44%] max-w-[210px] md:right-0 md:-bottom-14 md:w-[30%]">
        <Phone>
          <StoreScreen locale={locale} template="grocery" compact />
        </Phone>
      </div>
      <div
        aria-hidden
        className="hero-toast absolute bottom-14 left-0 hidden items-center gap-3 rounded-2xl bg-white p-3 pr-5 text-[#1d1d1f] shadow-[0_18px_50px_-12px_rgb(0_0_0/0.35)] ring-1 ring-black/5 sm:flex md:bottom-16 md:-left-4"
      >
        <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-[#e8f5ec] text-[#1a7f37]">
          <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-5" />
        </span>
        <span className="flex flex-col">
          <span className="text-[13px] font-semibold">{t.toastTitle}</span>
          <span className="text-[12px] text-[#5f5f64] tabular">{fill(t.toastText, { amount: price(15000) })}</span>
        </span>
      </div>
      <figcaption className="mt-24 pr-[44%] text-left text-xs text-muted-foreground md:mt-5 md:pr-[30%]">
        {t.caption}
      </figcaption>
    </figure>
  )
}

/** Écran de paiement vu par le client : seul le paiement à la livraison est ouvert. */
export function CheckoutCard({ locale }: { locale: Locale }) {
  const { home, common } = siteMessages[locale]
  const { checkout: t, methods } = home.payments
  const options = [
    { icon: DeliveryTruck01Icon, name: methods.cod.name, text: t.cod, soon: false },
    { icon: Wallet01Icon, name: methods.wave.name, text: t.wave, soon: true },
    { icon: CreditCardIcon, name: methods.card.name, text: t.card, soon: true },
  ]
  return (
    <div
      aria-hidden
      className="mx-auto w-full max-w-sm rounded-[1.75rem] bg-white p-5 text-[#1d1d1f] shadow-[0_40px_100px_-30px_rgb(0_0_0/0.4)] ring-1 ring-black/5"
    >
      <p className="text-[13px] font-semibold">{t.title}</p>
      <div className="mt-3 flex flex-col gap-2">
        {options.map((o) => (
          <div
            key={o.name}
            className={cn(
              "flex items-center gap-3 rounded-xl px-3.5 py-3",
              o.soon ? "shadow-[inset_0_0_0_1px_#d2d2d7]" : "shadow-[inset_0_0_0_2px_#3a2fa8]",
            )}
          >
            <span
              className={cn(
                "grid size-4 shrink-0 place-items-center rounded-full",
                o.soon ? "shadow-[inset_0_0_0_1.5px_#c7c7cc]" : "bg-[#3a2fa8]",
              )}
            >
              {!o.soon && <span className="size-1.5 rounded-full bg-white" />}
            </span>
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="flex items-center gap-2 text-[13px] font-semibold">
                {o.name}
                {o.soon && <Soon label={common.soon} />}
              </span>
              <span className="text-[11px] text-[#6e6e73]">{o.text}</span>
            </span>
            <HugeiconsIcon icon={o.icon} strokeWidth={1.8} className="size-5 shrink-0 text-[#6e6e73]" />
          </div>
        ))}
      </div>
      <div className="mt-4 flex items-baseline justify-between border-t border-black/5 pt-4 text-[13px]">
        <span className="text-[#6e6e73]">{t.total}</span>
        <span className="text-[17px] font-semibold tabular">{price(17000)}</span>
      </div>
      <div className="mt-3 grid h-11 place-items-center rounded-full bg-[#3a2fa8] text-[13px] font-semibold text-white">
        {t.button}
      </div>
      <p className="mt-3 text-center text-[11px] text-[#6e6e73]">{t.footnote}</p>
    </div>
  )
}
