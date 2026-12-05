import "./storefront.css"
import { useEffect, useMemo, useRef, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  ArrowDown01Icon,
  CheckmarkBadge01Icon,
  ArrowLeft01Icon,
  Cancel01Icon,
  FavouriteIcon,
  Location01Icon,
  Menu01Icon,
  PlusSignIcon,
  Search01Icon,
  Settings02Icon,
  ShoppingBag02Icon,
  UserCircleIcon,
  WifiDisconnected01Icon,
} from "@hugeicons/core-free-icons"

import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"
import { Popover, PopoverContent, PopoverDescription, PopoverHeader, PopoverTitle, PopoverTrigger } from "../../src/components/ui/popover"
import { Sheet, SheetClose, SheetContent, SheetDescription, SheetTitle } from "../../src/components/ui/sheet"
import { Switch } from "../../src/components/ui/switch"
import { ThemeToggle } from "../../src/components/theme-toggle"
import { Price } from "../../src/components/commerce"
import { cn, formatFCFA } from "../../src/lib/utils"
import { products, shopExample, type ExampleProduct, type TemplateId } from "../data"
import { addToCart, cartCount, setLineQty, setProto, useProto } from "../store"
import { cartSubtotal, optionText, productOf, Stepper } from "./lib"
import { examplePhone, formatPhone, getCountry, intlPhone, phoneDigits, phoneError } from "../../src/lib/countries"
import { AnnouncementBar, PromoTile } from "./ads"
import { startTranslation } from "./i18n"
import { currentUnderline, isCurrent, useHash } from "../use-hash"

export const NB = " "
export const visibleProducts = products.filter((p) => p.status === "actif")
export const categories = [...new Set(visibleProducts.map((p) => p.category))]
export const collectionHref = (c?: string | null) => (c ? `#/boutique/collection/${encodeURIComponent(c)}` : "#/boutique/collection")

const focusRing = "focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"

/** Lien de menu, souligné quand il mène à la page affichée. */
function NavLink({ href, className, children }: { href: string; className?: string; children: ReactNode }) {
  const hash = useHash()
  return (
    <a href={href} aria-current={isCurrent(hash, href) ? "page" : undefined} className={cn(className, currentUnderline)}>
      {children}
    </a>
  )
}
const iconBtn = cn("relative grid size-11 place-items-center rounded-full text-[inherit] hover:bg-accent", focusRing)

/* --------------------------- Couleur de la boutique --------------------------- */

function mix(hex: string, target: number, t: number) {
  const n = parseInt(hex.slice(1), 16)
  const c = [(n >> 16) & 255, (n >> 8) & 255, n & 255].map((v) => Math.round(v + (target - v) * t))
  return `#${c.map((v) => v.toString(16).padStart(2, "0")).join("")}`
}

/**
 * La couleur choisie par le commerçant remplace l'indigo de Butiki dans sa boutique.
 * Elle est posée sur <body> pour s'appliquer aussi aux panneaux (menu, panier) ouverts par-dessus la page.
 * Les 6 couleurs proposées gardent un contraste d'au moins 4,5:1 avec le texte blanc.
 * Le quasi-noir devient blanc en sombre, sinon les boutons disparaîtraient.
 */
function storeThemeCss(color: string) {
  const isInk = color.toLowerCase() === "#1d1d1f"
  return `
body.store-theme{--primary:${color};--primary-foreground:#fff;--primary-ink:${color};--ring:${color}}
.dark body.store-theme{--primary:${isInk ? "#f5f5f7" : mix(color, 255, 0.12)};--primary-foreground:${isInk ? "#1d1d1f" : "#fff"};--primary-ink:${mix(color, 255, 0.55)};--ring:${mix(color, 255, 0.4)}}`
}

/* ------------------------- Installation (PWA, A.5.2) ------------------------- */

type InstallEvent = Event & { prompt: () => Promise<void> }
let deferredInstall: InstallEvent | null = null
if (typeof window !== "undefined") {
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault()
    deferredInstall = e as InstallEvent
  })
}

function InstallButton() {
  return (
    <button
      type="button"
      className="inline-flex min-h-8 items-center underline-offset-2 hover:text-foreground hover:underline"
      onClick={async () => {
        if (deferredInstall) {
          await deferredInstall.prompt()
          deferredInstall = null
        } else {
          toast("Ajouter la boutique à l’écran d’accueil", {
            description: "Android\u00a0: menu ⋮ du navigateur, puis «\u00a0Ajouter à l’écran d’accueil\u00a0». iPhone\u00a0: bouton Partager, puis «\u00a0Sur l’écran d’accueil\u00a0».",
          })
        }
      }}
    >
      Installer sur mon téléphone
    </button>
  )
}

/* ------------------------------- Connexion ------------------------------- */

export function useOnline() {
  const [online, setOnline] = useState(() => (typeof navigator === "undefined" ? true : navigator.onLine))
  useEffect(() => {
    const on = () => setOnline(true)
    const off = () => setOnline(false)
    window.addEventListener("online", on)
    window.addEventListener("offline", off)
    return () => {
      window.removeEventListener("online", on)
      window.removeEventListener("offline", off)
    }
  }, [])
  return online
}

/* ----------------------------- Panneau prototype ----------------------------- */

