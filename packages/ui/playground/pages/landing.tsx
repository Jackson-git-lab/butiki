import { useEffect, useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  ArrowDown01Icon,
  Cancel01Icon,
  CheckmarkCircle02Icon,
  Coins01Icon,
  LanguageCircleIcon,
  Menu01Icon,
  SmartPhone01Icon,
  Wifi01Icon,
} from "@hugeicons/core-free-icons"
import "./site.css"
import { AdsPreview, Appear, Bento, TeamPreview, CheckoutCard, CountriesStrip, HeroStage, RiskPreview, Tile, TemplatesShowcase, TrustSection, WhatsAppPreview } from "./landing-parts"

import { Button } from "../../src/components/ui/button"
import { Sheet, SheetClose, SheetContent, SheetDescription, SheetTitle } from "../../src/components/ui/sheet"
import { Logo } from "../../src/components/logo"
import { OrderStatusBadge, PaymentStatusBadge } from "../../src/components/commerce"
import { ThemeToggle } from "../../src/components/theme-toggle"
import { cn, formatFCFA } from "../../src/lib/utils"
import { PLANS, TRIAL_DAYS } from "../data"

const NB = " "
const NNB = " "
const focusRing = "focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"

/** Défilement vers une section, sans casser le routage par « # » du prototype. */
function goTo(id: string, instant = false) {
  const el = document.getElementById(id)
  if (!el) return
  el.scrollIntoView({ behavior: instant || window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth", block: "start" })
  el.focus({ preventScroll: true })
}

function SectionLink({ to, children, className, onNavigate }: { to: string; children: ReactNode; className?: string; onNavigate?: () => void }) {
  return (
    <a
      href={`#/site?section=${to}`}
      className={className}
      onClick={(e) => {
        // Hors de la page d'accueil, la section n'existe pas : on laisse le lien ouvrir l'accueil à la bonne section.
        if (!document.getElementById(to)) return
        e.preventDefault()
        onNavigate?.()
        // Attendre la fermeture du menu mobile avant de défiler.
        window.setTimeout(() => goTo(to), onNavigate ? 320 : 0)
      }}
    >
      {children}
    </a>
  )
}

/* --------------------------------- En-tête --------------------------------- */

/** Sections de l'accueil (to) ou pages du site (href). */
const NAV: Array<{ to: string; label: string; href?: string; mobileOnly?: boolean }> = [
  { to: "fonctionnement", label: "Comment ça marche", mobileOnly: true },
  { to: "modeles", label: "Modèles" },
  { to: "paiements", label: "Paiements" },
  { to: "securite", label: "Sécurité" },
  { to: "exemples", label: "Exemples", href: "#/site/exemples" },
  { to: "tarifs", label: "Tarifs", href: "#/site/tarifs" },
  { to: "aide", label: "Aide", href: "#/site/aide" },
]

/** En-tête du site. `overlay` : transparent et en blanc tant qu'il est posé sur la photo de l'accueil. */
export function Header({ overlay = false }: { overlay?: boolean }) {
  const [menu, setMenu] = useState(false)
  const [atTop, setAtTop] = useState(true)
  useEffect(() => {
    if (!overlay) return
    const onScroll = () => setAtTop(window.scrollY < 24)
    onScroll()
    window.addEventListener("scroll", onScroll, { passive: true })
    return () => window.removeEventListener("scroll", onScroll)
  }, [overlay])
  const onPhoto = overlay && atTop
  return (
    <header
      className={cn(
        "sticky top-0 z-40 border-b transition-[background-color,border-color,color] duration-300",
        onPhoto ? "border-white/10 bg-transparent text-white [--primary-ink:#b9b0ff]" : "border-border/60 bg-background/80 backdrop-blur-xl",
      )}
    >
      <a href="#/site?section=contenu" onClick={(e) => (e.preventDefault(), goTo("contenu"))} className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:rounded-lg focus:bg-card focus:px-4 focus:py-2 focus:shadow-pop">
        Aller au contenu
      </a>

      <div className="mx-auto flex h-16 max-w-6xl items-center gap-3 px-3 sm:gap-6 sm:px-4 md:px-8">
        <a href="#/site" className={cn("shrink-0 rounded-md", focusRing)} aria-label="Butiki, accueil">
          <Logo className="h-6 sm:h-7" title="Butiki" />
        </a>
        <nav aria-label="Menu principal" className="hidden lg:block">
          <ul className="flex gap-6 text-sm whitespace-nowrap">
            {NAV.filter((n) => !n.mobileOnly).map((n) => (
              <li key={n.to}>
                {n.href ? (
                  <a href={n.href} className={cn("inline-flex min-h-8 items-center", onPhoto ? "text-white/75 hover:text-white" : "text-muted-foreground hover:text-foreground")}>{n.label}</a>
                ) : (
                  <SectionLink to={n.to} className={cn("inline-flex min-h-8 items-center", onPhoto ? "text-white/75 hover:text-white" : "text-muted-foreground hover:text-foreground")}>{n.label}</SectionLink>
                )}
              </li>
            ))}
          </ul>
        </nav>
        <div className="ml-auto flex items-center gap-1.5">
          <span className={cn("hidden sm:block", onPhoto && "[&_button]:text-white [&_button:hover]:bg-white/10")}><ThemeToggle /></span>
          <Button asChild variant="ghost" className={cn("hidden h-10 rounded-full px-4 sm:inline-flex", onPhoto && "text-white hover:bg-white/10 hover:text-white")}>
            <a href="#/connexion">Se connecter</a>
          </Button>
          <Button asChild className="h-10 rounded-full px-3.5 sm:px-4">
            <a href="#/bienvenue">Créer ma boutique</a>
          </Button>
          <button
            type="button"
            aria-label="Ouvrir le menu"
            onClick={() => setMenu(true)}
            className={cn("grid size-11 place-items-center rounded-full lg:hidden", onPhoto ? "hover:bg-white/10" : "hover:bg-accent", focusRing)}
          >
            <HugeiconsIcon icon={Menu01Icon} strokeWidth={1.8} className="size-6" />
          </button>
        </div>
      </div>

      <Sheet open={menu} onOpenChange={setMenu}>
        <SheetContent side="right" showCloseButton={false} className="w-[85%] gap-0 sm:max-w-sm">
          <div className="flex items-center justify-between px-5 py-3">
            <SheetTitle><Logo className="h-6" /></SheetTitle>
            <SheetClose aria-label="Fermer le menu" className={cn("-mr-2 grid size-11 place-items-center rounded-full text-muted-foreground hover:bg-accent", focusRing)}>
              <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2} className="size-5" />
            </SheetClose>
          </div>
          <SheetDescription className="sr-only">Sections de la page</SheetDescription>
          <nav aria-label="Menu" className="flex flex-col gap-0.5 px-2">
            {NAV.map((n) =>
              n.href ? (
                <a key={n.to} href={n.href} onClick={() => setMenu(false)} className={cn("flex min-h-12 items-center rounded-xl px-3 text-lg hover:bg-accent", focusRing)}>
                  {n.label}
                </a>
              ) : (
                <SectionLink key={n.to} to={n.to} onNavigate={() => setMenu(false)} className={cn("flex min-h-12 items-center rounded-xl px-3 text-lg hover:bg-accent", focusRing)}>
                  {n.label}
                </SectionLink>
              ),
            )}
            <div className="my-2 h-px bg-border/70" />
            <a href="#/connexion" className={cn("flex min-h-12 items-center rounded-xl px-3 text-base text-muted-foreground hover:bg-accent", focusRing)}>Se connecter</a>
            <div className="flex items-center justify-between px-3 py-2 text-base text-muted-foreground">
              Apparence
              <ThemeToggle />
            </div>
          </nav>
        </SheetContent>
      </Sheet>
    </header>
  )
}

/* ------------------------------ Aperçus d'interface ------------------------------ */

function OrdersPreview() {
  const rows = [
    { n: "1049", who: "Client exemple 1", t: 15000, s: <PaymentStatusBadge status="reussi" /> },
    { n: "1048", who: "Client exemple 2", t: 26000, s: <OrderStatusBadge status="expediee" /> },
    { n: "1047", who: "Client exemple 3", t: 9000, s: <PaymentStatusBadge status="a_la_livraison" /> },
  ]
  return (
    <ul className="w-full max-w-xs overflow-hidden rounded-2xl bg-card text-sm shadow-card">
      {rows.map((r) => (
        <li key={r.n} className="flex items-center gap-3 border-b border-border/70 px-3.5 py-2.5 last:border-0">
          <span className="flex min-w-0 flex-1 flex-col">
            <span className="font-medium tabular">n°{NB}{r.n}</span>
            <span className="truncate text-xs text-muted-foreground">{r.who}</span>
          </span>
          {r.s}
        </li>
      ))}
    </ul>
  )
}

function StatsPreview() {
  const days = [
    ["L", 40],
    ["M", 65],
    ["M", 50],
    ["J", 80],
    ["V", 95],
    ["S", 70],
    ["D", 30],
  ] as const
  return (
    <div className="flex w-full max-w-xs flex-col gap-3 rounded-2xl bg-card p-4 shadow-card">
      <div className="flex items-baseline justify-between">
        <span className="text-xs text-muted-foreground">Ventes de la semaine</span>
        <span className="text-[11px] text-muted-foreground">Exemple</span>
      </div>
      <div className="flex h-24 items-end gap-2">
        {days.map(([d, h], i) => (
          <div key={i} className="flex h-full flex-1 flex-col items-center gap-1">
            <div className="flex w-full flex-1 items-end">
              <div className="w-full rounded-md bg-primary/80" style={{ height: `${h}%` }} />
            </div>
            <span className="text-[10px] text-muted-foreground">{d}</span>
          </div>
        ))}
      </div>
    </div>
  )
}

function StockPreview() {
  return (
    <div className="flex w-full max-w-xs flex-col gap-2">
      {[
        { img: "/exemples/bracelet-1.webp", name: "Bracelet en perles", left: 2 },
        { img: "/exemples/karite-1.webp", name: "Beurre de karité pur", left: 1 },
      ].map((r) => (
        <div key={r.name} className="flex items-center gap-3 rounded-2xl bg-card p-2.5 shadow-card">
          <img src={r.img} alt="" width={44} height={44} className="size-11 rounded-xl object-cover" />
          <span className="flex min-w-0 flex-1 flex-col text-sm">
            <span className="truncate font-medium">{r.name}</span>
            <span className="text-xs font-medium text-warning">Plus que {r.left} en stock</span>
          </span>
        </div>
      ))}
    </div>
  )
}

/* ---------------------------------- FAQ ---------------------------------- */

const FAQ: Array<[string, ReactNode]> = [
  [
    "Où arrive l’argent de mes ventes ?",
    "Directement sur votre compte. Vous connectez votre compte Wave Business et, si vous le souhaitez, votre compte marchand pour la carte. Butiki ne reçoit jamais l’argent de vos clients et ne le garde pas.",
  ],
  [
    "Butiki prend-il une commission sur mes ventes ?",
    "Non. Vous payez seulement votre abonnement mensuel. Wave et le prestataire carte prélèvent leurs propres frais, selon leurs conditions.",
  ],
  [
    "Faut-il un compte Wave Business ?",
    "Pour encaisser par Wave dans votre boutique, oui. Wave demande en général une pièce d’identité et un registre du commerce. Sans compte, vous pouvez quand même vendre avec le paiement à la livraison.",
  ],
  [
    "Que se passe-t-il à la fin de l’essai ?",
    `Pendant ${TRIAL_DAYS}${NB}jours, vous préparez votre boutique gratuitement. Pour la mettre en ligne, vous choisissez une offre et payez le premier mois. Sans offre, rien n’est supprimé : votre compte est simplement mis en pause.`,
  ],
  [
    "Mes clients doivent-ils créer un compte ?",
    "Non. Ils commandent avec leur nom et leur numéro de téléphone, puis suivent leur commande avec le lien reçu par SMS.",
  ],
  [
    "Est-ce que ça marche avec une petite connexion ?",
    "Oui. Les boutiques sont légères et s’ouvrent vite en 3G. L’espace commerçant fonctionne aussi bien sur téléphone que sur ordinateur.",
  ],
  ["Puis-je changer d’offre ?", "Oui, à tout moment depuis « Offre et facturation ». Le changement s’applique au mois suivant."],
]

/* ---------------------------------- Page ---------------------------------- */

export function LandingPage({ section }: { section: string | null }) {
  useEffect(() => {
    if (section) window.setTimeout(() => goTo(section, true), 50)
  }, [section])

  return (
    <div className="flex min-h-svh flex-col overflow-x-clip bg-background">
      <Header overlay />

      <main id="contenu" tabIndex={-1} className="outline-none">
        {/* Promesse : un seul moment orchestré au chargement (titre, puis la scène) */}
        <section aria-labelledby="hero" className="relative isolate -mt-16 overflow-hidden">
          {/* Étal de pagnes en fond : assombri, vignetté et grainé pour un rendu de magazine, lisible dans les deux thèmes */}
          <div aria-hidden className="pointer-events-none absolute inset-x-0 top-0 -z-10 h-[764px] overflow-hidden bg-[#0e0b26] md:h-[884px]">
            <img src="/exemples/fond-accueil.webp" alt="" fetchPriority="high" className="hero-bg size-full object-cover brightness-[.72] saturate-[.8]" />
            <div className="absolute inset-0 bg-[radial-gradient(120%_85%_at_50%_28%,rgb(14_11_38/0.42)_0%,rgb(14_11_38/0.78)_55%,rgb(14_11_38/0.96)_100%)]" />
            <div className="absolute inset-x-0 top-[18%] mx-auto h-72 max-w-3xl rounded-full bg-safran/15 blur-[120px]" />
            <div className="hero-grain absolute inset-0 opacity-[0.07] mix-blend-overlay" />
            <div className="absolute inset-x-0 bottom-0 h-56 bg-gradient-to-b from-transparent to-background" />
          </div>
          <div className="mx-auto flex max-w-6xl flex-col items-center gap-7 px-4 pt-36 text-center text-white md:px-8 md:pt-48">
            <p className="hero-sub inline-flex items-center gap-2.5 rounded-full border border-white/15 bg-white/[0.07] px-4 py-1.5 text-[13px] font-medium tracking-wide text-white/85 backdrop-blur-md">
              <span aria-hidden className="size-1.5 rounded-full bg-safran shadow-[0_0_12px_2px_color-mix(in_oklab,var(--safran)_60%,transparent)]" />
              La boutique en ligne des commerçants d’Afrique de l’Ouest
            </p>
            <h1 id="hero" className="hero-title max-w-4xl bg-gradient-to-b from-white from-50% to-white/80 bg-clip-text pb-2 text-[2.9rem] leading-[1] font-semibold tracking-[-0.045em] text-balance text-transparent md:text-[5.75rem]">
              Votre boutique en ligne, prête ce soir<span aria-hidden className="ml-[0.04em] inline-block size-[0.16em] rounded-full bg-safran" />
            </h1>
            <p className="hero-sub max-w-2xl text-lg font-light text-pretty text-white/80 md:text-[1.375rem] md:leading-[1.5]">
              Une boutique élégante, des paiements Wave, carte ou à la livraison, et tout se gère depuis votre téléphone.
            </p>
            <div className="hero-sub mt-2 flex flex-col gap-3 sm:flex-row sm:items-center">
              <Button asChild size="lg" className="h-13 rounded-full px-8 text-base shadow-[0_0_0_1px_rgb(255_255_255/0.12)_inset,0_12px_40px_-8px_color-mix(in_oklab,var(--primary)_85%,transparent)]">
                <a href="#/bienvenue">Créer ma boutique</a>
              </Button>
              <Button asChild size="lg" variant="ghost" className="h-13 rounded-full border border-white/20 bg-white/[0.06] px-7 text-base text-white backdrop-blur-md hover:bg-white/[0.12] hover:text-white">
                <a href="#/site/exemples">Voir les boutiques d’exemple</a>
              </Button>
            </div>
            <ul className="hero-sub flex flex-wrap justify-center gap-x-6 gap-y-2 text-sm text-white/70">
              {[`${TRIAL_DAYS}${NB}jours pour préparer votre boutique`, `Dès ${formatFCFA(PLANS[0]!.price)} par mois`, "Aucune commission sur vos ventes"].map((t) => (
                <li key={t} className="inline-flex items-center gap-1.5">
                  <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-4 text-safran" />
                  {t}
                </li>
              ))}
            </ul>
          </div>
          <div className="relative mx-auto mt-16 max-w-6xl px-4 pb-20 md:mt-24 md:px-8 md:pb-28">
            <div aria-hidden className="pointer-events-none absolute inset-x-[12%] top-10 -z-10 h-2/3 rounded-full bg-primary/40 blur-[100px]" />
            <HeroStage />
          </div>
        </section>

        <CountriesStrip />

        {/* Comment ça marche : une vraie suite d'étapes, donc numérotée */}
        <section id="fonctionnement" tabIndex={-1} aria-labelledby="how" className="scroll-mt-20 outline-none">
          <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-20 md:px-8 md:py-28">
            <Appear>
              <h2 id="how" className="max-w-2xl text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] text-balance md:text-[3.5rem]">
                Trois étapes, sans rien installer
              </h2>
            </Appear>
            <ol className="grid gap-4 md:grid-cols-3">
              {[
                ["Créez votre compte", "Avec Google, un e-mail ou votre numéro. Choisissez un nom et un modèle\u00a0: votre adresse en ligne est réservée tout de suite."],
                ["Ajoutez vos produits", "Prenez vos photos avec le téléphone, indiquez le prix dans votre monnaie, les tailles et les coloris. Le stock suit vos ventes."],
                ["Partagez votre lien", "Sur WhatsApp, Facebook ou TikTok. Vos clients commandent en trois écrans, et vous êtes prévenu à chaque commande."],
              ].map(([t, d], i) => (
                <Appear as="li" key={t} delay={i * 90} className="relative flex flex-col gap-3 overflow-hidden rounded-[1.75rem] bg-card p-7 shadow-card">
                  <span aria-hidden className="pointer-events-none absolute -top-6 -right-2 text-[8rem] leading-none font-semibold tracking-tighter text-foreground/[0.05] tabular">{i + 1}</span>
                  <span className="grid size-10 place-items-center rounded-full bg-foreground text-sm font-semibold text-background tabular">{i + 1}</span>
                  <h3 className="mt-2 text-xl font-semibold tracking-tight">{t}</h3>
                  <p className="text-pretty text-muted-foreground">{d}</p>
                </Appear>
              ))}
            </ol>
          </div>
        </section>

        <TemplatesShowcase />

        {/* Encaisser */}
        <section id="paiements" tabIndex={-1} aria-labelledby="pay" className="scroll-mt-20 outline-none">
          <div className="mx-auto grid max-w-6xl gap-12 px-4 py-20 md:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] md:items-center md:gap-16 md:px-8 md:py-28">
            <Appear className="flex flex-col gap-5">
              <h2 id="pay" className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] text-balance md:text-[3.5rem]">
                L’argent va directement sur votre compte
              </h2>
              <p className="text-lg text-pretty text-muted-foreground">
                Vous connectez votre propre compte Wave Business et votre compte marchand pour la carte. Vos clients paient, vous recevez. Butiki ne touche jamais l’argent de vos ventes.
              </p>
              <ul className="mt-2 flex flex-col divide-y divide-border/70 border-y border-border/70">
                {[
                  { t: "Wave", d: "Confirmation dans l’application, QR code sur ordinateur.", note: "Compte Wave Business" },
                  { t: "Carte Visa", d: "Page sécurisée de la banque du client.", note: "Compte marchand carte" },
                  { t: "À la livraison", d: "En espèces ou par Wave, à la réception.", note: "Aucun compte" },
                ].map((m) => (
                  <li key={m.t} className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-0.5 py-3.5">
                    <h3 className="font-semibold">{m.t}</h3>
                    <span className="text-xs text-muted-foreground">{m.note}</span>
                    <p className="w-full text-sm text-pretty text-muted-foreground">{m.d}</p>
                  </li>
                ))}
              </ul>
            </Appear>
            <Appear delay={120}>
              <CheckoutCard />
            </Appear>
          </div>
        </section>

        {/* Fonctions */}
        <section aria-labelledby="features" className="bg-card/60">
          <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-20 md:px-8 md:py-28">
            <Appear>
              <h2 id="features" className="max-w-2xl text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] text-balance md:text-[3.5rem]">
                Tout pour vendre, au même endroit
              </h2>
            </Appear>
            <Bento>
              <Tile className="md:col-span-4" title="Les commandes en un coup d’œil" text={"Chaque commande avec son paiement et sa livraison. Vous passez de «\u00a0À préparer\u00a0» à «\u00a0Expédiée\u00a0» en un geste."}>
                <OrdersPreview />
              </Tile>
              <Tile className="md:col-span-2" title="Le stock suit vos ventes" text="Prévenu avant la rupture.">
                <StockPreview />
              </Tile>
              <Tile className="md:col-span-2" title="Vos propres publicités" text="Bannières, emplacements promo, vente flash avec compte à rebours.">
                <AdsPreview />
              </Tile>
              <Tile className="md:col-span-2" title="Un lien à partager partout" text="Votre boutique ou un produit précis, avec sa photo.">
                <WhatsAppPreview />
              </Tile>
              <Tile className="md:col-span-2" title="Vos chiffres, simplement" text="Ventes, produits les plus vendus, moyens de paiement.">
                <StatsPreview />
              </Tile>
              <Tile className="md:col-span-3" title="Les fausses commandes repérées" text="Une analyse du risque sur chaque commande payée à la livraison.">
                <RiskPreview />
              </Tile>
              <Tile className="md:col-span-3" title="Votre équipe, avec ses accès" text="Vos employés gèrent les produits et les commandes avec leur propre compte. Vous gardez la main sur les réglages et les paiements.">
                <TeamPreview />
              </Tile>
            </Bento>
          </div>
        </section>

        <TrustSection />

        {/* Pensé pour ici */}
        <section aria-labelledby="local" className="mx-auto flex max-w-6xl flex-col gap-12 border-t border-border/60 px-4 py-20 md:px-8 md:py-28">
          <h2 id="local" className="max-w-2xl text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] text-balance md:text-[3.5rem]">
            Pensé pour les commerçants d’ici
          </h2>
          <ul className="grid gap-8 sm:grid-cols-2 lg:grid-cols-4">
            {[
              { icon: Wifi01Icon, t: "Rapide en 3G", d: "Des boutiques légères, qui s’ouvrent vite même avec une petite connexion." },
              { icon: SmartPhone01Icon, t: "Tout depuis le téléphone", d: "Créer, ajouter un produit, suivre une commande : tout se fait sur mobile." },
              { icon: Coins01Icon, t: "Dans votre monnaie", d: "FCFA, franc guinéen, dalasi, leone ou shilling\u00a0: vos prix et vos ventes, sans conversion." },
              { icon: LanguageCircleIcon, t: "En français", d: "L’interface, l’aide et l’assistance sont en français." },
            ].map((f) => (
              <li key={f.t} className="flex flex-col gap-2">
                <HugeiconsIcon icon={f.icon} strokeWidth={1.6} className="size-7 text-primary-ink" />
                <h3 className="mt-1 text-lg font-semibold">{f.t}</h3>
                <p className="text-pretty text-muted-foreground">{f.d}</p>
              </li>
            ))}
          </ul>
        </section>

        {/* Offres */}
        <section id="tarifs" tabIndex={-1} aria-labelledby="plans" className="scroll-mt-20 border-y border-border/60 bg-card outline-none">
          <div className="mx-auto flex max-w-6xl flex-col gap-12 px-4 py-20 md:px-8 md:py-28">
            <div className="flex flex-col gap-4">
              <h2 id="plans" className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] md:text-[3.5rem]">Un prix fixe chaque mois</h2>
              <p className="max-w-xl text-lg text-pretty text-muted-foreground">
                {TRIAL_DAYS}{NB}jours pour préparer votre boutique sans payer. Vous choisissez une offre au moment de la mettre en ligne.
              </p>
            </div>
            <ul className="grid gap-5 md:grid-cols-3">
              {PLANS.map((p) => (
                <li key={p.id} className="flex flex-col gap-5 rounded-[1.75rem] bg-background p-7 ring-1 ring-border/60 transition-shadow hover:shadow-pop md:p-8">
                  <div className="flex flex-col gap-1">
                    <h3 className="text-xl font-semibold">{p.name}</h3>
                    <p className="text-muted-foreground">{p.summary}</p>
                  </div>
                  <p className="flex flex-wrap items-baseline gap-x-1.5 gap-y-1">
                    <span className="text-[2.5rem] leading-none font-semibold tracking-[-0.03em] tabular">{formatFCFA(p.price)}</span>
                    <span className="text-muted-foreground">par mois</span>
                  </p>
                  {p.indicative && <p className="-mt-3 text-xs text-muted-foreground">Prix indicatif, confirmé au lancement.</p>}
                  <ul className="flex flex-1 flex-col gap-2.5">
                    {p.features.map((f) => (
                      <li key={f} className="flex gap-2.5 text-sm">
                        <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="mt-px size-[18px] shrink-0 text-primary-ink" />
                        {f}
                      </li>
                    ))}
                  </ul>
                  <Button asChild size="lg" variant="outline" className="h-12 rounded-full bg-card text-base">
                    <a href="#/bienvenue">Commencer l’essai</a>
                  </Button>
                </li>
              ))}
            </ul>
            <p className="text-sm text-muted-foreground">Les frais de Wave et du prestataire carte s’ajoutent, selon leurs propres conditions. Butiki n’en touche aucune part.</p>
          </div>
        </section>

        {/* Questions */}
        <section id="questions" tabIndex={-1} aria-labelledby="faq" className="mx-auto grid max-w-6xl scroll-mt-20 gap-10 px-4 py-20 outline-none md:grid-cols-[minmax(0,0.8fr)_minmax(0,1.2fr)] md:px-8 md:py-28">
          <div className="flex flex-col gap-4">
            <h2 id="faq" className="text-[2.25rem] leading-[1.05] font-semibold tracking-[-0.03em] md:text-[3.5rem]">Questions fréquentes</h2>
            <p className="text-muted-foreground">Une autre question{NNB}? <a href="#/site/aide" className="font-medium text-primary-ink underline-offset-2 hover:underline">Centre d’aide</a></p>
          </div>
          <div className="flex flex-col border-t border-border/70">
            {FAQ.map(([q, a]) => (
              <details key={q} className="group border-b border-border/70">
                <summary className={cn("flex min-h-16 cursor-pointer list-none items-center gap-4 py-3 text-lg font-medium [&::-webkit-details-marker]:hidden", focusRing)}>
                  <span className="flex-1">{q}</span>
                  <HugeiconsIcon icon={ArrowDown01Icon} strokeWidth={2} className="size-5 shrink-0 text-muted-foreground transition-transform duration-200 group-open:rotate-180" />
                </summary>
                <p className="pb-5 text-pretty text-muted-foreground">{a}</p>
              </details>
            ))}
          </div>
        </section>

        {/* Dernier appel */}
        <section aria-labelledby="cta" className="px-4 pb-16 md:px-8 md:pb-24">
          <div className="relative mx-auto flex max-w-6xl flex-col items-start gap-6 overflow-hidden rounded-[2.25rem] bg-[#1d1d1f] px-6 py-14 text-white md:items-center md:px-12 md:py-24 md:text-center dark:bg-card">
            <div aria-hidden className="pointer-events-none absolute inset-0 hidden opacity-25 md:block">
              {["/exemples/sac-1.webp", "/exemples/robe-1.webp", "/exemples/bougie-1.webp", "/exemples/karite-1.webp"].map((src, i) => (
                <img key={src} src={src} alt="" loading="lazy" className={cn("absolute size-44 rounded-3xl object-cover", ["-top-8 -left-6 rotate-[-8deg]", "-bottom-10 left-24 rotate-[6deg]", "-top-10 right-16 rotate-[7deg]", "-right-6 -bottom-8 rotate-[-5deg]"][i])} />
              ))}
            </div>
            <h2 id="cta" className="relative max-w-2xl text-[2.25rem] leading-[1.02] font-semibold tracking-[-0.035em] text-balance md:text-[4rem]">
              Ouvrez votre boutique aujourd’hui<span aria-hidden className="ml-[0.05em] inline-block size-[0.17em] rounded-full bg-safran" />
            </h2>
            <p className="relative max-w-lg text-lg text-pretty text-white/70 dark:text-muted-foreground">
              {TRIAL_DAYS}{NB}jours pour tout préparer. Vous ne payez qu’au moment de mettre la boutique en ligne.
            </p>
            <Button asChild size="lg" className="relative h-13 rounded-full bg-white px-8 text-base text-[#1d1d1f] hover:bg-white/90 dark:bg-primary dark:text-primary-foreground">
              <a href="#/bienvenue">Créer ma boutique</a>
            </Button>
          </div>
        </section>
      </main>

      <SiteFooter />
    </div>
  )
}

