import { useEffect, useRef, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowLeft01Icon, ArrowRight01Icon, FavouriteIcon, MinusSignIcon, PlusSignIcon, ViewIcon } from "@hugeicons/core-free-icons"

import { Dialog, DialogContent, DialogDescription, DialogTitle } from "../../src/components/ui/dialog"
import { Price } from "../../src/components/commerce"
import { cn, formatFCFA } from "../../src/lib/utils"
import { LOW_STOCK, products, SWATCHES, type ExampleProduct, type TemplateId } from "../data"
import { addToCart, lineKey, setLineQty, toggleFavorite, useProto } from "../store"
import { SmartImage } from "./fx"

const NB = " "
const focusRing = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"

const discount = (p: ExampleProduct) => (p.compareAt && p.compareAt > p.price ? Math.round((1 - p.price / p.compareAt) * 100) : 0)

/* ----------------------------------- Favori ----------------------------------- */

export function FavoriteButton({ product, className, size = "md" }: { product: ExampleProduct; className?: string; size?: "md" | "lg" }) {
  const { favorites } = useProto()
  const on = favorites.includes(product.id)
  const [pop, setPop] = useState(0)
  return (
    <button
      type="button"
      onClick={(e) => {
        e.preventDefault()
        e.stopPropagation()
        toggleFavorite(product.id)
        setPop((n) => n + 1)
      }}
      aria-pressed={on}
      aria-label={on ? `Retirer ${product.name} des favoris` : `Ajouter ${product.name} aux favoris`}
      className={cn("grid place-items-center rounded-full bg-white/90 text-[#1d1d1f] shadow-sm backdrop-blur transition-colors hover:bg-white", size === "md" ? "size-9" : "size-11", focusRing, className)}
    >
      <span key={pop} className={cn(pop > 0 && "sf-pop", "grid")}>
        <HugeiconsIcon icon={FavouriteIcon} strokeWidth={1.8} className={cn(size === "md" ? "size-[18px]" : "size-5", on && "fill-[#c2185b] text-[#c2185b]")} />
      </span>
    </button>
  )
}

/* ----------------------------------- Badges ----------------------------------- */

function Badges({ p, template }: { p: ExampleProduct; template: TemplateId }) {
  const sold = p.stock <= 0
  const pct = discount(p)
  const isNew = p.addedDaysAgo <= 7
  const base = template === "mode" ? "px-2 py-1 text-[11px] font-medium tracking-wide" : "rounded-full px-2.5 py-1 text-xs font-semibold"
  return (
    <span className="pointer-events-none absolute top-2.5 left-2.5 flex flex-col items-start gap-1">
      {sold ? (
        <span className={cn(base, "bg-white/95 text-[#1d1d1f]")}>Épuisé</span>
      ) : (
        <>
          {pct > 0 && <span className={cn(base, "bg-[#b3261e] text-white")}>−{pct}{NB}%</span>}
          {isNew && <span className={cn(base, "bg-white/95 text-[#1d1d1f]")}>Nouveau</span>}
        </>
      )}
    </span>
  )
}

function Swatches({ p }: { p: ExampleProduct }) {
  const colors = p.options.find((o) => o.name === "Coloris")?.values ?? []
  if (!colors.length) return null
  return (
    <span className="flex items-center gap-1.5" aria-label={`${colors.length} coloris`}>
      {colors.map((c) => (
        <span key={c} title={c} className="size-3.5 rounded-full shadow-[inset_0_0_0_1px_rgb(0_0_0/0.15)]" style={{ background: SWATCHES[c] ?? "#999" }} />
      ))}
    </span>
  )
}

/* ------------------------------ Carte produit ------------------------------ */

