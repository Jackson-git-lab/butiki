import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowRight01Icon, DeliveryReturn01Icon, DeliveryTruck01Icon, FlashIcon, Wallet01Icon, WhatsappIcon } from "@hugeicons/core-free-icons"

import { cn, formatFCFA } from "../../src/lib/utils"
import { waHref } from "../../src/lib/countries"
import { shopExample, type ExampleProduct, type TemplateId } from "../data"
import { useProto } from "../store"
import { categories, collectionHref, NB, StoreFrame, visibleProducts } from "./frame"
import { HeroFull, HeroGallery, HeroSplit, PromoTile, useTiles } from "./ads"
import { ProductCard, ProductRail, QuickView, RecentlyViewed, SectionHead } from "./cards"
import { Reveal, SmartImage, useCountdown } from "./fx"

const SMALL_PRICE = 5000
const inStock = visibleProducts.filter((p) => p.stock > 0)
const newest = [...visibleProducts].sort((a, b) => a.addedDaysAgo - b.addedDaysAgo)
const onSale = inStock.filter((p) => p.compareAt && p.compareAt > p.price)
const small = inStock.filter((p) => p.price <= SMALL_PRICE)
const cover = (c: string) => visibleProducts.find((p) => p.category === c)?.images[0]
const countIn = (c: string) => visibleProducts.filter((p) => p.category === c).length

/* --------------------------------- Blocs communs --------------------------------- */

function Wrap({ children, className }: { children: React.ReactNode; className?: string }) {
  return <div className={cn("mx-auto w-full max-w-7xl px-5 md:px-10", className)}>{children}</div>
}

/** Engagements de la boutique : livraison, paiement, échange. Valeurs réglées par le commerçant. */
function Promises({ template }: { template: TemplateId }) {
  const proto = useProto()
  const methods = [proto.wave.connected && "Wave", proto.card.connected && "carte Visa", proto.cod && "à la livraison"].filter(Boolean) as string[]
  const items = [
    { icon: DeliveryTruck01Icon, t: `Livraison en 24 à 48${NB}h`, s: Number.isFinite(proto.freeFrom) ? `Offerte dès ${formatFCFA(proto.freeFrom)}` : `Partout à ${shopExample.city}` },
    { icon: Wallet01Icon, t: "Paiement simple", s: methods.length ? `Par ${methods.join(", ")}` : "Moyens de paiement à connecter" },
    { icon: DeliveryReturn01Icon, t: "Échange sous 7 jours", s: "Si la taille ne convient pas" },
  ]
  return (
    <section aria-label="Nos engagements" className={cn(template === "alimentation" ? "sf-r bg-card" : "border-y border-border/60")}>
      <ul className="grid gap-4 px-5 py-5 text-sm sm:grid-cols-3 md:px-8 md:py-6">
        {items.map((r) => (
          <li key={r.t} className="flex items-center gap-3">
            <span className={cn("grid size-11 shrink-0 place-items-center rounded-full", "bg-muted")}>
              <HugeiconsIcon icon={r.icon} strokeWidth={1.7} className="size-5" />
            </span>
            <span className="flex flex-col">
              <span className="font-semibold">{r.t}</span>
              <span className="text-muted-foreground">{r.s}</span>
            </span>
          </li>
        ))}
      </ul>
    </section>
  )
}