/** Pied de page du site, commun à toutes ses pages. */
export function SiteFooter() {
  return (
  <footer className="border-t border-border/60 bg-card">
    <div className="mx-auto grid max-w-6xl gap-8 px-4 py-12 text-sm sm:grid-cols-2 md:grid-cols-4 md:px-8">
      <div className="flex flex-col gap-3">
        <Logo className="h-6 self-start" />
        <p className="text-muted-foreground">La boutique en ligne des commerçants d’Afrique de l’Ouest.</p>
      </div>
      <nav aria-label="Produit" className="flex flex-col gap-0.5">
        <p className="mb-1 font-medium">Produit</p>
        <SectionLink to="fonctionnement" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Comment ça marche</SectionLink>
        <a href="#/site/tarifs" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Tarifs</a>
        <a href="#/site/exemples" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Boutiques d’exemple</a>
      </nav>
      <nav aria-label="Aide" className="flex flex-col gap-0.5">
        <p className="mb-1 font-medium">Aide</p>
        <SectionLink to="questions" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Questions fréquentes</SectionLink>
        <a href="#/site/aide" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Centre d’aide</a>
        <a href="#/connexion" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Se connecter</a>
      </nav>
      <nav aria-label="Informations légales" className="flex flex-col gap-0.5">
        <p className="mb-1 font-medium">Légal</p>
        <a href="#/site/cgu" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Conditions d’utilisation</a>
        <a href="#/site/confidentialite" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Confidentialité</a>
        <a href="#/site/mentions" className="inline-flex min-h-8 items-center text-muted-foreground hover:text-foreground">Mentions légales</a>
      </nav>
    </div>
    <div className="border-t border-border/60">
      <div className="mx-auto flex max-w-6xl flex-col gap-2 px-4 py-5 text-xs text-muted-foreground md:flex-row md:justify-between md:px-8">
        <p>
          © 2026 Butiki. Conçu et développé à Abidjan par{" "}
          <a href="https://github.com/Jackson-git-lab" target="_blank" rel="noreferrer" className="inline-flex min-h-6 items-center font-medium text-foreground underline-offset-2 hover:underline">Koffi Koffi Jacques-son</a>.
        </p>
        <p className="max-w-xl md:text-right">
          Wave et Visa sont des marques de leurs propriétaires. Butiki n’est ni partenaire ni affilié à ces sociétés{NNB};
          il se connecte aux comptes que les commerçants ouvrent eux-mêmes.
        </p>
      </div>
    </div>
  </footer>
  )
}

/** Pages annexes du site, à rédiger (aide et textes légaux). */
export function SitePendingPage({ title }: { title: string }) {
  return (
    <div className="flex min-h-svh flex-col bg-background">
      <Header />
      <main className="mx-auto flex w-full max-w-xl flex-1 flex-col items-start gap-4 px-4 py-16">
        <h1 className="text-3xl font-semibold tracking-tight">{title}</h1>
        <p className="text-muted-foreground">
          Cette page reste à rédiger{title === "Centre d’aide" ? "" : " avec un juriste (loi ivoirienne n° 2013-450 pour la confidentialité)"}. Elle n’est pas encore dans le prototype.
        </p>
        <Button asChild variant="outline" className="h-11 rounded-full px-5">
          <a href="#/site">Retour à l’accueil</a>
        </Button>
      </main>
    </div>
  )
}
