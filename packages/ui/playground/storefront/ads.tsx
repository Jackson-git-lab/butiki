import { useCallback, useEffect, useRef, useState, type CSSProperties } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowLeft01Icon, ArrowRight01Icon, PauseIcon, PlayIcon } from "@hugeicons/core-free-icons"

import { cn, formatFCFA } from "../../src/lib/utils"
import { adImage, type AdSlide, type AdTile, type TemplateId } from "../data"
import { useProto } from "../store"
import { Marquee, SmartImage } from "./fx"

const SLIDE_MS = 6000
const reducedMotion = () => typeof window !== "undefined" && window.matchMedia("(prefers-reduced-motion: reduce)").matches

/** Bannières actives et non expirées. */
export function useSlides() {
  const { ads } = useProto()
  const today = new Date().toISOString().slice(0, 10)
  return ads.slides.filter((s) => s.active && (!s.until || s.until >= today))
}

/** « 31 décembre » à partir de « 2026-12-31 ». */
export const untilLabel = (iso: string) => new Date(`${iso}T12:00:00`).toLocaleDateString("fr-FR", { day: "numeric", month: "long" })

/* -------------------------------- Bandeau défilant -------------------------------- */

export function AnnouncementBar({ className }: { className?: string }) {
  const proto = useProto()
  const items = [
    ...(Number.isFinite(proto.freeFrom) ? [`Livraison offerte dès ${formatFCFA(proto.freeFrom)} d’achats`] : []),
    ...proto.ads.ticker.filter(Boolean),
  ]
  if (!items.length) return null
  return (
    <aside aria-label="Annonces de la boutique" className={cn("text-[0.8125rem] font-medium", className)}>
      <Marquee items={items} separator={<span aria-hidden className="size-1 rounded-full bg-current opacity-40" />} className="h-9 items-center" />
    </aside>
  )
}

/* -------------------------------- Carrousel -------------------------------- */

function useCarousel(count: number) {
  const [index, setIndex] = useState(0)
  const [paused, setPaused] = useState(false)
  const [userPaused, setUserPaused] = useState(false)
  const timer = useRef<number | null>(null)
  const go = useCallback((i: number) => setIndex(((i % count) + count) % count), [count])

  useEffect(() => {
    if (count < 2 || paused || userPaused || reducedMotion()) return
    timer.current = window.setTimeout(() => go(index + 1), SLIDE_MS)
    return () => {
      if (timer.current) window.clearTimeout(timer.current)
    }
  }, [index, paused, userPaused, count, go])

  // Pas de défilement quand l'onglet est caché.
  useEffect(() => {
    const onVis = () => setPaused(document.hidden)
    document.addEventListener("visibilitychange", onVis)
    return () => document.removeEventListener("visibilitychange", onVis)
  }, [])

  // Glisser au doigt.
  const start = useRef<number | null>(null)
  const swipe = {
    onPointerDown: (e: React.PointerEvent) => {
      if (e.pointerType !== "mouse") start.current = e.clientX
    },
    onPointerUp: (e: React.PointerEvent) => {
      if (start.current == null) return
      const dx = e.clientX - start.current
      if (Math.abs(dx) > 45) go(index + (dx < 0 ? 1 : -1))
      start.current = null
    },
  }
  const hover = {
    onMouseEnter: () => setPaused(true),
    onMouseLeave: () => setPaused(false),
    onFocus: () => setPaused(true),
    onBlur: (e: React.FocusEvent) => {
      if (!e.currentTarget.contains(e.relatedTarget as Node)) setPaused(false)
    },
  }
  return { index, go, paused: paused || userPaused, userPaused, setUserPaused, swipe, hover }
}