/** Vente flash : n'apparaît que si le commerçant l'a programmée et qu'elle n'est pas terminée. */
function FlashSale({ template, onQuickView }: { template: TemplateId; onQuickView: (p: ExampleProduct) => void }) {
  const { flashEndsAt } = useProto()
  const c = useCountdown(flashEndsAt)
  if (!flashEndsAt || c.left <= 0 || !onSale.length) return null
  const cells = [
    [c.days, "j"],
    [c.hours, "h"],
    [c.minutes, "min"],
    [c.seconds, "s"],
  ] as const
  return (
    <section aria-labelledby="flash" className={cn("sf-r overflow-hidden", template === "mode" ? "border border-border/70" : "bg-card shadow-card")}>
      <div className="flex flex-col gap-6 p-5 md:p-10">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="flex flex-col gap-2">
            <p className="inline-flex items-center gap-1.5 text-sm font-semibold">
              <HugeiconsIcon icon={FlashIcon} strokeWidth={2} className="size-4" />
              Vente flash
            </p>
            <h2 id="flash" className="sf-display text-[1.75rem] leading-tight md:text-[2.5rem]">Prix réduits, pour peu de temps</h2>
          </div>
          <div className="flex flex-col gap-1.5">
            <p className="text-xs">Se termine dans</p>
            {/* Lu une seule fois par les lecteurs d'écran, pas à chaque seconde */}
            <p className="sr-only">{`${c.days} jours, ${c.hours} heures et ${c.minutes} minutes`}</p>
            <ol aria-hidden className="flex gap-1.5">
              {cells.map(([v, u]) => (
                <li key={u} className="flex min-w-14 items-baseline justify-center gap-0.5 rounded-xl bg-foreground px-2.5 py-2 text-background">
                  <span className="text-2xl font-semibold tabular">{String(v).padStart(2, "0")}</span>
                  <span className="text-xs opacity-70">{u}</span>
                </li>
              ))}
            </ol>
          </div>
        </div>
        <ProductRail items={onSale} template={template} onQuickView={onQuickView} label="Produits en vente flash" />
        <a href={`${collectionHref()}?tri=promotions`} className="inline-flex min-h-11 items-center gap-1 self-start text-sm font-semibold underline-offset-4 hover:underline">
          Toutes les promotions
          <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4" />
        </a>
      </div>
    </section>
  )
}

function AskUs({ template }: { template: TemplateId }) {
  return (
    <section aria-labelledby="ask" className={cn("sf-r flex flex-col items-center gap-3 px-6 py-12 text-center md:py-16", template === "mode" ? "border border-border/70" : "bg-card")}>
      <h2 id="ask" className="sf-display text-[1.75rem] leading-tight md:text-[2.25rem]">Une question sur un produit{" "}?</h2>
      <p className="max-w-md text-pretty text-muted-foreground">Taille, coloris, délai{NB}: écrivez-nous, nous répondons dans la journée.</p>
      <a href={waHref(shopExample.phone)} target="_blank" rel="noreferrer" className="sf-btn-r mt-1 inline-flex h-12 items-center gap-2 bg-foreground px-6 font-semibold text-background transition-transform active:scale-[0.98]">
        <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} className="size-5" />
        Écrire sur WhatsApp
      </a>
    </section>
  )
}

function Grid({ items, template, onQuickView, cols = 4 }: { items: ExampleProduct[]; template: TemplateId; onQuickView: (p: ExampleProduct) => void; cols?: 3 | 4 }) {
  return (
    <ul className={cn("grid grid-cols-2 gap-x-3 gap-y-8 md:gap-x-5", cols === 4 ? "lg:grid-cols-4" : "lg:grid-cols-3")}>
      {items.map((p, i) => (
        <li key={p.id}>
          <ProductCard product={p} template={template} onQuickView={onQuickView} priority={i < 2} />
        </li>
      ))}
    </ul>
  )
}

/* --------------------------------- Élégance --------------------------------- */