export function ProductCard({ product: p, template, onQuickView, priority }: { product: ExampleProduct; template: TemplateId; onQuickView?: (p: ExampleProduct) => void; priority?: boolean }) {
  const proto = useProto()
  const sold = p.stock <= 0
  const few = !sold && p.stock <= LOW_STOCK
  const [img1, img2] = p.images
  const href = `#/boutique/produit/${p.id}`
  const quick = () => (p.options.length ? onQuickView?.(p) : addToCart(p.id, {}, 1, p.stock))
  const inCart = proto.cart.find((l) => l.key === lineKey(p.id, {}))

  /* ---- Marché : carte pleine, ajout au panier direct ---- */
  if (template === "alimentation") {
    return (
      <article className="group sf-card-r relative flex h-full flex-col gap-3 bg-card p-2.5 shadow-card transition-[box-shadow,transform] duration-200 ease-[var(--ease-apple)] hover:shadow-pop active:scale-[0.985]">
        <a href={href} className={cn("relative block overflow-hidden rounded-[calc(var(--sf-card-radius)-4px)] bg-[#f4efe6]", focusRing)}>
          <SmartImage src={img1?.src} alt={img1?.alt ?? ""} width={600} height={600} loading={priority ? "eager" : "lazy"} className={cn("aspect-square w-full object-cover transition-transform duration-500 group-hover:scale-[1.04] motion-reduce:transition-none", sold && "opacity-50")} />
          <Badges p={p} template={template} />
        </a>
        <FavoriteButton product={p} className="absolute top-4 right-4" />
        <div className="flex flex-1 flex-col gap-0.5 px-1.5">
          <a href={href} className="line-clamp-2 min-h-6 leading-snug font-semibold hover:underline">{p.name}</a>
          <span className="text-xs text-muted-foreground">{p.details[0]?.value}</span>
        </div>
        <div className="flex items-end justify-between gap-2 px-1.5 pb-1">
          <div className="flex flex-col">
            {p.compareAt && <s className="text-xs text-muted-foreground tabular">{formatFCFA(p.compareAt)}</s>}
            <span className="text-lg font-bold tabular">{formatFCFA(p.price)}</span>
          </div>
          {sold ? (
            <span className="text-xs font-medium text-muted-foreground">Épuisé</span>
          ) : inCart && !p.options.length ? (
            <div className="flex shrink-0 items-center rounded-full bg-primary text-primary-foreground" role="group" aria-label={`Quantité de ${p.name} dans le panier`}>
              <button type="button" onClick={() => setLineQty(inCart.key, inCart.qty - 1)} aria-label="Retirer un" className={cn("grid size-10 place-items-center rounded-full", focusRing)}>
                <HugeiconsIcon icon={MinusSignIcon} strokeWidth={2.2} className="size-4" />
              </button>
              <output aria-live="polite" className="w-5 text-center text-sm font-semibold tabular">{inCart.qty}</output>
              <button type="button" onClick={() => setLineQty(inCart.key, Math.min(p.stock, inCart.qty + 1))} disabled={inCart.qty >= p.stock} aria-label="Ajouter un" className={cn("grid size-10 place-items-center rounded-full disabled:opacity-50", focusRing)}>
                <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2.2} className="size-4" />
              </button>
            </div>
          ) : (
            <button type="button" onClick={quick} aria-label={p.options.length ? `Choisir les options de ${p.name}` : `Ajouter ${p.name} au panier`} className={cn("grid size-10 shrink-0 place-items-center rounded-full bg-primary text-primary-foreground transition-transform active:scale-95", focusRing)}>
              <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2.2} className="size-5" />
            </button>
          )}
        </div>
      </article>
    )
  }

  /* ---- Élégance et Galerie : image en avant ---- */
  const portrait = template === "mode"
  return (
    <article className="group relative flex flex-col gap-3 transition-transform duration-200 ease-[var(--ease-apple)] active:scale-[0.985]">
      <div className={cn("sf-card-r relative overflow-hidden", portrait ? "bg-[#f1eeea]" : "bg-[#f3f2ef]")}>
        <a href={href} className={cn("block", focusRing)} tabIndex={-1} aria-hidden>
          <SmartImage src={img1?.src} alt="" width={600} height={portrait ? 750 : 600} loading={priority ? "eager" : "lazy"} className={cn("w-full object-cover transition-transform duration-700 ease-[var(--ease-apple)] group-hover:scale-[1.03] motion-reduce:transition-none", portrait ? "aspect-[4/5]" : "aspect-square", sold && "opacity-50")} />
          {img2 && !sold && (
            <img src={img2.src} alt="" loading="lazy" className={cn("absolute inset-0 hidden w-full object-cover opacity-0 transition-opacity duration-500 group-hover:opacity-100 motion-reduce:transition-none md:block", portrait ? "aspect-[4/5]" : "aspect-square")} />
          )}
        </a>
        <Badges p={p} template={template} />
        <FavoriteButton product={p} className="absolute top-2.5 right-2.5 z-10" />
        {!sold && (
          <div className="absolute inset-x-2.5 bottom-2.5 z-10 hidden translate-y-2 opacity-0 transition-all duration-300 ease-[var(--ease-apple)] group-focus-within:translate-y-0 group-focus-within:opacity-100 group-hover:translate-y-0 group-hover:opacity-100 md:flex md:gap-2">
            <button type="button" onClick={quick} className={cn("sf-btn-r h-10 flex-1 bg-white/95 text-sm font-semibold text-[#1d1d1f] shadow-sm backdrop-blur hover:bg-white", focusRing)}>
              {p.options.length ? "Choisir" : "Ajout rapide"}
            </button>
            {onQuickView && (
              <button type="button" onClick={() => onQuickView(p)} aria-label={`Aperçu rapide de ${p.name}`} className={cn("sf-btn-r grid size-10 place-items-center bg-white/95 text-[#1d1d1f] shadow-sm backdrop-blur hover:bg-white", focusRing)}>
                <HugeiconsIcon icon={ViewIcon} strokeWidth={1.8} className="size-[18px]" />
              </button>
            )}
          </div>
        )}
      </div>
      <div className={cn("flex flex-col gap-1", portrait ? "px-0" : "px-0.5")}>
        <a href={href} className={cn("leading-snug after:absolute after:inset-0 after:z-0", portrait ? "text-[0.9375rem]" : "text-[0.9375rem] font-semibold", "after:rounded-[var(--sf-card-radius)] focus-visible:outline-none focus-visible:after:outline-2 focus-visible:after:outline-offset-4 focus-visible:after:outline-ring")}>
          <span className="relative">{p.name}</span>
        </a>
        <div className="flex items-center justify-between gap-2">
          <Price amount={p.price} compareAt={p.compareAt} className={cn("text-sm", portrait && "text-[0.8125rem]")} />
          <Swatches p={p} />
        </div>
        {few && <span className="text-xs font-medium text-warning">Plus que {p.stock}</span>}
      </div>
    </article>
  )
}