function Controls({ c, count, tone, className }: { c: ReturnType<typeof useCarousel>; count: number; tone: "sombre" | "clair"; className?: string }) {
  if (count < 2) return null
  const ink = tone === "sombre" ? "text-white" : "text-[#1d1d1f]"
  const track = tone === "sombre" ? "bg-white/30" : "bg-black/15"
  const fill = tone === "sombre" ? "bg-white" : "bg-[#1d1d1f]"
  return (
    <div className={cn("flex items-center gap-3", ink, className)}>
      <div className="flex items-center gap-1.5" role="group" aria-label="Choisir une bannière">
        {Array.from({ length: count }, (_, i) => (
          <button
            key={i}
            type="button"
            onClick={() => c.go(i)}
            aria-label={`Bannière ${i + 1} sur ${count}`}
            aria-current={i === c.index || undefined}
            className="grid h-6 w-9 place-items-center focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-current"
          >
            <span className={cn("relative h-[3px] w-full overflow-hidden rounded-full", track)}>
              {i < c.index && <span className={cn("absolute inset-0", fill)} />}
              {i === c.index && (
                <span key={`${c.index}-${c.paused}`} className={cn("sf-progress absolute inset-0", fill, c.paused && "[animation-play-state:paused]")} style={{ "--sf-slide-duration": `${SLIDE_MS}ms` } as CSSProperties} />
              )}
            </span>
          </button>
        ))}
      </div>
      <button
        type="button"
        onClick={() => c.setUserPaused(!c.userPaused)}
        aria-label={c.userPaused ? "Reprendre le défilement des bannières" : "Mettre en pause le défilement des bannières"}
        className="grid size-8 place-items-center rounded-full opacity-80 hover:opacity-100 focus-visible:outline-2 focus-visible:outline-current"
      >
        <HugeiconsIcon icon={c.userPaused ? PlayIcon : PauseIcon} strokeWidth={2} className="size-4" />
      </button>
    </div>
  )
}

function Arrows({ c, count, className, round = true }: { c: ReturnType<typeof useCarousel>; count: number; className?: string; round?: boolean }) {
  if (count < 2) return null
  const btn = cn(
    "grid size-11 place-items-center bg-white/85 text-[#1d1d1f] shadow-sm backdrop-blur transition hover:bg-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white",
    round ? "rounded-full" : "",
  )
  return (
    <div className={cn("flex gap-2", className)}>
      <button type="button" className={btn} onClick={() => c.go(c.index - 1)} aria-label="Bannière précédente">
        <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-5" />
      </button>
      <button type="button" className={btn} onClick={() => c.go(c.index + 1)} aria-label="Bannière suivante">
        <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-5" />
      </button>
    </div>
  )
}

function SlideText({ s, size, center, active = true }: { s: AdSlide; size: "xl" | "lg" | "md"; center?: boolean; active?: boolean }) {
  const ink = s.tone === "sombre" ? "text-white" : "text-[#1d1d1f]"
  const sub = s.tone === "sombre" ? "text-white/80" : "text-[#1d1d1f]/75"
  const title = { xl: "text-[2.6rem] leading-[1.02] md:text-[4.5rem]", lg: "text-[2.1rem] leading-[1.04] md:text-[3.25rem]", md: "text-[1.9rem] leading-[1.05] md:text-[2.75rem]" }[size]
  return (
    <div
      className={cn(
        "flex max-w-xl flex-col gap-4",
        // Le texte sortant disparaît vite, le suivant arrive une fois l'image installée : jamais deux titres superposés.
        active ? "translate-y-0 opacity-100 transition-[opacity,transform] delay-300 duration-500 ease-[var(--ease-apple)]" : "translate-y-2 opacity-0 transition-opacity duration-150 motion-reduce:translate-y-0",
        center && "items-center text-center",
        ink,
      )}
    >
      <h2 className={cn("sf-display text-balance", title)}>{s.title}</h2>
      <p className={cn("max-w-md text-pretty md:text-lg", sub)}>{s.text}</p>
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2 pt-1">
        <a
          href={s.href}
          className={cn(
            "sf-btn-r inline-flex h-12 items-center px-7 text-[0.9375rem] font-semibold transition-transform active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-offset-2",
            s.tone === "sombre" ? "bg-white text-[#1d1d1f] focus-visible:outline-white" : "bg-[#1d1d1f] text-white focus-visible:outline-[#1d1d1f]",
          )}
        >
          {s.cta}
        </a>
        {s.until && <span className={cn("text-sm", sub)}>Jusqu’au {untilLabel(s.until)}</span>}
      </div>
      {s.terms && (
        <p className={cn("max-w-md text-xs", sub)}>
          {s.terms} <a href="#/boutique/conditions" className="underline underline-offset-2">Conditions</a>
        </p>
      )}
    </div>
  )
}