function HomeElegance({ q }: { q: (p: ExampleProduct) => void }) {
  const tiles = useTiles()
  return (
    <>
      <HeroFull template="mode" />
      <Wrap className="flex flex-col gap-20 pt-16 md:gap-28 md:pt-24">
        <Reveal as="section" aria-labelledby="new" className="flex flex-col gap-8">
          <SectionHead id="new" title="Nouvelle collection" href={`${collectionHref()}?tri=nouveautes`} template="mode">
            <p className="text-muted-foreground">Les dernières pièces sorties de l’atelier.</p>
          </SectionHead>
          <ProductRail items={newest.slice(0, 8)} template="mode" onQuickView={q} label="Nouveautés" />
        </Reveal>

        <Reveal as="section" aria-labelledby="story" className="grid items-center gap-8 md:grid-cols-[1.1fr_1fr] md:gap-16">
          <SmartImage src="/exemples/robe-d.webp" alt="Robe longue en pagne sur un cintre, dans l’atelier" width={1000} height={1250} loading="lazy" wrapperClassName="sf-card-r overflow-hidden" className="aspect-[4/5] w-full object-cover" />
          <div className="flex flex-col gap-5">
            <h2 id="story" className="sf-display text-[2.25rem] leading-[1.05] text-balance md:text-[3.5rem]">Coupé et cousu à la main, en petites séries</h2>
            <p className="max-w-md text-pretty text-muted-foreground md:text-lg">
              Chaque pagne est choisi au marché, puis l’atelier le transforme en sacs et en vêtements. Aucune pièce n’est produite à l’avance.
            </p>
            <a href="#/boutique/a-propos" className="inline-flex min-h-11 items-center gap-1 self-start border-b border-foreground pb-0.5 font-semibold">L’atelier</a>
          </div>
        </Reveal>

        <Reveal as="section" aria-labelledby="cats" className="flex flex-col gap-8">
          <SectionHead id="cats" title="Les rayons" template="mode" />
          <ul className="grid grid-cols-2 gap-3 md:grid-cols-6 md:gap-4">
            {categories.map((c, i) => {
              const img = cover(c)
              return (
                <li key={c} className={cn(i < 2 ? "col-span-2 md:col-span-3" : "md:col-span-2", i === categories.length - 1 && i >= 2 && (categories.length - 2) % 2 === 1 && "col-span-2")}>
                  <a href={collectionHref(c)} className="group sf-card-r relative block overflow-hidden focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring">
                    {img && <SmartImage src={img.src} alt="" loading="lazy" className={cn("w-full object-cover transition-transform duration-700 ease-[var(--ease-apple)] group-hover:scale-[1.03] motion-reduce:transition-none", i < 2 ? "aspect-[4/3]" : "aspect-[4/5]")} />}
                    <span className="absolute inset-0 bg-gradient-to-t from-black/55 to-transparent" />
                    <span className="absolute inset-x-0 bottom-0 flex items-end justify-between p-5 text-white">
                      <span className="sf-display text-2xl md:text-3xl">{c}</span>
                      <span className="text-sm tabular">{countIn(c)} pièces</span>
                    </span>
                  </a>
                </li>
              )
            })}
          </ul>
        </Reveal>

        {tiles[0] && (
          <Reveal as="section" aria-label="Mise en avant">
            <PromoTile t={tiles[0]} tall className="md:min-h-[520px]" />
          </Reveal>
        )}

        <FlashSale template="mode" onQuickView={q} />

        <Reveal as="section" aria-labelledby="best" className="flex flex-col gap-8">
          <SectionHead id="best" title="Les incontournables" href={collectionHref()} template="mode" />
          <Grid items={inStock.slice(0, 4)} template="mode" onQuickView={q} />
        </Reveal>

        <RecentlyViewed template="mode" onQuickView={q} />
        <Promises template="mode" />
        <AskUs template="mode" />
      </Wrap>
    </>
  )
}

/* --------------------------------- Marché --------------------------------- */