/* ------------------------------ Rangée défilante ------------------------------ */

export function ProductRail({ items, template, onQuickView, label }: { items: ExampleProduct[]; template: TemplateId; onQuickView?: (p: ExampleProduct) => void; label: string }) {
  const ref = useRef<HTMLUListElement>(null)
  const by = (dir: 1 | -1) => ref.current?.scrollBy({ left: dir * ref.current.clientWidth * 0.8, behavior: "smooth" })
  // Les flèches n'apparaissent que si la rangée dépasse, et se grisent aux extrémités.
  const [edge, setEdge] = useState({ overflow: false, start: true, end: false })
  useEffect(() => {
    const el = ref.current
    if (!el) return
    const update = () => setEdge({ overflow: el.scrollWidth > el.clientWidth + 4, start: el.scrollLeft < 4, end: el.scrollLeft + el.clientWidth >= el.scrollWidth - 4 })
    update()
    el.addEventListener("scroll", update, { passive: true })
    const ro = new ResizeObserver(update)
    ro.observe(el)
    return () => {
      el.removeEventListener("scroll", update)
      ro.disconnect()
    }
  }, [items.length])
  const w = template === "mode" ? "w-[68%] sm:w-[40%] lg:w-[calc(25%-12px)]" : template === "alimentation" ? "w-[46%] sm:w-[30%] lg:w-[calc(20%-13px)]" : "w-[62%] sm:w-[36%] lg:w-[calc(25%-15px)]"
  return (
    <div>
      <ul ref={ref} aria-label={label} className="-mx-5 flex snap-x snap-mandatory gap-4 overflow-x-auto scroll-smooth px-5 pb-2 [scrollbar-width:none] md:-mx-10 md:px-10 [&::-webkit-scrollbar]:hidden">
        {items.map((p, i) => (
          <li key={p.id} className={cn("shrink-0 snap-start", w)}>
            <ProductCard product={p} template={template} onQuickView={onQuickView} priority={i < 2} />
          </li>
        ))}
      </ul>
      <div className={cn("mt-4 hidden justify-end gap-2", edge.overflow && "md:flex")}>
        <button type="button" disabled={edge.start} onClick={() => by(-1)} aria-label={`Défiler ${label} vers la gauche`} className={cn("sf-btn-r grid size-11 place-items-center border border-border bg-background transition-opacity hover:bg-accent disabled:opacity-35", focusRing)}>
          <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-4" />
        </button>
        <button type="button" disabled={edge.end} onClick={() => by(1)} aria-label={`Défiler ${label} vers la droite`} className={cn("sf-btn-r grid size-11 place-items-center border border-border bg-background transition-opacity hover:bg-accent disabled:opacity-35", focusRing)}>
          <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4" />
        </button>
      </div>
    </div>
  )
}

/* ------------------------------ Aperçu rapide ------------------------------ */

