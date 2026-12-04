import { HugeiconsIcon } from "@hugeicons/react"
import {
  Alert02Icon,
  ArrowRight01Icon,
  CheckmarkCircle02Icon,
  DiscountTagIcon,
  Megaphone01Icon,
  PackageAddIcon,
  ShoppingBasketAdd01Icon,
  PackageIcon,
  PackageOutOfStockIcon,
  PlusSignIcon,
  WhatsappIcon,
} from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { MetricCard, OrderStatusBadge, PageHeader, Price } from "../../src/components/commerce"
import { lowStock, orders, products, stats, visitsWeek } from "../data"
import { DAYS, dayOf, paid, SalesChart } from "./stats"
import { Phone, StoreScreen } from "./landing-parts"
import { TEMPLATE_NAMES } from "../storefront/frame"
import { legalComplete } from "./legal-info"
import { InstallAppCard } from "./install"
import { useState } from "react"
import { cn, formatFCFA } from "../../src/lib/utils"

const NB = "\u00a0"
import { ExampleNotice } from "./shared"
import { useProto } from "../store"

const plural = (n: number, one: string, many: string) => `${n} ${n > 1 ? many : one}`

const SHOP_URL = "exemple.butiki.ci"

async function copyShopLink() {
  try {
    await navigator.clipboard.writeText(`https://${SHOP_URL}`)
    toast.success("Lien copié", { description: "Collez-le dans WhatsApp ou vos réseaux." })
  } catch {
    toast.error("Copie impossible", { description: `Copiez le lien à la main : ${SHOP_URL}` })
  }
}