function HomeMarche({ q }: { q: (p: ExampleProduct) => void }) {
  const tiles = useTiles()
  return (
    <Wrap className="flex flex-col gap-12 pt-4 md:gap-16 md:pt-6">
      <HeroSplit template="alimentation" tiles={tiles} />

      <section aria-labelledby="cats" className="flex flex-col gap-5">
        <SectionHead id="cats" title="Rayons" href={collectionHref()} template="alimentation" />
        <ul className="-mx-5 flex gap-4 overflow-x-auto px-5 pb-1 [scrollbar-width:none] md:mx-0 md:px-0 [&::-webkit-scrollbar]:hidden">
          {[{ c: "Promotions", href: `${collectionHref()}?tri=promotions`, img: undefined }, ...categories.map((c) => ({ c, href: collectionHref(c), img: cover(c) }))].map(({ c, href, img }) => (
            <li key={c} className="shrink-0">
              <a href={href} className="group flex w-24 flex-col items-center gap-2 rounded-2xl text-center md:w-28">
                <span className="grid size-24 place-items-center overflow-hidden rounded-full bg-muted ring-offset-2 ring-offset-background transition-shadow group-hover:ring-2 group-hover:ring-primary md:size-28">
                  {img ? <SmartImage src={img.src} alt="" loading="lazy" wrapperClassName="size-full" className="size-full object-cover" /> : <span aria-hidden className="grid size-full place-items-center bg-[#b3261e] text-3xl font-bold text-white">%</span>}
                </span>
                <span className="text-sm font-semibold">{c}</span>
              </a>
            </li>
          ))}
        </ul>
      </section>

      <FlashSale template="alimentation" onQuickView={q} />

      <section aria-labelledby="new" className="flex flex-col gap-5">
        <SectionHead id="new" title="Arrivages de la semaine" href={`${collectionHref()}?tri=nouveautes`} template="alimentation" />
        <Grid items={newest.filter((p) => p.stock > 0).slice(0, 8)} template="alimentation" onQuickView={q} />
      </section>

      {tiles.length > 2 && (
        <section aria-label="Offres de la boutique" className="grid gap-3 md:grid-cols-2 md:gap-4">
          {tiles.slice(2, 4).map((t) => (
            <PromoTile key={t.id} t={t} className="min-h-[220px] md:min-h-[260px]" />
          ))}
        </section>
      )}

      {small.length > 0 && (
        <section aria-labelledby="small" className="flex flex-col gap-5">
          <SectionHead id="small" title={`À moins de ${formatFCFA(SMALL_PRICE)}`} href={`${collectionHref()}?prix=petit`} template="alimentation" />
          <ProductRail items={small} template="alimentation" onQuickView={q} label="Petits prix" />
        </section>
      )}

      <RecentlyViewed template="alimentation" onQuickView={q} />
      <Promises template="alimentation" />
      <AskUs template="alimentation" />
    </Wrap>
  )
}

/* --------------------------------- Galerie --------------------------------- */