/** Réglages de démonstration, clairement séparés de la boutique : ils n'existent pas pour un vrai client. */
function ProtoPanel() {
  const proto = useProto()
  const rows: Array<{ id: string; label: string; hint?: string; checked: boolean; set: (v: boolean) => void }> = [
    { id: "pp-wave", label: "Wave connecté", checked: proto.wave.connected, set: (v) => setProto({ wave: { connected: v, label: v ? "Compte d’exemple" : null } }) },
    { id: "pp-card", label: "Carte connectée", checked: proto.card.connected, set: (v) => setProto({ card: { connected: v, label: v ? "Compte d’exemple" : null } }) },
    { id: "pp-cod", label: "Paiement à la livraison", checked: proto.cod, set: (v) => setProto({ cod: v }) },
    { id: "pp-down", label: "Wave indisponible", hint: "Comme si Wave ne répondait plus", checked: proto.waveDown, set: (v) => setProto({ waveDown: v }) },
    { id: "pp-pub", label: "Boutique publiée", checked: proto.published, set: (v) => setProto({ published: v }) },
    { id: "pp-kyc", label: "Identité du vendeur vérifiée", hint: "Affiche « Vendeur vérifié par Butiki »", checked: proto.kyc === "verifiee", set: (v) => setProto({ kyc: v ? "verifiee" : "aucune" }) },
  ]
  return (
    <Popover>
      <PopoverTrigger asChild>
        <Button size="sm" variant="outline" className="h-8 bg-card">
          <HugeiconsIcon icon={Settings02Icon} strokeWidth={2} />
          Simuler
        </Button>
      </PopoverTrigger>
      <PopoverContent align="end" className="w-72">
        <PopoverHeader>
          <PopoverTitle>Réglages du prototype</PopoverTitle>
          <PopoverDescription>Pour voir la boutique dans chaque situation. Vos clients ne voient pas ce menu.</PopoverDescription>
        </PopoverHeader>
        <div className="mt-3 flex flex-col gap-1.5">
          <p id="pp-tpl" className="text-sm">Modèle de boutique</p>
          <div role="radiogroup" aria-labelledby="pp-tpl" className="grid grid-cols-3 gap-1 rounded-xl bg-muted p-1">
            {(Object.keys(TEMPLATE_NAMES) as TemplateId[]).map((k) => (
              <button key={k} type="button" role="radio" aria-checked={proto.template === k} onClick={() => setProto({ template: k })} className={cn("h-9 rounded-lg text-sm font-medium", proto.template === k ? "bg-card shadow-card" : "text-muted-foreground hover:text-foreground", focusRing)}>
                {TEMPLATE_NAMES[k]}
              </button>
            ))}
          </div>
        </div>
        <div className="mt-3 flex flex-col gap-1.5">
          <p id="pp-lang" className="text-sm">Langue de la boutique</p>
          <div role="radiogroup" aria-labelledby="pp-lang" className="grid grid-cols-2 gap-1 rounded-xl bg-muted p-1">
            {(["fr", "en"] as const).map((k) => (
              <button key={k} type="button" role="radio" aria-checked={(proto.storeLang ?? getCountry().lang ?? "fr") === k} onClick={() => setProto({ storeLang: k })} className={cn("h-9 rounded-lg text-sm font-medium", (proto.storeLang ?? getCountry().lang ?? "fr") === k ? "bg-card shadow-card" : "text-muted-foreground hover:text-foreground", focusRing)}>
                {k === "fr" ? "Français" : "English"}
              </button>
            ))}
          </div>
        </div>
        <ul className="mt-2 flex flex-col">
          {rows.map((r) => (
            <li key={r.id} className="flex min-h-11 items-center justify-between gap-3 border-b border-border/70 py-1.5 last:border-0">
              <label htmlFor={r.id} className="flex flex-col text-sm">
                {r.label}
                {r.hint && <span className="text-xs text-muted-foreground">{r.hint}</span>}
              </label>
              <Switch id={r.id} checked={r.checked} onCheckedChange={r.set} />
            </li>
          ))}
        </ul>
      </PopoverContent>
    </Popover>
  )
}

/* ------------------------------- Panneaux ------------------------------- */

function PanelClose({ label = "Fermer" }: { label?: string }) {
  return (
    <SheetClose className={cn(iconBtn, "-mr-2 text-muted-foreground")} aria-label={label}>
      <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-5" />
    </SheetClose>
  )
}

/** Barre de progression vers la livraison offerte. */
export function FreeShippingMeter({ subtotal }: { subtotal: number }) {
  const from = useProto().freeFrom
  if (!Number.isFinite(from)) return null
  const left = Math.max(0, from - subtotal)
  return (
    <div className="flex flex-col gap-2">
      <p className="text-sm">
        {left === 0 ? (
          <span className="font-medium text-success">La livraison vous est offerte.</span>
        ) : (
          <>
            Plus que <span className="font-semibold tabular">{formatFCFA(left)}</span> pour la livraison offerte.
          </>
        )}
      </p>
      <div className="h-1.5 overflow-hidden rounded-full bg-muted" aria-hidden>
        <div className="h-full rounded-full bg-primary transition-[width] duration-500 ease-[var(--ease-apple)]" style={{ width: `${Math.min(100, (subtotal / from) * 100)}%` }} />
      </div>
    </div>
  )
}

