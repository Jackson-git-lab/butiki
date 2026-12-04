/*
 * Site public : sections « premium ».
 * Les écrans montrés sont de vraies captures recomposées des modèles de boutique (mêmes polices,
 * mêmes images d'exemple), jamais des chiffres ou des témoignages inventés.
 */
import "../storefront/storefront.css"
import { useEffect, useRef, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  Alert02Icon,
  CheckmarkBadge01Icon,
  CheckmarkCircle02Icon,
  CreditCardIcon,
  DeliveryTruck01Icon,
  FlashIcon,
  IdentityCardIcon,
  Megaphone01Icon,
  PackageIcon,
  SecurityCheckIcon,
  ShieldUserIcon,
  ShoppingBag02Icon,
  Wallet01Icon,
  WhatsappIcon,
} from "@hugeicons/core-free-icons"

import { cn, formatFCFA } from "../../src/lib/utils"
import { COUNTRIES } from "../../src/lib/countries"
import { products, type TemplateId } from "../data"
import { setProto } from "../store"

const NB = " "
const prod = (id: string) => products.find((p) => p.id === id)!

/* ------------------------------ Apparition au défilement ------------------------------ */

/** Une seule apparition, douce, au premier passage (coupée si l'on réduit les animations). */
export function Appear({ children, className, delay = 0, as: Tag = "div" }: { children: ReactNode; className?: string; delay?: number; as?: "div" | "section" | "li" | "ul" }) {
  const ref = useRef<HTMLElement>(null)
  const [on, setOn] = useState(false)
  useEffect(() => {
    const el = ref.current
    if (!el || typeof IntersectionObserver === "undefined") return setOn(true)
    const io = new IntersectionObserver(([e]) => e?.isIntersecting && (setOn(true), io.disconnect()), { rootMargin: "0px 0px -8% 0px" })
    io.observe(el)
    return () => io.disconnect()
  }, [])
  return (
    // @ts-expect-error -- ref générique sur un élément choisi
    <Tag ref={ref} style={{ transitionDelay: `${delay}ms` }} className={cn("transition-[opacity,transform] duration-700 ease-[var(--ease-apple)] motion-reduce:transform-none motion-reduce:opacity-100 motion-reduce:transition-none", on ? "translate-y-0 opacity-100" : "translate-y-6 opacity-0", className)}>
      {children}
    </Tag>
  )
}

/* --------------------------------- Écrans recomposés --------------------------------- */

/** Fenêtre de navigateur sobre, à la manière d'un Mac. */
export function Browser({ url, children, className }: { url: string; children: ReactNode; className?: string }) {
  return (
    <div className={cn("overflow-hidden rounded-[14px] bg-white shadow-[0_0_0_1px_rgb(0_0_0/0.06),0_40px_100px_-30px_rgb(0_0_0/0.45)] dark:shadow-[0_0_0_1px_rgb(255_255_255/0.08),0_40px_100px_-30px_rgb(0_0_0/0.9)]", className)}>
      <div className="flex h-8 items-center gap-1.5 border-b border-black/5 bg-[#f6f6f6] px-3">
        <span className="size-2.5 rounded-full bg-[#ff5f57]" />
        <span className="size-2.5 rounded-full bg-[#febc2e]" />
        <span className="size-2.5 rounded-full bg-[#28c840]" />
        <span className="mx-auto rounded-md bg-white px-10 py-0.5 text-[10px] text-[#55555a] tabular">{url}</span>
      </div>
      {children}
    </div>
  )
}

export function Phone({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <div className={cn("relative overflow-hidden rounded-[2.2rem] border-[7px] border-[#1d1d1f] bg-white shadow-[0_30px_80px_-20px_rgb(0_0_0/0.5)] dark:border-[#3a3a3c]", className)}>
      <div aria-hidden className="absolute top-1.5 left-1/2 z-10 h-4 w-16 -translate-x-1/2 rounded-full bg-[#1d1d1f]" />
      {children}
    </div>
  )
}

