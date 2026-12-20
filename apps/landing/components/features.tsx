// Grille des fonctions de l'accueil, avec un petit aperçu illustré par fonction.
import type { Locale } from "@butiki/i18n"
import { siteMessages } from "@butiki/i18n/site"
import { Badge } from "@butiki/ui/components/ui/badge"
import { cn } from "@butiki/ui/lib/utils"
import { Alert02Icon, FlashIcon, WhatsappIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import type { ReactNode } from "react"
import { photos, products } from "../lib/images"
import { fill } from "../lib/text"
import { Appear } from "./appear"
import { Soon } from "./soon"

export function Features({ locale }: { locale: Locale }) {
  const { home, common } = siteMessages[locale]
  const t = home.features
  const soon = common.soon
  return (
    <ul className="grid auto-rows-auto gap-4 md:grid-cols-6">
      <Tile className="md:col-span-4" title={t.orders.title} text={t.orders.text}>
        <Orders t={t.orders} />
      </Tile>
      <Tile className="md:col-span-2" title={t.stock.title} text={t.stock.text}>
        <div className="flex w-full max-w-xs flex-col gap-2">
          {(
            [
              ["bracelet", 2],
              ["shea", 1],
            ] as const
          ).map(([key, left]) => (
            <div key={key} className="flex items-center gap-3 rounded-2xl bg-card p-2.5 shadow-card">
              <img
                src={products[key].image}
                alt=""
                width={44}
                height={44}
                loading="lazy"
                className="size-11 rounded-xl object-cover"
              />
              <span className="flex min-w-0 flex-1 flex-col text-sm">
                <span className="truncate font-medium">{home.screens.products[key]}</span>
                <span className="text-xs font-medium text-warning">{fill(t.stock.left, { count: left })}</span>
              </span>
            </div>
          ))}
        </div>
      </Tile>
      <Tile className="md:col-span-2" title={t.ads.title} text={t.ads.text}>
        <div className="flex w-full max-w-xs flex-col gap-2">
          <div className="relative h-28 overflow-hidden rounded-2xl shadow-card">
            <img
              src={photos.heroAds}
              alt=""
              loading="lazy"
              className="absolute inset-0 size-full object-cover object-right"
            />
            <div className="absolute inset-0 bg-gradient-to-r from-white/85 to-transparent" />
            <div className="absolute bottom-3 left-3 flex flex-col text-[#1d1d1f]">
              <span className="text-sm font-semibold">{t.ads.banner}</span>
              <span className="text-[11px]">{t.ads.bannerNote}</span>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-x-2 gap-y-1.5 rounded-2xl bg-[#1d1d1f] px-3 py-2.5 text-white">
            <HugeiconsIcon icon={FlashIcon} strokeWidth={2} className="size-4" />
            <span className="text-xs font-semibold">{t.ads.flash}</span>
            <Soon label={soon} />
            <span className="ml-auto flex gap-1 text-xs tabular">
              {t.ads.countdown.map((x) => (
                <span key={x} className="whitespace-nowrap rounded-md bg-white/15 px-1.5 py-0.5">
                  {x}
                </span>
              ))}
            </span>
          </div>
        </div>
      </Tile>
      <Tile className="md:col-span-2" title={t.share.title} text={t.share.text}>
        <div className="flex w-full max-w-xs flex-col gap-2">
          <div className="self-end overflow-hidden rounded-2xl rounded-br-md bg-[#d9fdd3] text-sm text-[#1d1d1f] shadow-sm">
            <img src={products.bag.image} alt="" loading="lazy" className="aspect-[2/1] w-full object-cover" />
            <p className="px-3 py-2">
              {t.share.message} <span className="font-medium text-[#0b6bcb] underline">exemple.butiki.ci</span>
            </p>
          </div>
          <span className="inline-flex items-center gap-1.5 self-start rounded-full bg-card px-3 py-1.5 text-xs shadow-card">
            <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} className="size-4 text-[#1a7f37]" />
            {t.share.shared}
          </span>
        </div>
      </Tile>
      <Tile className="md:col-span-2" title={t.stats.title} text={t.stats.text}>
        <Stats t={t.stats} />
      </Tile>
      <Tile className="md:col-span-3" title={t.risk.title} text={t.risk.text} soon={soon}>
        <div className="flex w-full max-w-xs flex-col gap-3 rounded-2xl bg-card p-4 shadow-card">
          <div className="flex items-center justify-between gap-2">
            <span className="text-sm font-semibold tabular">{t.risk.order}</span>
            <Badge variant="danger" className="rounded-full">
              <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} />
              {t.risk.level}
            </Badge>
          </div>
          <div className="grid grid-cols-3 gap-1">
            {[0, 1, 2].map((i) => (
              <span key={i} className="h-1.5 rounded-full bg-danger" />
            ))}
          </div>
          <p className="text-xs text-muted-foreground">{t.risk.note}</p>
        </div>
      </Tile>
      <Tile className="md:col-span-3" title={t.team.title} text={t.team.text} soon={soon}>
        <ul className="w-full max-w-xs overflow-hidden rounded-2xl bg-card text-sm shadow-card">
          {t.team.members.map((m, i) => (
            <li key={m.name} className="flex items-center gap-3 border-b border-border/70 px-3.5 py-2.5 last:border-0">
              <span
                className={cn(
                  "grid size-8 shrink-0 place-items-center rounded-full text-xs font-semibold",
                  [
                    "bg-primary text-primary-foreground",
                    "bg-success-soft text-success",
                    "bg-warning-soft text-warning",
                  ][i],
                )}
              >
                {m.initials}
              </span>
              <span className="flex min-w-0 flex-col">
                <span className="truncate font-medium">{m.name}</span>
                <span className="text-xs text-muted-foreground">{m.role}</span>
              </span>
            </li>
          ))}
        </ul>
      </Tile>
    </ul>
  )
}