export function HomePage() {
  const proto = useProto()
  const setup: Array<{ label: string; done: boolean; detail?: string; href?: string; action?: () => void }> = [
    { label: "Ajouter votre logo", done: true },
    { label: "Ajouter 5 produits", done: products.length >= 5, detail: `${Math.min(products.length, 5)} sur 5` },
    { label: "Connecter votre compte Wave", done: proto.wave.connected, detail: "L’argent des ventes arrive directement chez vous", href: "#/paiements" },
    { label: "Définir vos zones de livraison", done: proto.deliverySet, href: "#/livraison" },
    { label: "Compléter vos informations légales", done: legalComplete(proto.legal), detail: "Nom, adresse, e-mail et téléphone, obligatoires pour vendre en ligne", href: "#/parametres?onglet=legal" },
    { label: "Choisir une offre et publier", done: proto.published, detail: "Pour ouvrir votre boutique au public", href: "#/offres" },
  ]
  const done = setup.filter((s) => s.done).length
  const [guide, setGuide] = useState(true)
  // Le prénom seulement s'il est réel (pas le nom d'exemple).
  const first = /exemple/i.test(proto.session?.name ?? "") ? "" : (proto.session?.name || "").split(" ")[0]
  const hour = new Date().getHours()
  const hello = hour < 5 || hour >= 18 ? "Bonsoir" : "Bonjour"
  const today = new Date().toLocaleDateString("fr-FR", { weekday: "long", day: "numeric", month: "long" })
  // Séries des 7 derniers jours, calculées à partir des mêmes commandes que Statistiques.
  const salesDays = DAYS.map((d) => orders.filter((o) => paid(o) && dayOf(o) === d).reduce((t, o) => t + o.total, 0))
  const ordersDays = DAYS.map((d) => orders.filter((o) => dayOf(o) === d).length)
  const week = salesDays.reduce((a, b) => a + b, 0)
  return (
    <div className="flex flex-col gap-6">
      <ExampleNotice />
      <PageHeader
        title={`${hello}${first ? `, ${first}` : ""}`}
        subtitle={
          <>
            {today.charAt(0).toUpperCase() + today.slice(1)}. {plural(stats.toPrepare, "commande à préparer", "commandes à préparer")}, {formatFCFA(stats.todaySales)} encaissés aujourd’hui.
          </>
        }
        actions={
          <Button asChild>
            <a href="#/produits/nouveau">
              <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
              Ajouter un produit
            </a>
          </Button>
        }
      />

      {/* Raccourcis */}
      <nav aria-label="Raccourcis" className="-mx-4 overflow-x-auto px-4 [scrollbar-width:none] md:mx-0 md:px-0 [&::-webkit-scrollbar]:hidden">
        <ul className="flex gap-3 md:grid md:grid-cols-4">
          {[
            { icon: PackageAddIcon, t: "Ajouter un produit", href: "#/produits/nouveau" },
            { icon: ShoppingBasketAdd01Icon, t: "Créer une commande", href: "#/commandes/nouvelle" },
            { icon: DiscountTagIcon, t: "Créer un code promo", href: "#/marketing" },
            { icon: Megaphone01Icon, t: "Gérer les publicités", href: "#/apparence" },
          ].map((q) => (
            <li key={q.t} className="w-40 shrink-0 md:w-auto">
              <a href={q.href} className="group flex h-full flex-col gap-3 rounded-2xl bg-card p-4 shadow-card transition-[box-shadow,transform] duration-200 ease-[var(--ease-apple)] hover:shadow-pop active:scale-[0.98] focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
                <span className="grid size-10 place-items-center rounded-xl bg-primary/10 text-primary-ink transition-transform duration-300 ease-[var(--ease-apple)] group-hover:scale-105">
                  <HugeiconsIcon icon={q.icon} strokeWidth={1.8} className="size-5" />
                </span>
                <span className="text-sm font-medium">{q.t}</span>
              </a>
            </li>
          ))}
        </ul>
      </nav>

      <InstallAppCard />

      {/* Guide de démarrage */}
      {guide && (
      <Card>
        <CardHeader>
          <div className="flex items-center gap-3">
            <ProgressRing value={done / setup.length} />
            <div className="flex flex-col gap-1">
              <CardTitle>Préparez votre boutique</CardTitle>
              <CardDescription className="tabular">{done} étapes sur {setup.length} terminées</CardDescription>
            </div>
          </div>
          <CardAction>
            <Button variant="ghost" size="sm" onClick={() => setGuide(false)}>Masquer</Button>
          </CardAction>
        </CardHeader>
        <CardContent className="flex flex-col gap-1">
          <ul className="-mx-2 flex flex-col">
            {setup.map((s) => {
              const inner = (
                <>
                  {s.done ? (
                    <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-5 shrink-0 text-success" />
                  ) : (
                    <span className="size-5 shrink-0 rounded-full border-[1.5px] border-dashed border-muted-foreground/50" aria-hidden />
                  )}
                  <span className="min-w-0 flex-1">
                    <span className={s.done ? "text-sm text-muted-foreground line-through decoration-muted-foreground/40" : "text-sm font-medium"}>{s.label}</span>
                    {s.detail && <span className="block text-xs text-muted-foreground tabular">{s.detail}</span>}
                  </span>
                  <span className="sr-only">{s.done ? "Terminé" : "À faire"}</span>
                  {!s.done && <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 text-muted-foreground" />}
                </>
              )
              const cls = "flex w-full items-center gap-3 rounded-lg px-2 py-2.5 text-left"
              const interactive = `${cls} transition-colors hover:bg-foreground/[0.035] focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none`
              return (
                <li key={s.label}>
                  {s.done ? (
                    <div className={cls}>{inner}</div>
                  ) : s.href ? (
                    <a href={s.href} className={interactive}>{inner}</a>
                  ) : (
                    <button type="button" onClick={s.action} className={interactive}>{inner}</button>
                  )}
                </li>
              )
            })}
          </ul>
        </CardContent>
      </Card>
      )}

      {/* Indicateurs */}
      <section aria-label="Indicateurs du jour" className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <MetricCard label="Encaissé aujourd’hui" value={formatFCFA(stats.todaySales)} delta={12} spark={salesDays} />
        <MetricCard label="Commandes aujourd’hui" value={String(stats.todayOrders)} delta={-8} spark={ordersDays} />
        <MetricCard label="Visites de la boutique" value="182" delta={21} spark={visitsWeek} />
        <MetricCard label="Taux de conversion" value={`${((stats.todayOrders / 182) * 100).toLocaleString("fr-FR", { maximumFractionDigits: 1 })}\u00a0%`} hint="Visites qui commandent" />
      </section>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        <Card>
          <CardHeader>
            <CardTitle>Ventes encaissées, 7 derniers jours</CardTitle>
            <CardDescription className="font-display text-2xl font-semibold tracking-[-0.02em] text-foreground tabular">{formatFCFA(week)}</CardDescription>
            <CardAction>
              <Button variant="ghost" size="sm" asChild>
                <a href="#/statistiques">
                  Statistiques
                  <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} />
                </a>
              </Button>
            </CardAction>
          </CardHeader>
          <CardContent>
            <SalesChart values={salesDays} className="h-64" />
          </CardContent>
        </Card>
        <StorePreviewCard />
      </div>

      <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        {/* Dernières commandes */}
        <Card className="gap-0 pb-0">
          <CardHeader className="pb-3">
            <CardTitle>Dernières commandes</CardTitle>
            <CardAction>
              <Button variant="ghost" size="sm" asChild>
                <a href="#/commandes">
                  Tout voir
                  <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} />
                </a>
              </Button>
            </CardAction>
          </CardHeader>
          <ul className="border-t border-border/70">
            {orders.slice(0, 5).map((o) => (
              <li key={o.id} className="border-b border-border/70 last:border-0">
                <a href={`#/commandes/${o.id}`} className="flex items-center gap-3 px-5 py-3 transition-colors hover:bg-muted/50 focus-visible:bg-muted/60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset">
                  <span className="min-w-0 flex-1">
                    <span className="flex items-center gap-2 text-sm font-medium tabular">n° {o.id}</span>
                    <span className="block truncate text-xs text-muted-foreground">{o.customer} · {o.date}</span>
                  </span>
                  <span className="hidden sm:block"><OrderStatusBadge status={o.status} /></span>
                  <Price amount={o.total} className="text-sm" />
                </a>
              </li>
            ))}
          </ul>
        </Card>

        {/* À traiter */}
        <div className="flex flex-col gap-5">
          <Card className="gap-3">
            <CardHeader>
              <CardTitle>À traiter</CardTitle>
            </CardHeader>
            <CardContent className="-mx-2 flex flex-col px-5">
              <TodoRow icon={PackageIcon} tone="text-primary-ink" label={plural(stats.toPrepare, "commande à préparer", "commandes à préparer")} href="#/commandes?vue=a_traiter" />
              <TodoRow icon={Alert02Icon} tone="text-danger" label={plural(stats.failedPayments, "paiement échoué", "paiements échoués")} href="#/commandes?vue=non_payees" />
              <TodoRow icon={PackageOutOfStockIcon} tone="text-warning" label={plural(lowStock, "produit bientôt épuisé", "produits bientôt épuisés")} href="#/produits" />
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  )
}