/** Accueil de boutique, recomposé dans la police et la mise en page de chaque modèle. */
export function StoreScreen({ template, compact }: { template: TemplateId; compact?: boolean }) {
  const cfg = {
    mode: { img: "/exemples/hero-elegance-1.webp", title: "Collection Harmattan", dark: true, items: ["p1", "p4", "p3", "p7"] },
    alimentation: { img: "/exemples/hero-marche-1.webp", title: "Le marché, livré chez vous", dark: false, items: ["p14", "p17", "p15", "p8"] },
    general: { img: "/exemples/hero-galerie-1.webp", title: "Fait main, pour la maison", dark: false, items: ["p12", "p13", "p16", "p2"] },
  }[template]
  return (
    <div className="sf bg-white text-[#1d1d1f]" data-template={template} aria-hidden>
      <div className={cn("flex items-center justify-between px-4", compact ? "pt-7 pb-2" : "py-2.5", template === "mode" && "justify-center")}>
        <span className={cn("sf-display", compact ? "text-[13px]" : "text-[15px]")}>Boutique exemple</span>
        {template !== "mode" && <ShopBag />}
      </div>
      <div className={cn("relative overflow-hidden", compact ? "h-36 md:h-44" : "h-[210px] md:h-[250px]", template !== "mode" && "mx-3 sf-r")}>
        <img src={cfg.img} alt="" className="absolute inset-0 size-full object-cover object-[70%_50%]" />
        <div className={cn("absolute inset-0", cfg.dark ? "bg-gradient-to-r from-black/60 to-transparent" : "bg-gradient-to-r from-white/80 to-transparent")} />
        <div className={cn("absolute bottom-0 left-0 flex flex-col gap-2", compact ? "max-w-[78%] p-3" : "max-w-[65%] p-4", cfg.dark ? "text-white" : "text-[#1d1d1f]")}>
          <span className={cn("sf-display leading-[1.05]", compact ? "text-[11px] md:text-[13px]" : "text-[22px] md:text-[28px]")}>{cfg.title}</span>
          <span className={cn("sf-btn-r self-start px-3 py-1.5 text-[10px] font-semibold", cfg.dark ? "bg-white text-[#1d1d1f]" : "bg-[#1d1d1f] text-white")}>Découvrir</span>
        </div>
      </div>
      <div className={cn("grid gap-2 p-3", compact ? "grid-cols-2" : "grid-cols-4")}>
        {cfg.items.slice(0, compact ? 2 : 4).map((id) => {
          const p = prod(id)
          return (
            <div key={id} className="flex flex-col gap-1">
              <img src={p.images[0]!.src} alt="" className={cn("sf-card-r w-full bg-[#f1eeea] object-cover", template === "mode" ? "aspect-[4/5]" : "aspect-square")} />
              <span className="truncate text-[10px] font-medium">{p.name}</span>
              <span className="text-[10px] tabular">{formatFCFA(p.price)}</span>
            </div>
          )
        })}
      </div>
    </div>
  )
}

function ShopBag() {
  return <HugeiconsIcon icon={ShoppingBag02Icon} strokeWidth={1.7} className="size-4" />
}