/** Mini-panier qui s'ouvre sur le côté après un ajout, sans quitter la page. */
function CartDrawer() {
  const { cart, cartOpen } = useProto()
  const subtotal = cartSubtotal(cart)
  const count = cartCount(cart)
  return (
    <Sheet open={cartOpen} onOpenChange={(o) => setProto({ cartOpen: o })}>
      <SheetContent side="right" showCloseButton={false} className="w-full gap-0 sm:max-w-md">
        <div className="flex items-center justify-between border-b border-border/70 px-5 py-3">
          <SheetTitle className="text-lg">Panier{count > 0 && <span className="font-normal text-muted-foreground tabular"> ({count})</span>}</SheetTitle>
          <PanelClose label="Fermer le panier" />
        </div>
        <SheetDescription className="sr-only">Articles ajoutés et total</SheetDescription>
        {cart.length === 0 ? (
          <div className="flex flex-1 flex-col items-center justify-center gap-3 px-6 text-center">
            <HugeiconsIcon icon={ShoppingBag02Icon} strokeWidth={1.6} className="size-10 text-muted-foreground" />
            <p className="font-medium">Votre panier est vide</p>
            <Button asChild variant="outline" className="h-11 rounded-full px-6" onClick={() => setProto({ cartOpen: false })}>
              <a href={collectionHref()}>Voir les produits</a>
            </Button>
          </div>
        ) : (
          <>
            <div className="border-b border-border/70 px-5 py-4">
              <FreeShippingMeter subtotal={subtotal} />
            </div>
            <div className="flex-1 overflow-y-auto">
            <ul className="px-5">
              {cart.map((l) => {
                const p = productOf(l)
                return (
                  <li key={l.key} className="flex gap-3 border-b border-border/70 py-4 last:border-0">
                    <img src={p.images[0]?.src} alt="" width={80} height={80} className="size-20 shrink-0 rounded-xl bg-muted object-cover" />
                    <div className="flex min-w-0 flex-1 flex-col gap-2">
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <p className="leading-snug font-medium">{p.name}</p>
                          {optionText(l) && <p className="text-sm text-muted-foreground">{optionText(l)}</p>}
                        </div>
                        <span className="shrink-0 text-sm font-medium tabular">{formatFCFA(p.price * l.qty)}</span>
                      </div>
                      <Stepper value={l.qty} max={p.stock} label={p.name} onChange={(v) => setLineQty(l.key, v)} />
                    </div>
                  </li>
                )
              })}
            </ul>
            <CartSuggestions />
            </div>
            <div className="flex flex-col gap-3 border-t border-border/70 px-5 pt-4 pb-[calc(1rem+env(safe-area-inset-bottom))]">
              <div className="flex items-baseline justify-between">
                <span className="font-medium">Sous-total</span>
                <span className="text-lg font-semibold tabular">{formatFCFA(subtotal)}</span>
              </div>
              <Button asChild size="lg" className="h-12 rounded-full text-base" onClick={() => setProto({ cartOpen: false })}>
                <a href="#/boutique/commande">Commander</a>
              </Button>
              <Button asChild variant="ghost" className="h-11 rounded-full" onClick={() => setProto({ cartOpen: false })}>
                <a href="#/boutique/panier">Voir le panier</a>
              </Button>
            </div>
          </>
        )}
      </SheetContent>
    </Sheet>
  )
}

/** « Complétez votre panier » : petits prix disponibles, absents du panier. */
function CartSuggestions() {
  const { cart } = useProto()
  const inCart = new Set(cart.map((l) => l.productId))
  const list = visibleProducts.filter((p) => p.stock > 0 && !inCart.has(p.id) && p.price <= 8000).slice(0, 4)
  if (!list.length) return null
  return (
    <section aria-labelledby="cart-sugg" className="flex flex-col gap-3 border-t border-border/70 py-4">
      <h3 id="cart-sugg" className="px-5 text-sm font-semibold">Complétez votre panier</h3>
      <ul className="flex gap-3 overflow-x-auto px-5 pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        {list.map((p) => (
          <li key={p.id} className="flex w-36 shrink-0 flex-col gap-2">
            <img src={p.images[0]?.src} alt="" width={144} height={144} loading="lazy" className="aspect-square w-full rounded-xl bg-muted object-cover" />
            <div className="flex flex-col">
              <span className="truncate text-sm font-medium">{p.name}</span>
              <span className="text-sm text-muted-foreground tabular">{formatFCFA(p.price)}</span>
            </div>
            <button
              type="button"
              onClick={() => addToCart(p.id, Object.fromEntries(p.options.map((o) => [o.name, o.values[0] ?? ""])), 1, p.stock)}
              aria-label={`Ajouter ${p.name} au panier`}
              className={cn("inline-flex h-10 items-center justify-center gap-1 rounded-full bg-muted text-sm font-semibold hover:bg-accent", focusRing)}
            >
              <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} className="size-4" />
              Ajouter
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}

/** Menu de navigation sur mobile. */
function MenuDrawer({ open, onOpenChange, shopName }: { open: boolean; onOpenChange: (o: boolean) => void; shopName: string }) {
  const link = cn("flex min-h-12 items-center rounded-xl px-3 text-lg hover:bg-accent", focusRing)
  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="left" showCloseButton={false} className="w-[85%] gap-0 sm:max-w-sm">
        <div className="flex items-center justify-between px-5 py-3">
          <SheetTitle className="text-lg">{shopName}</SheetTitle>
          <PanelClose label="Fermer le menu" />
        </div>
        <SheetDescription className="sr-only">Pages de la boutique</SheetDescription>
        <nav aria-label="Menu" className="flex flex-col gap-0.5 px-2" onClick={(e) => (e.target as HTMLElement).closest("a") && onOpenChange(false)}>
          <NavLink href="#/boutique" className={link}>Accueil</NavLink>
          <NavLink href={collectionHref()} className={link}>Tous les produits</NavLink>
          <NavLink href={`${collectionHref()}?tri=promotions`} className={link}>Promotions</NavLink>
          {categories.map((c) => {
            const img = visibleProducts.find((p) => p.category === c)?.images[0]
            return (
              <NavLink key={c} href={collectionHref(c)} className={cn(link, "gap-3")}>
                {img && <img src={img.src} alt="" width={40} height={40} loading="lazy" className="size-10 rounded-lg bg-muted object-cover" />}
                {c}
              </NavLink>
            )
          })}
          <div className="my-2 h-px bg-border/70" />
          <NavLink href="#/boutique/favoris" className={cn(link, "text-base text-muted-foreground")}>Mes favoris</NavLink>
          <NavLink href="#/boutique/compte" className={cn(link, "text-base text-muted-foreground")}>Mon compte</NavLink>
          <NavLink href="#/boutique/a-propos" className={cn(link, "text-base text-muted-foreground")}>À propos</NavLink>
          <NavLink href="#/boutique/livraison-retours" className={cn(link, "text-base text-muted-foreground")}>Livraison et retours</NavLink>
          <NavLink href="#/boutique/contact" className={cn(link, "text-base text-muted-foreground")}>Contact</NavLink>
        </nav>
      </SheetContent>
    </Sheet>
  )
}