/** Anneau de progression du guide de démarrage. */
function ProgressRing({ value, className }: { value: number; className?: string }) {
  const r = 18
  const c = 2 * Math.PI * r
  return (
    <svg viewBox="0 0 44 44" className={cn("size-11 -rotate-90", className)} role="img" aria-label={`${Math.round(value * 100)}${NB}% terminé`}>
      <circle cx="22" cy="22" r={r} fill="none" strokeWidth="4" className="stroke-muted" />
      <circle cx="22" cy="22" r={r} fill="none" strokeWidth="4" strokeLinecap="round" strokeDasharray={c} strokeDashoffset={c * (1 - value)} className="stroke-primary transition-[stroke-dashoffset] duration-700 ease-[var(--ease-apple)]" />
    </svg>
  )
}

/** Aperçu vivant de la boutique : le modèle choisi, sa couleur, son état et le partage. */
function StorePreviewCard() {
  const proto = useProto()
  return (
    <Card className="gap-4 overflow-hidden pb-0">
      <CardHeader>
        <CardTitle>Votre boutique</CardTitle>
        <CardDescription>
          Modèle {TEMPLATE_NAMES[proto.template]}, {proto.published ? "en ligne" : "pas encore en ligne"}
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        <div className="flex gap-2">
          <Button asChild variant="outline" size="sm" className="flex-1">
            <a href="#/boutique">Voir</a>
          </Button>
          <Button asChild variant="outline" size="sm" className="flex-1">
            <a href="#/apparence">Personnaliser</a>
          </Button>
        </div>
        {proto.published ? (
          <Button onClick={copyShopLink}>
            <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
            Partager sur WhatsApp
          </Button>
        ) : (
          <Button asChild>
            <a href="#/offres">Choisir une offre et publier</a>
          </Button>
        )}
      </CardContent>
      <div className="relative flex h-60 justify-center overflow-hidden bg-gradient-to-b from-muted/70 to-muted px-6 pt-6" aria-hidden>
        <Phone className="w-[200px]">
          <div style={{ ["--primary" as string]: proto.shopColor }}>
            <StoreScreen template={proto.template} compact />
          </div>
        </Phone>
      </div>
    </Card>
  )
}

function TodoRow({ icon, tone, label, href }: { icon: typeof PackageIcon; tone: string; label: string; href: string }) {
  return (
    <a href={href} className="flex items-center gap-3 rounded-lg px-2 py-2.5 transition-colors hover:bg-foreground/[0.035] focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
      <span className="grid size-8 place-items-center rounded-lg bg-muted">
        <HugeiconsIcon icon={icon} strokeWidth={1.9} className={`size-4.5 ${tone}`} />
      </span>
      <span className="flex-1 text-sm font-medium tabular">{label}</span>
      <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 text-muted-foreground" />
    </a>
  )
}