/** Élégance : plein écran, fondu enchaîné, zoom lent, texte en bas à gauche. */
export function HeroFull({ template }: { template: TemplateId }) {
  const slides = useSlides()
  const c = useCarousel(slides.length)
  if (!slides.length) return null
  const cur = slides[c.index]!
  return (
    <section aria-roledescription="carrousel" aria-label="Bannières de la boutique" className="relative h-[min(86svh,860px)] min-h-[520px] overflow-hidden bg-[#14110f]" {...c.hover} {...c.swipe}>
      {slides.map((s, i) => (
        <div key={s.id} role="group" aria-roledescription="bannière" aria-label={`${i + 1} sur ${slides.length}`} aria-hidden={i !== c.index || undefined} className={cn("absolute inset-0 transition-opacity duration-1000 ease-[var(--ease-apple)]", i === c.index ? "z-10 opacity-100" : "pointer-events-none opacity-0")} inert={i !== c.index || undefined}>
          <img src={adImage(s.image, template)} alt="" className={cn("absolute inset-0 size-full object-cover object-[68%_50%]", i === c.index && "sf-kenburns")} />
          <div className={cn("absolute inset-0", s.tone === "sombre" ? "bg-gradient-to-t from-black/85 via-black/45 to-black/0 md:bg-gradient-to-r md:from-black/65 md:via-black/25 md:to-transparent" : "bg-gradient-to-t from-white/95 via-white/60 to-white/0 md:bg-gradient-to-r md:from-white/80 md:via-white/30 md:to-transparent")} />
          <div className="absolute inset-x-0 bottom-0 mx-auto max-w-7xl px-5 pb-24 md:px-10 md:pb-28">
            <SlideText s={s} size="xl" active={i === c.index} />
          </div>
        </div>
      ))}
      <div className="absolute inset-x-0 bottom-0 z-20 mx-auto flex max-w-7xl items-center justify-between px-5 pb-7 md:px-10">
        <Controls c={c} count={slides.length} tone={cur.tone} />
        <Arrows c={c} count={slides.length} round={false} className="hidden md:flex" />
      </div>
    </section>
  )
}

/** Marché : bannière arrondie + 2 emplacements promo à côté. */
export function HeroSplit({ template, tiles }: { template: TemplateId; tiles: AdTile[] }) {
  const slides = useSlides()
  const c = useCarousel(slides.length)
  if (!slides.length) return null
  const cur = slides[c.index]!
  return (
    <div className="grid gap-3 md:grid-cols-[minmax(0,2fr)_minmax(0,1fr)] md:gap-4">
      <section aria-roledescription="carrousel" aria-label="Bannières de la boutique" className="sf-r relative h-[440px] overflow-hidden bg-muted md:h-[520px]" {...c.hover} {...c.swipe}>
        {slides.map((s, i) => (
          <div key={s.id} role="group" aria-roledescription="bannière" aria-label={`${i + 1} sur ${slides.length}`} aria-hidden={i !== c.index || undefined} inert={i !== c.index || undefined} className={cn("absolute inset-0 transition-[opacity,transform] duration-700 ease-[var(--ease-apple)]", i === c.index ? "z-10 translate-x-0 opacity-100" : "pointer-events-none translate-x-4 opacity-0")}>
            <img src={adImage(s.image, template)} alt="" className="absolute inset-0 size-full object-cover object-[78%_50%]" />
            <div className={cn("absolute inset-0", s.tone === "sombre" ? "bg-gradient-to-t from-black/80 via-black/40 to-black/0 md:bg-gradient-to-r md:from-black/65 md:via-black/25 md:to-transparent" : "bg-gradient-to-t from-white from-30% via-white/75 to-white/0 md:bg-gradient-to-r md:from-white/85 md:from-0% md:via-white/40 md:to-transparent")} />
            <div className="absolute inset-0 flex items-end p-6 md:items-center md:p-12">
              <SlideText s={s} size="lg" active={i === c.index} />
            </div>
          </div>
        ))}
        <Controls c={c} count={slides.length} tone={cur.tone} className="absolute right-4 bottom-3 z-20 md:right-6 md:bottom-5" />
      </section>
      <div className="grid grid-cols-2 gap-3 md:grid-cols-1 md:gap-4">
        {tiles.slice(0, 2).map((t) => (
          <PromoTile key={t.id} t={t} className="h-[180px] md:h-auto" />
        ))}
      </div>
    </div>
  )
}