/** Recherche instantanée dans les produits. */
function SearchDrawer({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const [q, setQ] = useState("")
  // Recherche sans tenir compte des accents ni des majuscules : « epicerie » trouve « Épicerie ».
  const fold = (x: string) => x.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase()
  const term = fold(q.trim())
  const results = useMemo(
    () => (term ? visibleProducts.filter((p) => fold(`${p.name} ${p.category} ${p.description}`).includes(term)) : []),
    [term], // eslint-disable-line react-hooks/exhaustive-deps
  )
  const SUGGESTIONS = ["Pagne", "Perles", "Karité", "Bissap", "Wax"]
  return (
    <Sheet
      open={open}
      onOpenChange={(o) => {
        onOpenChange(o)
        if (!o) setQ("")
      }}
    >
      <SheetContent side="top" showCloseButton={false} className="max-h-[85svh] gap-0">
        <SheetTitle className="sr-only">Rechercher</SheetTitle>
        <SheetDescription className="sr-only">Les résultats s’affichent pendant la saisie</SheetDescription>
        <div className="mx-auto flex w-full max-w-3xl items-center gap-2 px-4 py-3">
          <div className="relative flex-1">
            <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="pointer-events-none absolute top-1/2 left-3.5 size-5 -translate-y-1/2 text-muted-foreground" />
            <input
              type="search"
              autoFocus
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Rechercher un produit"
              aria-label="Rechercher un produit"
              className="h-12 w-full rounded-full bg-muted pr-4 pl-11 text-base outline-none placeholder:text-muted-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50"
            />
          </div>
          <PanelClose label="Fermer la recherche" />
        </div>
        {!term && (
          <div className="mx-auto flex w-full max-w-3xl flex-col gap-5 overflow-y-auto px-4 pb-6">
            <div className="flex flex-col gap-2">
              <p className="px-1 text-sm font-semibold">Suggestions</p>
              <ul className="flex flex-wrap gap-2">
                {SUGGESTIONS.map((x) => (
                  <li key={x}>
                    <button type="button" onClick={() => setQ(x)} className={cn("inline-flex h-10 items-center gap-2 rounded-full bg-card px-4 text-sm shadow-[inset_0_0_0_1px_var(--border)] hover:bg-accent", focusRing)}>
                      <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="size-3.5 text-muted-foreground" />
                      {x}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
            <div className="flex flex-col gap-2">
              <p className="px-1 text-sm font-semibold">Rayons</p>
              <ul className="grid grid-cols-2 gap-2 sm:grid-cols-3">
                {categories.map((c) => {
                  const img = visibleProducts.find((p) => p.category === c)?.images[0]
                  return (
                    <li key={c}>
                      <a href={collectionHref(c)} onClick={() => onOpenChange(false)} className={cn("flex items-center gap-3 rounded-xl p-2 hover:bg-accent/60", focusRing)}>
                        {img && <img src={img.src} alt="" width={44} height={44} className="size-11 rounded-lg bg-muted object-cover" />}
                        <span className="font-medium">{c}</span>
                      </a>
                    </li>
                  )
                })}
              </ul>
            </div>
          </div>
        )}
        {term && (
          <div className="mx-auto w-full max-w-3xl overflow-y-auto px-4 pb-5">
            <p aria-live="polite" className="px-1 pb-2 text-sm text-muted-foreground">
              {results.length ? `${results.length} produit${results.length > 1 ? "s" : ""}` : `Aucun produit pour «${NB}${q.trim()}${NB}»`}
            </p>
            <ul className="flex flex-col">
              {results.map((p) => (
                <li key={p.id}>
                  <a
                    href={`#/boutique/produit/${p.id}`}
                    onClick={() => onOpenChange(false)}
                    className={cn("flex items-center gap-3 rounded-xl p-2 hover:bg-accent/50", focusRing)}
                  >
                    <img src={p.images[0]?.src} alt="" width={56} height={56} className="size-14 rounded-lg bg-muted object-cover" />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{p.name}</span>
                      <span className="text-sm text-muted-foreground">{p.category}</span>
                    </span>
                    <Price amount={p.price} className="text-sm" />
                  </a>
                </li>
              ))}
            </ul>
          </div>
        )}
      </SheetContent>
    </Sheet>
  )
}

/* ------------------------------- Cadre ------------------------------- */

/** Pastille du panier qui rebondit quand le nombre d'articles augmente. */
function CartBadge({ count }: { count: number }) {
  const prev = useRef(count)
  const [bump, setBump] = useState(0)
  useEffect(() => {
    if (count > prev.current) setBump((b) => b + 1)
    prev.current = count
  }, [count])
  if (!count) return null
  return (
    <span key={bump} aria-hidden className={cn("absolute top-1 right-0.5 grid h-5 min-w-5 place-items-center rounded-full bg-primary px-1 text-[11px] font-semibold text-primary-foreground tabular", bump > 0 && "sf-bump")}>
      {count}
    </span>
  )
}

/** Méga-menu « Boutique » sur ordinateur : rayons en images et une promotion. */
function MegaMenu({ label = "Boutique", light, current }: { label?: string; light?: boolean; current?: boolean }) {
  const [open, setOpen] = useState(false)
  const tiles = useProto().ads.tiles.filter((t) => t.active)
  const close = useRef<number | null>(null)
  const show = () => {
    if (close.current) window.clearTimeout(close.current)
    setOpen(true)
  }
  const hide = () => {
    close.current = window.setTimeout(() => setOpen(false), 120)
  }
  return (
    <li className="static" onMouseEnter={show} onMouseLeave={hide} onKeyDown={(e) => e.key === "Escape" && setOpen(false)}>
      <button
        type="button"
        aria-expanded={open}
        aria-controls="mega-menu"
        data-current={current || undefined}
        onClick={() => setOpen((o) => !o)}
        className={cn("inline-flex min-h-10 items-center gap-1 data-[current]:underline data-[current]:decoration-[1.5px] data-[current]:underline-offset-[10px]", light ? "hover:opacity-80" : "hover:text-primary-ink", focusRing)}
      >
        {label}
        <HugeiconsIcon icon={ArrowDown01Icon} strokeWidth={2} className={cn("size-3.5 transition-transform", open && "rotate-180")} />
      </button>
      <div
        id="mega-menu"
        hidden={!open}
        className="absolute inset-x-0 top-full z-40 border-b border-border/60 bg-background text-foreground shadow-pop"
        onFocus={show}
        onBlur={(e) => !e.currentTarget.contains(e.relatedTarget as Node) && setOpen(false)}
      >
        <div className="mx-auto grid max-w-7xl gap-8 px-10 py-8 md:grid-cols-[1fr_1fr_1.2fr]">
          <div className="flex flex-col gap-1">
            <p className="mb-2 text-xs font-semibold tracking-wide text-muted-foreground">Rayons</p>
            <a href={collectionHref()} onClick={() => setOpen(false)} className="sf-display py-1.5 text-2xl hover:text-primary-ink">Tout voir</a>
            {categories.map((c) => (
              <a key={c} href={collectionHref(c)} onClick={() => setOpen(false)} className="sf-display py-1.5 text-2xl hover:text-primary-ink">{c}</a>
            ))}
          </div>
          <div className="flex flex-col gap-1">
            <p className="mb-2 text-xs font-semibold tracking-wide text-muted-foreground">À ne pas manquer</p>
            <a href={`${collectionHref()}?tri=nouveautes`} onClick={() => setOpen(false)} className="py-1.5 hover:text-primary-ink">Nouveautés</a>
            <a href={`${collectionHref()}?tri=promotions`} onClick={() => setOpen(false)} className="py-1.5 hover:text-primary-ink">Promotions</a>
            <a href={`${collectionHref()}?prix=petit`} onClick={() => setOpen(false)} className="py-1.5 hover:text-primary-ink">Petits prix</a>
            <a href="#/boutique/favoris" onClick={() => setOpen(false)} className="py-1.5 hover:text-primary-ink">Mes favoris</a>
          </div>
          <div className="grid grid-cols-2 gap-3">
            {tiles.slice(0, 2).map((t) => (
              <PromoTile key={t.id} t={t} className="min-h-[220px]" />
            ))}
          </div>
        </div>
      </div>
    </li>
  )
}

/** Inscription aux nouveautés par SMS (le client donne son accord explicitement). */
function Newsletter({ dark }: { dark?: boolean }) {
  const [phone, setPhone] = useState("")
  const [done, setDone] = useState(false)
  const err = phone && phoneError(phone)
  return done ? (
    <p role="status" className="text-sm font-medium">Merci{NB}! Vous recevrez les nouveautés par SMS. Répondez STOP pour arrêter.</p>
  ) : (
    <form
      noValidate
      onSubmit={(e) => {
        e.preventDefault()
        if (!phone || err) return
        setDone(true)
      }}
      className="flex flex-col gap-2"
    >
      <label htmlFor="nl-phone" className="text-sm">Recevez les nouveautés et les promotions par SMS, deux fois par mois au plus.</label>
      <div className={cn("flex overflow-hidden sf-btn-r", dark ? "bg-white/10" : "bg-background shadow-[inset_0_0_0_1px_var(--border)]")}>
        <span className={cn("grid place-items-center pl-4 text-sm tabular", dark ? "text-white/70" : "text-muted-foreground")}>+{getCountry().dial}</span>
        <input
          id="nl-phone"
          type="tel"
          inputMode="tel"
          autoComplete="tel-national"
          value={formatPhone(phone)}
          onChange={(e) => setPhone(phoneDigits(e.target.value))}
          aria-invalid={!!err || undefined}
          aria-describedby={err ? "nl-err" : undefined}
          className={cn("h-12 min-w-0 flex-1 bg-transparent px-3 text-base tabular outline-none", dark && "text-white placeholder:text-white/50")}
          placeholder={formatPhone(examplePhone())}
        />
        <button type="submit" className={cn("m-1 sf-btn-r px-4 text-sm font-semibold", dark ? "bg-white text-[#111]" : "bg-primary text-primary-foreground", focusRing)}>S’inscrire</button>
      </div>
      {err && <p id="nl-err" className={cn("text-sm", dark ? "text-[#ffb4a8]" : "text-danger")}>{err}</p>}
    </form>
  )
}

export function StoreFrame({ children, minimal = false, overlay = false }: { children: ReactNode; minimal?: boolean; overlay?: boolean }) {
  const proto = useProto()
  const t = proto.template
  const online = useOnline()
  const count = cartCount(proto.cart)
  const [menu, setMenu] = useState(false)
  const [search, setSearch] = useState(false)
  const [scrolled, setScrolled] = useState(false)
  const hash = useHash()
  const onCollection = hash.startsWith(collectionHref())

  useEffect(() => {
    document.body.classList.add("store-theme")
    return () => document.body.classList.remove("store-theme")
  }, [])
  // Langue de la boutique : celle du pays (anglais en Ouganda, Gambie, Sierra Leone), ou le choix du prototype.
  const lang = proto.storeLang ?? getCountry().lang ?? "fr"
  useEffect(() => (lang === "en" ? startTranslation() : undefined), [lang])
  // Les panneaux (panier, recherche, aperçu rapide) s'ouvrent hors du cadre : ils reprennent le modèle via <body>.
  useEffect(() => {
    document.body.dataset.template = t
    return () => {
      delete document.body.dataset.template
    }
  }, [t])
  useEffect(() => {
    if (!overlay) return
    const onScroll = () => setScrolled(window.scrollY > 40)
    onScroll()
    window.addEventListener("scroll", onScroll, { passive: true })
    return () => window.removeEventListener("scroll", onScroll)
  }, [overlay])

  const methods = [proto.wave.connected && "Wave", proto.card.connected && "Carte Visa", proto.cod && "À la livraison"].filter(Boolean) as string[]
  const transparent = overlay && !scrolled && t === "mode"
  const subtotal = cartSubtotal(proto.cart)

  const icons = (
    <div className="flex items-center justify-end gap-0.5">
      {!minimal && t !== "alimentation" && (
        <button type="button" className={iconBtn} aria-label="Rechercher" onClick={() => setSearch(true)}>
          <HugeiconsIcon icon={Search01Icon} strokeWidth={1.7} className="size-[22px]" />
        </button>
      )}
      <span className="hidden lg:block"><ThemeToggle /></span>
      {!minimal && (
        <>
          <a href="#/boutique/compte" className={cn(iconBtn, "hidden md:grid")} aria-label={proto.account ? `Mon compte${NB}: ${proto.account.name}` : "Se connecter"}>
            <HugeiconsIcon icon={UserCircleIcon} strokeWidth={1.7} className="size-6" />
          </a>
          <a href="#/boutique/favoris" className={cn(iconBtn, "hidden sm:grid")} aria-label={`Favoris${NB}: ${proto.favorites.length}`}>
            <HugeiconsIcon icon={FavouriteIcon} strokeWidth={1.7} className="size-6" />
            {proto.favorites.length > 0 && <span aria-hidden className="absolute top-1.5 right-1 size-2.5 rounded-full bg-[#c2185b] ring-2 ring-background" />}
          </a>
          <button type="button" className={cn(iconBtn, t === "alimentation" && "flex w-auto gap-2 rounded-full bg-primary px-3.5 whitespace-nowrap text-primary-foreground hover:bg-primary/90 md:px-4")} onClick={() => setProto({ cartOpen: true })} aria-label={count ? `Panier${NB}: ${count} article${count > 1 ? "s" : ""}, ${formatFCFA(subtotal)}` : "Panier vide"}>
            <HugeiconsIcon icon={ShoppingBag02Icon} strokeWidth={1.7} className="size-6" />
            {t === "alimentation" ? <span aria-hidden className="hidden text-sm font-semibold tabular sm:inline">{count ? formatFCFA(subtotal) : "Panier"}</span> : <CartBadge count={count} />}
            {t === "alimentation" && <CartBadge count={count} />}
          </button>
        </>
      )}
    </div>
  )

  const menuBtn = !minimal && (
    <button type="button" className={cn(iconBtn, "lg:hidden")} aria-label="Ouvrir le menu" onClick={() => setMenu(true)}>
      <HugeiconsIcon icon={Menu01Icon} strokeWidth={1.7} className="size-6" />
    </button>
  )
  const shopLink = (cls: string) => (
    <a href="#/boutique" className={cn("sf-display truncate rounded-md", cls, focusRing)}>{proto.shopName}</a>
  )

  return (
    // overflow-x-clip : les rangées qu'on fait glisser ne doivent jamais élargir la page (sans casser l'en-tête collant).
    // key : changer de langue reconstruit la boutique, pour repartir des textes d'origine.
    <div key={lang} className="sf flex min-h-svh flex-col overflow-x-clip bg-background" data-template={t}>
      <style>{storeThemeCss(proto.shopColor)}</style>

      {/* Barre d'aperçu : réservée au commerçant qui regarde sa boutique */}
      <aside aria-label="Aperçu pour le commerçant" className="relative z-40 border-b border-info/15 bg-info-soft text-info">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center gap-x-3 gap-y-1.5 px-4 py-2 text-sm md:px-10" style={{ fontFamily: "var(--font-sans)" }}>
          <a href="#/apparence" className={cn("inline-flex min-h-8 items-center gap-1 font-medium underline-offset-2 hover:underline", focusRing)}>
            <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-4" />
            Administration
          </a>
          <p className="min-w-0 flex-1">
            Aperçu<span className="hidden sm:inline"> du modèle {TEMPLATE_NAMES[t]}, avec des données d’exemple</span>.
            {!proto.published && (
              <>
                {" "}
                <a href="#/boutique/bientot" className="underline underline-offset-2">Ce que voient vos clients</a>
              </>
            )}
          </p>
          <ProtoPanel />
        </div>
      </aside>

      {!minimal && <AnnouncementBar className={t === "alimentation" ? "bg-primary text-primary-foreground" : "bg-[#111] text-white"} />}

      {/* ---- En-têtes ---- */}
      {t === "mode" && (
        <header className={cn("sticky top-0 z-30 transition-colors duration-300", transparent ? "-mb-[72px] bg-transparent text-white [&_a:hover]:bg-white/10 [&_button:hover]:bg-white/10" : "border-b border-border/60 bg-background/90 text-foreground backdrop-blur-xl")}>
          <div className="relative mx-auto grid h-[72px] max-w-7xl grid-cols-[1fr_auto_1fr] items-center px-2 md:px-10">
            <div className="flex items-center">
              {menuBtn}
              {!minimal && (
                <nav aria-label="Menu principal" className="hidden lg:block">
                  <ul className="flex items-center gap-7 text-[0.9375rem]">
                    <MegaMenu light={transparent} current={onCollection && !isCurrent(hash, `${collectionHref()}?tri=nouveautes`)} />
                    <li><NavLink href={`${collectionHref()}?tri=nouveautes`} className="inline-flex min-h-10 items-center hover:opacity-70">Nouveautés</NavLink></li>
                    <li><NavLink href="#/boutique/a-propos" className="inline-flex min-h-10 items-center hover:opacity-70">L’atelier</NavLink></li>
                  </ul>
                </nav>
              )}
            </div>
            {shopLink("text-center text-2xl md:text-[1.75rem]")}
            {icons}
          </div>
        </header>
      )}

      {t === "alimentation" && (
        <header className="sticky top-0 z-30 border-b border-border/60 bg-background/95 backdrop-blur-xl">
          <div className="mx-auto flex h-[72px] max-w-7xl items-center gap-3 px-3 md:gap-6 md:px-10">
            {menuBtn}
            {shopLink("text-xl md:text-2xl")}
            {!minimal && (
              <button type="button" onClick={() => setSearch(true)} className={cn("sf-btn-r hidden h-12 flex-1 items-center gap-3 bg-muted px-5 text-left text-muted-foreground hover:bg-accent md:flex", focusRing)}>
                <HugeiconsIcon icon={Search01Icon} strokeWidth={1.8} className="size-5" />
                Rechercher un produit, une marque…
              </button>
            )}
            {!minimal && (
              <span className="hidden items-center gap-2 text-sm xl:flex">
                <HugeiconsIcon icon={Location01Icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
                <span className="flex flex-col leading-tight"><span className="text-xs text-muted-foreground">Livraison à</span><span className="font-semibold">{shopExample.city}</span></span>
              </span>
            )}
            <div className="ml-auto md:ml-0">{icons}</div>
          </div>
          {!minimal && (
            <>
              <div className="px-3 pb-3 md:hidden">
                <button type="button" onClick={() => setSearch(true)} className={cn("sf-btn-r flex h-11 w-full items-center gap-3 bg-muted px-4 text-left text-muted-foreground", focusRing)}>
                  <HugeiconsIcon icon={Search01Icon} strokeWidth={1.8} className="size-5" />
                  Rechercher un produit
                </button>
              </div>
              <nav aria-label="Rayons de la boutique" className="border-t border-border/50">
                <ul className="mx-auto flex max-w-7xl gap-1 overflow-x-auto px-3 py-2 text-sm [scrollbar-width:none] md:px-10 [&::-webkit-scrollbar]:hidden">
                  <li><NavLink href={collectionHref()} className="inline-flex h-9 items-center rounded-full px-3.5 font-medium whitespace-nowrap hover:bg-accent">Tous les rayons</NavLink></li>
                  <li><NavLink href={`${collectionHref()}?tri=promotions`} className="inline-flex h-9 items-center rounded-full px-3.5 font-semibold whitespace-nowrap text-[#b3261e] hover:bg-accent dark:text-[#ff8a80]">Promotions</NavLink></li>
                  {categories.map((c) => (
                    <li key={c}><NavLink href={collectionHref(c)} className="inline-flex h-9 items-center rounded-full px-3.5 whitespace-nowrap hover:bg-accent aria-[current=page]:font-medium">{c}</NavLink></li>
                  ))}
                </ul>
              </nav>
            </>
          )}
        </header>
      )}

      {t === "general" && (
        <header className="sticky top-0 z-30 border-b border-border/60 bg-background/90 backdrop-blur-xl">
          <div className="relative mx-auto flex h-[72px] max-w-7xl items-center gap-6 px-3 md:px-10">
            {menuBtn}
            {shopLink("text-xl md:text-[1.5rem]")}
            {!minimal && (
              <nav aria-label="Menu principal" className="hidden flex-1 justify-center lg:flex">
                <ul className="flex items-center gap-7 text-[0.9375rem] font-medium">
                  <MegaMenu current={onCollection && ![...categories.slice(0, 3).map((c) => collectionHref(c)), `${collectionHref()}?tri=promotions`].some((h) => isCurrent(hash, h))} />
                  {categories.slice(0, 3).map((c) => (
                    <li key={c}><NavLink href={collectionHref(c)} className="inline-flex min-h-10 items-center hover:text-primary-ink">{c}</NavLink></li>
                  ))}
                  <li><NavLink href={`${collectionHref()}?tri=promotions`} className="inline-flex min-h-10 items-center hover:text-primary-ink">Promotions</NavLink></li>
                </ul>
              </nav>
            )}
            <div className="ml-auto lg:ml-0">{icons}</div>
          </div>
        </header>
      )}

      {!online && (
        <div role="status" className="border-b border-warning/15 bg-warning-soft text-warning">
          <p className="mx-auto flex max-w-7xl items-center gap-2 px-4 py-2.5 text-sm font-medium md:px-10">
            <HugeiconsIcon icon={WifiDisconnected01Icon} strokeWidth={2} className="size-4 shrink-0" />
            Pas de connexion. Vous pouvez parcourir les pages déjà vues ; il faudra la connexion pour commander.
          </p>
        </div>
      )}

      <main className="flex-1">{children}</main>

      {!minimal && (
        <footer className={cn("mt-16", t === "mode" ? "bg-[#111] text-white" : "border-t border-border/60 bg-card")}>
          <div className="mx-auto grid max-w-7xl gap-10 px-5 py-14 md:grid-cols-[1.4fr_1fr_1fr_1.2fr] md:px-10">
            <div className="flex flex-col gap-4">
              <p className="sf-display text-2xl">{proto.shopName}</p>
              <p className={cn("max-w-xs text-sm", t === "mode" ? "text-white/70" : "text-muted-foreground")}>{proto.tagline}</p>
              {/* N'apparaît que si Butiki a réellement vérifié l'identité du vendeur. */}
              {proto.kyc === "verifiee" && (
                <p className={cn("inline-flex items-center gap-1.5 self-start rounded-full px-3 py-1 text-xs font-semibold", t === "mode" ? "bg-white/10" : "bg-success-soft text-success")}>
                  <HugeiconsIcon icon={CheckmarkBadge01Icon} strokeWidth={2} className="size-4" />
                  Vendeur vérifié par Butiki
                </p>
              )}
              <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
                {shopExample.socials.map((s) => (
                  <li key={s.label}>
                    <a href={s.href} target="_blank" rel="noreferrer" className={cn("inline-flex min-h-8 items-center underline-offset-4 hover:underline", t === "mode" ? "text-white/80" : "text-muted-foreground hover:text-foreground")}>{s.label}</a>
                  </li>
                ))}
              </ul>
            </div>
            <nav aria-label="Boutique" className="flex flex-col gap-0.5 text-sm">
              <p className="mb-2 font-semibold">Boutique</p>
              {[[collectionHref(), "Tous les produits"], ...categories.map((c) => [collectionHref(c), c]), ["#/boutique/favoris", "Mes favoris"]].map(([h, l]) => (
                <a key={h} href={h} className={cn("inline-flex min-h-8 items-center", t === "mode" ? "text-white/70 hover:text-white" : "text-muted-foreground hover:text-foreground")}>{l}</a>
              ))}
            </nav>
            <nav aria-label="Aide" className="flex flex-col gap-0.5 text-sm">
              <p className="mb-2 font-semibold">Aide</p>
              {[["#/boutique/conditions", "Conditions de vente"], ["#/boutique/livraison-retours", "Livraison et retours"], ["#/boutique/suivi/exemple", "Suivre une commande"], ["#/boutique/compte", "Mon compte"], ["#/boutique/contact", "Contact"], ["#/boutique/a-propos", "À propos"], ["#/boutique/signaler", "Signaler cette boutique"]].map(([h, l]) => (
                <a key={h} href={h} className={cn("inline-flex min-h-8 items-center", t === "mode" ? "text-white/70 hover:text-white" : "text-muted-foreground hover:text-foreground")}>{l}</a>
              ))}
            </nav>
            <div className="flex flex-col gap-5">
              <div className="flex flex-col gap-2">
                <p className="font-semibold">Restez informé</p>
                <Newsletter dark={t === "mode"} />
              </div>
              <div className="flex flex-col gap-2 text-sm">
                <p className="font-semibold">Paiement</p>
                {methods.length ? (
                  <ul className="flex flex-wrap gap-1.5">
                    {methods.map((m) => (
                      <li key={m} className={cn("rounded-md px-2.5 py-1 text-xs font-semibold", t === "mode" ? "bg-white/10" : "bg-muted")}>{m}</li>
                    ))}
                  </ul>
                ) : (
                  <p className={t === "mode" ? "text-white/70" : "text-muted-foreground"}>Aucun moyen de paiement connecté pour l’instant.</p>
                )}
                <p className={cn("tabular", t === "mode" ? "text-white/70" : "text-muted-foreground")}>{intlPhone(shopExample.phone)}</p>
              </div>
            </div>
          </div>
          <div className={cn("border-t", t === "mode" ? "border-white/10" : "border-border/60")}>
            <div className={cn("mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-x-4 gap-y-1 px-5 py-4 text-xs md:px-10", t === "mode" ? "text-white/60" : "text-muted-foreground")}>
              <span>© 2026 {proto.shopName}</span>
              <InstallButton />
              <span>Boutique créée avec Butiki</span>
            </div>
          </div>
        </footer>
      )}

      <MenuDrawer open={menu} onOpenChange={setMenu} shopName={proto.shopName} />
      <SearchDrawer open={search} onOpenChange={setSearch} />
      <CartDrawer />
    </div>
  )
}

export const TEMPLATE_NAMES: Record<TemplateId, string> = { mode: "Élégance", alimentation: "Marché", general: "Galerie" }

/* ------------------------------- Carte produit ------------------------------- */

export function ProductCard({ product }: { product: ExampleProduct }) {
  const soldOut = product.stock <= 0
  const cover = product.images[0]
  const second = product.images[1]
  const isNew = product.addedDaysAgo <= 7
  return (
    <a href={`#/boutique/produit/${product.id}`} className={cn("group relative flex flex-col gap-2.5 rounded-2xl", focusRing)}>
      <div className="relative overflow-hidden rounded-2xl bg-muted">
        {cover ? (
          <img
            src={cover.src}
            alt={cover.alt}
            width={600}
            height={600}
            loading="lazy"
            className={cn("aspect-square w-full object-cover transition-transform duration-500 ease-[var(--ease-apple)] group-hover:scale-[1.03] motion-reduce:transition-none", soldOut && "opacity-60")}
          />
        ) : (
          <div className="aspect-square w-full" />
        )}
        {/* Au survol sur ordinateur : la deuxième photo */}
        {second && !soldOut && (
          <img
            src={second.src}
            alt=""
            width={600}
            height={600}
            loading="lazy"
            className="absolute inset-0 hidden aspect-square w-full object-cover opacity-0 transition-opacity duration-300 group-hover:opacity-100 motion-reduce:transition-none md:block"
          />
        )}
        <div className="absolute top-2.5 left-2.5 flex flex-col items-start gap-1">
          {soldOut ? (
            <span className="rounded-full bg-background/90 px-2.5 py-1 text-xs font-medium">Épuisé</span>
          ) : (
            <>
              {product.compareAt && product.compareAt > product.price && (
                <span className="rounded-full bg-background/90 px-2.5 py-1 text-xs font-medium text-success">
                  −{Math.round((1 - product.price / product.compareAt) * 100)}{NB}%
                </span>
              )}
              {isNew && <span className="rounded-full bg-background/90 px-2.5 py-1 text-xs font-medium">Nouveau</span>}
            </>
          )}
        </div>
      </div>
      <div className="flex flex-col gap-0.5 px-0.5">
        <span className="text-[0.9375rem] leading-snug font-medium">{product.name}</span>
        <Price amount={product.price} compareAt={product.compareAt} className="text-sm" />
        {product.options.length > 0 && !soldOut && (
          <span className="text-xs text-muted-foreground">
            {product.options.map((o) => `${o.values.length} ${o.name.toLowerCase()}${o.values.length > 1 && !o.name.endsWith("s") ? "s" : ""}`).join(", ")}
          </span>
        )}
      </div>
    </a>
  )
}

/** En-tête de page simple dans la boutique. */
export function StoreTitle({ children, back }: { children: ReactNode; back?: { href: string; label: string } }) {
  return (
    <div className="flex items-center gap-2">
      {back && (
        <a
          href={back.href}
          aria-label={back.label}
          className={cn("-ml-2 grid size-11 shrink-0 place-items-center rounded-full text-muted-foreground hover:bg-accent hover:text-foreground md:size-9", focusRing)}
        >
          <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-5" />
        </a>
      )}
      <h1 className="text-2xl font-semibold tracking-tight md:text-[1.75rem]">{children}</h1>
    </div>
  )
}

/** Titre de section avec lien « Tout voir ». */
export function SectionTitle({ id, children, href, linkLabel = "Tout voir" }: { id: string; children: ReactNode; href?: string; linkLabel?: string }) {
  return (
    <div className="flex items-end justify-between gap-4">
      <h2 id={id} className="text-xl font-semibold tracking-tight md:text-2xl">{children}</h2>
      {href && (
        <a href={href} className="inline-flex min-h-11 shrink-0 items-center text-sm font-medium text-primary-ink underline-offset-2 hover:underline">
          {linkLabel}
        </a>
      )}
    </div>
  )
}