function HomeGalerie({ q }: { q: (p: ExampleProduct) => void }) {
  const tiles = useTiles()
  const [tab, setTab] = useState<"new" | "sale">("new")
  const list = tab === "new" ? newest.filter((p) => p.stock > 0).slice(0, 8) : onSale.slice(0, 8)
  const [a, b, ...rest] = categories
  return (
    <Wrap className="flex flex-col gap-16 pt-4 md:gap-24 md:pt-6">
      <HeroGallery template="general" />

      <Reveal as="section" aria-labelledby="cats" className="flex flex-col gap-6">
        <SectionHead id="cats" title="Parcourir la boutique" href={collectionHref()} template="general" />
        <ul className="grid auto-rows-[200px] grid-cols-2 gap-3 md:auto-rows-[260px] md:grid-cols-4 md:gap-4">
          {[a, b, ...rest].filter(Boolean).slice(0, 5).map((c, i) => {
            const img = cover(c!)
            return (
              <li key={c} className={cn(i === 0 && "col-span-2 row-span-2")}>
                <a href={collectionHref(c)} className="group sf-card-r relative flex size-full overflow-hidden bg-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring">
                  {img && <SmartImage src={img.src} alt="" loading="lazy" wrapperClassName="absolute inset-0" className="size-full object-cover transition-transform duration-700 ease-[var(--ease-apple)] group-hover:scale-[1.04] motion-reduce:transition-none" />}
                  <span className="relative mt-auto m-3 flex items-center gap-2 rounded-full bg-background/90 py-2 pr-2 pl-4 text-sm font-semibold backdrop-blur">
                    {c}
                    <span className="text-muted-foreground tabular">{countIn(c!)}</span>
                    <span className="grid size-7 place-items-center rounded-full bg-foreground text-background">
                      <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4" />
                    </span>
                  </span>
                </a>
              </li>
            )
          })}
        </ul>
      </Reveal>

      <section aria-labelledby="picks" className="flex flex-col gap-6">
        <SectionHead id="picks" title="Sélection" href={tab === "new" ? `${collectionHref()}?tri=nouveautes` : `${collectionHref()}?tri=promotions`} template="general">
          <div role="tablist" aria-label="Sélection" className="mt-2 inline-flex self-start rounded-full bg-muted p-1">
            {(
              [
                ["new", "Nouveautés"],
                ["sale", "Promotions"],
              ] as const
            ).map(([k, l]) => (
              <button key={k} type="button" role="tab" id={`tab-${k}`} aria-selected={tab === k} aria-controls="picks-panel" onClick={() => setTab(k)} className={cn("h-10 rounded-full px-4 text-sm font-semibold transition-colors", tab === k ? "bg-background shadow-card" : "text-muted-foreground hover:text-foreground")}>
                {l}
              </button>
            ))}
          </div>
        </SectionHead>
        <div id="picks-panel" role="tabpanel" aria-labelledby={`tab-${tab}`}>
          <Grid items={list} template="general" onQuickView={q} />
        </div>
      </section>

      {tiles.length > 0 && (
        <Reveal as="section" aria-label="Offres de la boutique" className="grid gap-3 md:grid-cols-2 md:gap-4">
          {tiles.slice(0, 2).map((t) => (
            <PromoTile key={t.id} t={t} tall />
          ))}
        </Reveal>
      )}

      <FlashSale template="general" onQuickView={q} />

      <Reveal as="section" aria-labelledby="story" className="sf-r grid overflow-hidden bg-card shadow-card md:grid-cols-2">
        <SmartImage src="/exemples/hero-galerie-2.webp" alt="Un coussin en bogolan et un sac en pagne posés sur des socles" width={2000} height={1000} loading="lazy" className="aspect-[4/3] w-full object-cover object-[72%_50%] md:aspect-auto md:h-full" wrapperClassName="md:h-full" />
        <div className="flex flex-col justify-center gap-4 p-6 md:p-14">
          <h2 id="story" className="sf-display text-[1.75rem] leading-tight text-balance md:text-[2.5rem]">Notre histoire</h2>
          <p className="text-pretty text-muted-foreground md:text-lg">Nous choisissons nos tissus au marché, puis l’atelier les transforme en petites séries. Chaque commande est préparée à la main.</p>
          <a href="#/boutique/a-propos" className="inline-flex min-h-11 items-center gap-1 self-start font-semibold underline-offset-4 hover:underline">En savoir plus</a>
        </div>
      </Reveal>

      <RecentlyViewed template="general" onQuickView={q} />
      <Promises template="general" />
      <AskUs template="general" />
    </Wrap>
  )
}

/** Accueil de la boutique : trois modèles aux mises en page distinctes, tous avec bannières et emplacements publicitaires. */
export function StoreHomePage() {
  const { template, shopName } = useProto()
  const [quick, setQuick] = useState<ExampleProduct | null>(null)
  return (
    <StoreFrame overlay={template === "mode"}>
      <h1 className="sr-only">{shopName}</h1>
      {template === "mode" && <HomeElegance q={setQuick} />}
      {template === "alimentation" && <HomeMarche q={setQuick} />}
      {template === "general" && <HomeGalerie q={setQuick} />}
      <QuickView product={quick} template={template} onClose={() => setQuick(null)} />
    </StoreFrame>
  )
}