/** Notification de paiement, apparue une seule fois au chargement. */
function PaidToast({ className }: { className?: string }) {
  const [on, setOn] = useState(false)
  useEffect(() => {
    const t = window.setTimeout(() => setOn(true), 1100)
    return () => window.clearTimeout(t)
  }, [])
  return (
    <div aria-hidden className={cn("flex items-center gap-3 rounded-2xl bg-white p-3 pr-5 text-[#1d1d1f] shadow-[0_18px_50px_-12px_rgb(0_0_0/0.35)] ring-1 ring-black/5 backdrop-blur-xl transition-all duration-700 ease-[var(--ease-apple)] motion-reduce:transition-none", on ? "translate-y-0 opacity-100" : "translate-y-3 opacity-0", className)}>
      <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-[#e8f5ec] text-[#1a7f37]">
        <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-5" />
      </span>
      <span className="flex flex-col">
        <span className="text-[13px] font-semibold">Commande n°{NB}1049 payée</span>
        <span className="text-[12px] text-[#5f5f64] tabular">{formatFCFA(15000)} sur votre compte Wave</span>
      </span>
    </div>
  )
}

/** Scène d'ouverture : la même boutique sur ordinateur et sur téléphone. */
export function HeroStage() {
  return (
    <figure className="relative mx-auto w-full max-w-5xl px-2">
      <div className="hero-rise">
        <Browser url="exemple.butiki.ci" className="mx-auto w-[92%] md:w-[82%]">
          <StoreScreen template="mode" />
        </Browser>
      </div>
      <div className="hero-rise-late absolute -right-1 -bottom-16 w-[44%] max-w-[210px] md:right-2 md:-bottom-14 md:w-[34%]">
        <Phone>
          <StoreScreen template="alimentation" compact />
        </Phone>
      </div>
      <PaidToast className="absolute bottom-6 left-0 hidden sm:flex md:-left-2 md:bottom-10" />
      <figcaption className="mt-24 pr-[44%] text-left text-xs text-muted-foreground md:mt-20 md:pr-0 md:text-center">Boutiques d’exemple, modèles Élégance et Marché</figcaption>
    </figure>
  )
}

/* --------------------------------- Pays --------------------------------- */

export function CountriesStrip() {
  return (
    <section aria-labelledby="pays" className="border-y border-border/60 bg-card">
      <div className="mx-auto flex max-w-6xl flex-col gap-4 px-4 py-8 md:flex-row md:items-center md:gap-10 md:px-8">
        <h2 id="pays" className="shrink-0 text-sm font-semibold">Dans les {COUNTRIES.length} pays où Wave fonctionne</h2>
        <ul className="flex flex-wrap gap-x-5 gap-y-2 text-sm text-muted-foreground">
          {COUNTRIES.map((c) => (
            <li key={c.code} className="flex items-center gap-1.5">
              <span className="font-medium text-foreground">{c.name}</span>
              <span className="tabular">{c.currencyLabel}</span>
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}

/* --------------------------------- Modèles --------------------------------- */

const TEMPLATES: Array<{ id: TemplateId; name: string; for: string; text: string }> = [
  { id: "mode", name: "Élégance", for: "Mode, beauté, bijoux", text: "Grandes photos, titres de magazine, bannière plein écran. Vos pièces sont mises en scène." },
  { id: "alimentation", name: "Marché", for: "Alimentation, épicerie", text: "La recherche en avant, l’ajout au panier en un geste, les promotions bien visibles." },
  { id: "general", name: "Galerie", for: "Maison, artisanat, tout produit", text: "Lumineux, en mosaïque, avec des onglets pour vos nouveautés et vos promotions." },
]

export function TemplatesShowcase() {
  const [tab, setTab] = useState<TemplateId>("mode")
  const cur = TEMPLATES.find((t) => t.id === tab)!
  return (
    <section id="modeles" tabIndex={-1} aria-labelledby="tpl" className="scroll-mt-20 overflow-hidden bg-[#1d1d1f] text-white outline-none dark:bg-card">
      <div className="mx-auto flex max-w-6xl flex-col gap-10 px-4 py-20 md:px-8 md:py-28">
        <Appear className="flex flex-col gap-4 md:max-w-2xl">
          <h2 id="tpl" className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] text-balance md:text-[3.5rem]">
            Une boutique qui a de l’allure, dès le premier jour
          </h2>
          <p className="text-lg text-pretty text-white/70">Trois modèles conçus avec soin, chacun avec sa typographie et sa mise en page. Vous en changez quand vous voulez, sans rien perdre.</p>
        </Appear>
        <div role="tablist" aria-label="Modèles de boutique" className="flex flex-wrap gap-2">
          {TEMPLATES.map((t) => (
            <button
              key={t.id}
              type="button"
              role="tab"
              id={`tpl-${t.id}`}
              aria-selected={tab === t.id}
              aria-controls="tpl-panel"
              onClick={() => setTab(t.id)}
              className={cn("h-11 rounded-full px-5 text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white", tab === t.id ? "bg-white text-[#1d1d1f]" : "bg-white/10 text-white hover:bg-white/15")}
            >
              {t.name}
            </button>
          ))}
        </div>
        <div id="tpl-panel" role="tabpanel" aria-labelledby={`tpl-${tab}`} className="grid gap-10 md:grid-cols-[minmax(0,1.5fr)_minmax(0,1fr)] md:items-center">
          <div className="relative">
            {TEMPLATES.map((t) => (
              <div key={t.id} aria-hidden={t.id !== tab || undefined} className={cn("transition-opacity duration-500 ease-[var(--ease-apple)]", t.id === tab ? "relative opacity-100" : "pointer-events-none absolute inset-0 opacity-0")}>
                <Browser url="exemple.butiki.ci">
                  <StoreScreen template={t.id} />
                </Browser>
              </div>
            ))}
          </div>
          <div className="flex flex-col gap-4">
            <p className="text-sm font-semibold text-white/60">{cur.for}</p>
            <p className="text-2xl leading-snug font-medium text-pretty">{cur.text}</p>
            <ul className="flex flex-col gap-2 text-white/75">
              {["Bannières et emplacements publicitaires", "Vente flash avec compte à rebours", "Favoris, aperçu rapide, guide des tailles"].map((x) => (
                <li key={x} className="flex items-center gap-2">
                  <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-4 shrink-0 text-white" />
                  {x}
                </li>
              ))}
            </ul>
            <a
              href="#/boutique"
              onClick={() => setProto({ template: tab })}
              className="mt-2 inline-flex h-12 items-center self-start rounded-full bg-white px-6 font-semibold text-[#1d1d1f] transition-transform active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white"
            >
              Voir le modèle {cur.name} en vrai
            </a>
          </div>
        </div>
      </div>
    </section>
  )
}

/* --------------------------------- Paiement --------------------------------- */

/** Écran de paiement de la boutique, tel que le client le voit. */
export function CheckoutCard() {
  const methods = [
    { icon: Wallet01Icon, t: "Wave", d: "Vous confirmez dans l’application Wave", on: true },
    { icon: CreditCardIcon, t: "Carte Visa", d: "Sur la page sécurisée de votre banque", on: false },
    { icon: DeliveryTruck01Icon, t: "À la livraison", d: "En espèces ou par Wave, à la réception", on: false },
  ]
  return (
    <div aria-hidden className="mx-auto w-full max-w-sm rounded-[1.75rem] bg-white p-5 text-[#1d1d1f] shadow-[0_40px_100px_-30px_rgb(0_0_0/0.4)] ring-1 ring-black/5">
      <p className="text-[13px] font-semibold">Moyen de paiement</p>
      <div className="mt-3 flex flex-col gap-2">
        {methods.map((m) => (
          <div key={m.t} className={cn("flex items-center gap-3 rounded-xl px-3.5 py-3", m.on ? "shadow-[inset_0_0_0_2px_#3a2fa8]" : "shadow-[inset_0_0_0_1px_#d2d2d7]")}>
            <span className={cn("grid size-4 place-items-center rounded-full", m.on ? "bg-[#3a2fa8]" : "shadow-[inset_0_0_0_1.5px_#c7c7cc]")}>{m.on && <span className="size-1.5 rounded-full bg-white" />}</span>
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="text-[13px] font-semibold">{m.t}</span>
              <span className="truncate text-[11px] text-[#6e6e73]">{m.d}</span>
            </span>
            <HugeiconsIcon icon={m.icon} strokeWidth={1.8} className="size-5 text-[#6e6e73]" />
          </div>
        ))}
      </div>
      <div className="mt-4 flex items-baseline justify-between border-t border-black/5 pt-4 text-[13px]">
        <span className="text-[#6e6e73]">Total</span>
        <span className="text-[17px] font-semibold tabular">{formatFCFA(17000)}</span>
      </div>
      <div className="mt-3 grid h-11 place-items-center rounded-full bg-[#3a2fa8] text-[13px] font-semibold text-white">Payer {formatFCFA(17000)}</div>
      <p className="mt-3 text-center text-[11px] text-[#6e6e73]">Le paiement va directement à la boutique.</p>
    </div>
  )
}

/* --------------------------------- Fonctions (grille) --------------------------------- */

export function Bento({ children }: { children: ReactNode }) {
  return <ul className="grid auto-rows-auto gap-4 md:grid-cols-6">{children}</ul>
}

export function Tile({ title, text, children, className, icon }: { title: string; text: string; children?: ReactNode; className?: string; icon?: typeof PackageIcon }) {
  return (
    <Appear as="li" className={cn("flex flex-col overflow-hidden rounded-[1.75rem] bg-card shadow-card", className)}>
      {children && (
        <div className="flex min-h-52 flex-1 items-center justify-center bg-gradient-to-b from-muted/80 to-muted/30 p-6" aria-hidden>
          {children}
        </div>
      )}
      <div className="flex flex-col gap-1.5 p-6 md:p-7">
        {icon && <HugeiconsIcon icon={icon} strokeWidth={1.7} className="mb-2 size-7 text-primary-ink" />}
        <h3 className="text-lg font-semibold tracking-tight">{title}</h3>
        <p className="text-pretty text-muted-foreground">{text}</p>
      </div>
    </Appear>
  )
}

export function AdsPreview() {
  return (
    <div className="flex w-full max-w-xs flex-col gap-2">
      <div className="relative h-28 overflow-hidden rounded-2xl shadow-card">
        <img src="/exemples/hero-galerie-2.webp" alt="" className="absolute inset-0 size-full object-cover object-right" />
        <div className="absolute inset-0 bg-gradient-to-r from-white/85 to-transparent" />
        <div className="absolute bottom-3 left-3 flex flex-col text-[#1d1d1f]">
          <span className="text-sm font-semibold">Le bogolan revient</span>
          <span className="text-[11px]">Bannière, jusqu’au 31 décembre</span>
        </div>
      </div>
      <div className="flex items-center gap-2 rounded-2xl bg-[#1d1d1f] px-3 py-2.5 text-white">
        <HugeiconsIcon icon={FlashIcon} strokeWidth={2} className="size-4" />
        <span className="text-xs font-semibold">Vente flash</span>
        <span className="ml-auto flex gap-1 text-xs tabular">
          {["02 j", "13 h", "59 min"].map((x) => (
            <span key={x} className="rounded-md bg-white/15 px-1.5 py-0.5">{x}</span>
          ))}
        </span>
      </div>
    </div>
  )
}

export function RiskPreview() {
  return (
    <div className="flex w-full max-w-xs flex-col gap-3 rounded-2xl bg-card p-4 shadow-card">
      <div className="flex items-center justify-between">
        <span className="text-sm font-semibold tabular">Commande n°{NB}1047</span>
        <span className="inline-flex items-center gap-1 rounded-full bg-danger-soft px-2 py-0.5 text-xs font-medium text-danger">
          <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-3.5" />
          Risque élevé
        </span>
      </div>
      <div className="grid grid-cols-3 gap-1">
        {[0, 1, 2].map((i) => <span key={i} className="h-1.5 rounded-full bg-danger" />)}
      </div>
      <p className="text-xs text-muted-foreground">Premier achat payé à la livraison. Appelez pour confirmer avant d’expédier.</p>
    </div>
  )
}

export function WhatsAppPreview() {
  return (
    <div className="flex w-full max-w-xs flex-col gap-2">
      <div className="self-end overflow-hidden rounded-2xl rounded-br-md bg-[#d9fdd3] text-sm text-[#1d1d1f] shadow-sm">
        <img src={prod("p1").images[0]!.src} alt="" className="aspect-[2/1] w-full object-cover" />
        <p className="px-3 py-2">
          Nouveaux sacs en pagne{NB}! <span className="font-medium text-[#0b6bcb] underline">exemple.butiki.ci</span>
        </p>
      </div>
      <span className="inline-flex items-center gap-1.5 self-start rounded-full bg-card px-3 py-1.5 text-xs shadow-card">
        <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} className="size-4 text-[#1a7f37]" />
        Partagé sur WhatsApp
      </span>
    </div>
  )
}

/* --------------------------------- Sécurité --------------------------------- */

export function TrustSection() {
  const items = [
    { icon: SecurityCheckIcon, t: "Connexion avec Google", d: "Google vérifie votre identité. Ajoutez la validation en deux étapes pour qu’un vol de mot de passe ne suffise jamais." },
    { icon: IdentityCardIcon, t: "Vendeurs vérifiés", d: "Pour encaisser en ligne, chaque vendeur fait vérifier sa pièce d’identité. Vos clients voient «\u00a0Vendeur vérifié par Butiki\u00a0»." },
    { icon: ShieldUserIcon, t: "Fausses commandes repérées", d: "Chaque commande reçoit une analyse du risque. Vous appelez avant d’expédier, ou bloquez un numéro." },
    { icon: Megaphone01Icon, t: "Signalements traités", d: "Un client trompé signale la boutique en un clic. Notre équipe examine et suspend les vendeurs malhonnêtes." },
  ]
  return (
    <section id="securite" tabIndex={-1} aria-labelledby="trust" className="mx-auto flex max-w-6xl scroll-mt-20 flex-col gap-12 px-4 py-20 outline-none md:px-8 md:py-28">
      <div className="grid gap-10 md:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] md:items-end">
        <Appear className="flex flex-col gap-4">
          <h2 id="trust" className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] text-balance md:text-[3.5rem]">
            La confiance, au cœur de chaque vente
          </h2>
        </Appear>
        <Appear delay={100}>
          <p className="text-lg text-pretty text-muted-foreground">
            Vos clients achètent plus facilement quand ils savent à qui ils ont affaire. Butiki protège votre compte, vos clients et votre réputation, sur le modèle des grandes plateformes.
          </p>
        </Appear>
      </div>
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {items.map((x, i) => (
          <Appear as="li" key={x.t} delay={i * 80} className="flex flex-col gap-3 rounded-[1.5rem] bg-card p-6 shadow-card">
            <span className="grid size-11 place-items-center rounded-2xl bg-primary/10 text-primary-ink">
              <HugeiconsIcon icon={x.icon} strokeWidth={1.8} className="size-6" />
            </span>
            <h3 className="text-lg font-semibold tracking-tight">{x.t}</h3>
            <p className="text-pretty text-muted-foreground">{x.d}</p>
          </Appear>
        ))}
      </ul>
      <Appear className="flex flex-wrap items-center gap-3 text-sm text-muted-foreground">
        <span className="inline-flex items-center gap-1.5 rounded-full bg-success-soft px-3 py-1.5 font-semibold text-success">
          <HugeiconsIcon icon={CheckmarkBadge01Icon} strokeWidth={2} className="size-4" />
          Vendeur vérifié par Butiki
        </span>
        Le badge que vos clients voient, seulement après une vraie vérification.
      </Appear>
    </section>
  )
}

export function TeamPreview() {
  const team = [
    { i: "CE", n: "Commerçant exemple", r: "Propriétaire", c: "bg-primary text-primary-foreground" },
    { i: "E1", n: "Employé exemple 1", r: "Produits et commandes", c: "bg-[#e8f5ec] text-[#1a7f37]" },
    { i: "E2", n: "Employé exemple 2", r: "Commandes", c: "bg-[#fff4e0] text-[#8a5300]" },
  ]
  return (
    <ul className="w-full max-w-xs overflow-hidden rounded-2xl bg-card text-sm shadow-card">
      {team.map((m) => (
        <li key={m.i} className="flex items-center gap-3 border-b border-border/70 px-3.5 py-2.5 last:border-0">
          <span className={cn("grid size-8 shrink-0 place-items-center rounded-full text-xs font-semibold", m.c)}>{m.i}</span>
          <span className="flex min-w-0 flex-col">
            <span className="truncate font-medium">{m.n}</span>
            <span className="text-xs text-muted-foreground">{m.r}</span>
          </span>
        </li>
      ))}
    </ul>
  )
}