export function QuickView({ product, template, onClose }: { product: ExampleProduct | null; template: TemplateId; onClose: () => void }) {
  const [choice, setChoice] = useState<Record<string, string>>({})
  const p = product
  const values = p ? Object.fromEntries(p.options.map((o) => [o.name, choice[o.name] ?? o.values[0]!])) : {}
  return (
    <Dialog open={!!p} onOpenChange={(o) => { if (!o) { onClose(); setChoice({}) } }}>
      <DialogContent className="max-w-3xl gap-0 overflow-hidden p-0 sm:max-w-3xl">
        {p && (
          <div className="grid md:grid-cols-2">
            <img src={p.images[0]?.src} alt={p.images[0]?.alt ?? ""} className={cn("w-full bg-muted object-cover", template === "mode" ? "aspect-[4/5]" : "aspect-square")} />
            <div className="flex flex-col gap-5 p-6 md:p-8">
              <div className="flex flex-col gap-2">
                <DialogTitle className="sf-display text-2xl leading-tight">{p.name}</DialogTitle>
                <Price amount={p.price} compareAt={p.compareAt} className="text-lg" />
                <DialogDescription className="line-clamp-3">{p.description}</DialogDescription>
              </div>
              {p.options.map((o) => (
                <OptionPicker key={o.name} name={o.name} values={o.values} value={values[o.name]!} onChange={(v) => setChoice((c) => ({ ...c, [o.name]: v }))} idPrefix="qv" />
              ))}
              <div className="mt-auto flex flex-col gap-2">
                <button
                  type="button"
                  onClick={() => {
                    addToCart(p.id, values, 1, p.stock)
                    onClose()
                    setChoice({})
                  }}
                  className={cn("sf-btn-r h-12 bg-primary text-base font-semibold text-primary-foreground transition-transform active:scale-[0.98]", focusRing)}
                >
                  Ajouter au panier
                </button>
                <a href={`#/boutique/produit/${p.id}`} onClick={onClose} className="inline-flex min-h-11 items-center justify-center text-sm font-medium underline-offset-4 hover:underline">
                  Voir tous les détails
                </a>
              </div>
            </div>
          </div>
        )}
      </DialogContent>
    </Dialog>
  )
}

/** Choix d'une option : pastilles de couleur réelle pour les coloris, boutons pour le reste. */
export function OptionPicker({ name, values, value, onChange, idPrefix }: { name: string; values: string[]; value: string; onChange: (v: string) => void; idPrefix: string }) {
  const colors = name === "Coloris"
  return (
    <fieldset className="flex flex-col gap-2.5">
      <legend className="mb-2.5 text-sm">
        <span className="font-semibold">{name}</span>
        <span className="text-muted-foreground">{NB}: {value}</span>
      </legend>
      <div className="flex flex-wrap gap-2">
        {values.map((v) => (
          <label key={v} className="relative">
            <input type="radio" name={`${idPrefix}-${name}`} value={v} checked={value === v} onChange={() => onChange(v)} className="peer sr-only" />
            {colors ? (
              <span className="grid size-11 cursor-pointer place-items-center rounded-full shadow-[inset_0_0_0_1px_var(--border)] transition-shadow peer-checked:shadow-[inset_0_0_0_2px_var(--foreground)] peer-focus-visible:ring-[3px] peer-focus-visible:ring-ring/50">
                <span className="size-8 rounded-full shadow-[inset_0_0_0_1px_rgb(0_0_0/0.15)]" style={{ background: SWATCHES[v] ?? "#999" }} />
                <span className="sr-only">{v}</span>
              </span>
            ) : (
              <span className="sf-btn-r inline-flex h-11 min-w-12 cursor-pointer items-center justify-center bg-card px-4 text-sm shadow-[inset_0_0_0_1px_var(--border)] transition-shadow hover:shadow-[inset_0_0_0_1px_var(--muted-foreground)] peer-checked:font-semibold peer-checked:shadow-[inset_0_0_0_2px_var(--foreground)] peer-focus-visible:ring-[3px] peer-focus-visible:ring-ring/50">
                {v}
              </span>
            )}
          </label>
        ))}
      </div>
    </fieldset>
  )
}

export function SectionHead({ id, title, href, link = "Tout voir", children, template }: { id: string; title: ReactNode; href?: string; link?: string; children?: ReactNode; template: TemplateId }) {
  return (
    <div className="flex items-end justify-between gap-4">
      <div className="flex flex-col gap-1.5">
        <h2 id={id} className={cn("sf-display text-balance", template === "mode" ? "text-[2rem] leading-none md:text-[2.75rem]" : "text-[1.75rem] leading-tight md:text-[2.25rem]")}>{title}</h2>
        {children}
      </div>
      {href && (
        <a href={href} className="inline-flex min-h-11 shrink-0 items-center gap-1 text-sm font-semibold underline-offset-4 hover:underline">
          {link}
          <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4" />
        </a>
      )}
    </div>
  )
}

/** Vus récemment : uniquement les fiches que ce client a ouvertes, sur cet appareil. */
export function RecentlyViewed({ template, onQuickView, exclude }: { template: TemplateId; onQuickView?: (p: ExampleProduct) => void; exclude?: string }) {
  const { viewed } = useProto()
  const items = viewed.filter((id) => id !== exclude).map((id) => products.find((p) => p.id === id)).filter((p): p is ExampleProduct => !!p && p.status === "actif")
  if (!items.length) return null
  return (
    <section aria-labelledby="recent" className="flex flex-col gap-6">
      <SectionHead id="recent" title="Vus récemment" template={template} />
      <ProductRail items={items} template={template} onQuickView={onQuickView} label="Produits vus récemment" />
    </section>
  )
}