function Tile({
  title,
  text,
  children,
  className,
  soon,
}: {
  title: string
  text: string
  children: ReactNode
  className?: string
  soon?: string
}) {
  return (
    <Appear
      as="li"
      className={cn("flex flex-col overflow-hidden rounded-2xl bg-card ring-1 ring-border/70", className)}
    >
      <div
        className="flex min-h-48 flex-1 items-center justify-center border-b border-border/60 bg-muted/40 p-6"
        aria-hidden
      >
        {children}
      </div>
      <div className="flex flex-col gap-1 p-5 md:p-6">
        <h3 className="flex flex-wrap items-center gap-2 text-base font-semibold tracking-tight">
          {title}
          {soon && <Soon label={soon} />}
        </h3>
        <p className="text-pretty text-muted-foreground">{text}</p>
      </div>
    </Appear>
  )
}

type FeatureLabels = (typeof siteMessages)["fr"]["home"]["features"]

function Orders({ t }: { t: FeatureLabels["orders"] }) {
  const rows = [
    { number: 1049, customer: 1, status: t.preparing, tone: "info" },
    { number: 1048, customer: 2, status: t.shipped, tone: "info" },
    { number: 1047, customer: 3, status: t.onDelivery, tone: "neutral" },
  ] as const
  return (
    <ul className="w-full max-w-xs overflow-hidden rounded-2xl bg-card text-sm shadow-card">
      {rows.map((r) => (
        <li key={r.number} className="flex items-center gap-3 border-b border-border/70 px-3.5 py-2.5 last:border-0">
          <span className="flex min-w-0 flex-1 flex-col">
            <span className="font-medium tabular">{fill(t.number, { number: r.number })}</span>
            <span className="truncate text-xs text-muted-foreground">{fill(t.customer, { number: r.customer })}</span>
          </span>
          <Badge variant={r.tone} className="rounded-full">
            {r.status}
          </Badge>
        </li>
      ))}
    </ul>
  )
}

function Stats({ t }: { t: FeatureLabels["stats"] }) {
  const heights = [40, 65, 50, 80, 95, 70, 30]
  return (
    <div className="flex w-full max-w-xs flex-col gap-3 rounded-2xl bg-card p-4 shadow-card">
      <div className="flex items-baseline justify-between">
        <span className="text-xs text-muted-foreground">{t.period}</span>
        <span className="text-[11px] text-muted-foreground">{t.example}</span>
      </div>
      <div className="flex h-24 items-end gap-2">
        {t.days.map((day, i) => (
          <div key={i} className="flex h-full flex-1 flex-col items-center gap-1">
            <div className="flex w-full flex-1 items-end">
              <div className="w-full rounded-md bg-primary/80" style={{ height: `${heights[i]}%` }} />
            </div>
            <span className="text-[10px] text-muted-foreground">{day}</span>
          </div>
        ))}
      </div>
    </div>
  )
}