/** Galerie : grand panneau clair, texte à gauche, compteur et flèches. */
export function HeroGallery({ template }: { template: TemplateId }) {
  const slides = useSlides()
  const c = useCarousel(slides.length)
  if (!slides.length) return null
  return (
    <section aria-roledescription="carrousel" aria-label="Bannières de la boutique" className="sf-r relative overflow-hidden bg-[#efeeea]" {...c.hover} {...c.swipe}>
      <div className="relative h-[560px] md:h-[600px]">
        {slides.map((s, i) => (
          <div key={s.id} role="group" aria-roledescription="bannière" aria-label={`${i + 1} sur ${slides.length}`} aria-hidden={i !== c.index || undefined} inert={i !== c.index || undefined} className={cn("absolute inset-0 transition-opacity duration-700 ease-[var(--ease-apple)]", i === c.index ? "z-10 opacity-100" : "pointer-events-none opacity-0")}>
            <img src={adImage(s.image, template)} alt="" className={cn("absolute inset-0 size-full object-cover object-[80%_50%] md:object-right", i === c.index && "sf-kenburns")} />
            <div className="absolute inset-0 bg-gradient-to-t from-[#efeeea] via-[#efeeea]/70 to-transparent md:bg-gradient-to-r md:from-[#efeeea] md:via-[#efeeea]/60" />
            <div className="absolute inset-0 flex items-end p-6 pb-24 md:items-center md:p-14">
              <SlideText s={{ ...s, tone: "clair" }} size="md" active={i === c.index} />
            </div>
          </div>
        ))}
      </div>
      {slides.length > 1 && (
        <div className="absolute inset-x-0 bottom-0 z-20 flex items-center justify-between p-5 md:p-8">
          <span className="text-sm font-semibold text-[#1d1d1f] tabular" aria-live="polite">
            {String(c.index + 1).padStart(2, "0")} <span className="opacity-40">/ {String(slides.length).padStart(2, "0")}</span>
          </span>
          <div className="flex items-center gap-3">
            <Controls c={c} count={slides.length} tone="clair" className="hidden sm:flex" />
            <Arrows c={c} count={slides.length} />
          </div>
        </div>
      )}
    </section>
  )
}

/* -------------------------------- Emplacements promo -------------------------------- */

export function PromoTile({ t, className, tall }: { t: AdTile; className?: string; tall?: boolean }) {
  const ink = t.tone === "sombre" ? "text-white" : "text-[#1d1d1f]"
  return (
    <a href={t.href} className={cn("group sf-card-r relative isolate flex min-h-[180px] overflow-hidden focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring", tall && "min-h-[320px] md:min-h-[420px]", className)}>
      <SmartImage src={t.image} alt="" loading="lazy" wrapperClassName="absolute inset-0 -z-10" className="size-full object-cover object-[70%_50%] transition-transform duration-700 ease-[var(--ease-apple)] group-hover:scale-[1.04] motion-reduce:transition-none" />
      <span className={cn("absolute inset-0 -z-10", t.tone === "sombre" ? "bg-gradient-to-t from-black/80 via-black/35 to-transparent" : "bg-gradient-to-t from-white/95 via-white/50 to-transparent")} />
      <span className={cn("mt-auto flex flex-col gap-1 p-4 md:p-6", ink)}>
        <span className="sf-display text-xl leading-tight md:text-2xl">{t.title}</span>
        <span className="text-sm opacity-80">{t.text}</span>
        <span className="mt-1 inline-flex items-center gap-1 text-sm font-semibold">
          Voir
          <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 transition-transform group-hover:translate-x-0.5" />
        </span>
      </span>
    </a>
  )
}

export function useTiles() {
  return useProto().ads.tiles.filter((t) => t.active)
}
