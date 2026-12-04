import * as React from "react"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"
import {
  Cancel01Icon,
  CheckmarkCircle02Icon,
  Clock01Icon,
  DeliveryTruck01Icon,
  InformationCircleIcon,
  PackageIcon,
  Alert02Icon,
  ArrowTurnBackwardIcon,
  ArrowUpRight01Icon,
  ArrowDownRight01Icon,
  ArrowLeft01Icon,
} from "@hugeicons/core-free-icons"

import { cn, formatFCFA } from "../lib/utils"
import { Badge } from "./ui/badge"
import { Card } from "./ui/card"

/* ------------------------------------------------------------------ */
/* Statuts : libellé + icône + couleur. Jamais la couleur seule.       */
/* Statuts de commande et de paiement du cahier des charges (A.5, B.6). */
/* ------------------------------------------------------------------ */

export type OrderStatus = "nouvelle" | "payee" | "en_preparation" | "expediee" | "livree" | "annulee" | "remboursee"
export type PaymentStatus = "en_attente" | "reussi" | "echoue" | "expire" | "rembourse" | "a_la_livraison"
type Tone = "neutral" | "success" | "warning" | "danger" | "info"

const ORDER: Record<OrderStatus, [string, Tone, IconSvgElement]> = {
  nouvelle: ["Nouvelle", "info", InformationCircleIcon],
  // Statut « Payée » du cahier des charges : le paiement a déjà sa pastille,
  // on affiche donc ce qu'il reste à faire.
  payee: ["À préparer", "warning", PackageIcon],
  en_preparation: ["En préparation", "info", PackageIcon],
  expediee: ["Expédiée", "info", DeliveryTruck01Icon],
  livree: ["Livrée", "neutral", CheckmarkCircle02Icon],
  annulee: ["Annulée", "danger", Cancel01Icon],
  remboursee: ["Remboursée", "neutral", ArrowTurnBackwardIcon],
}

const PAYMENT: Record<PaymentStatus, [string, Tone, IconSvgElement]> = {
  en_attente: ["En attente", "warning", Clock01Icon],
  reussi: ["Payé", "success", CheckmarkCircle02Icon],
  echoue: ["Échoué", "danger", Alert02Icon],
  expire: ["Expiré", "danger", Clock01Icon],
  rembourse: ["Remboursé", "neutral", ArrowTurnBackwardIcon],
  a_la_livraison: ["À la livraison", "neutral", DeliveryTruck01Icon],
}

function StatusPill({ label, tone, icon }: { label: string; tone: Tone; icon: IconSvgElement }) {
  return (
    <Badge variant={tone} className="h-6 gap-1 rounded-full pr-2.5 pl-1.5 text-[12px]">
      <HugeiconsIcon icon={icon} strokeWidth={2} className="size-3.5!" />
      {label}
    </Badge>
  )
}

export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  const [label, tone, icon] = ORDER[status]
  return <StatusPill label={label} tone={tone} icon={icon} />
}

export function PaymentStatusBadge({ status }: { status: PaymentStatus }) {
  const [label, tone, icon] = PAYMENT[status]
  return <StatusPill label={label} tone={tone} icon={icon} />
}

/* ------------------------------- Prix ------------------------------- */

export function Price({ amount, compareAt, className }: { amount: number; compareAt?: number; className?: string }) {
  return (
    <span className={cn("inline-flex items-baseline gap-2 tabular", className)}>
      <span className="font-medium">{formatFCFA(amount)}</span>
      {compareAt != null && compareAt > amount && (
        <s className="text-[0.875em] text-muted-foreground">
          <span className="sr-only">Prix avant réduction : </span>
          {formatFCFA(compareAt)}
        </s>
      )}
    </span>
  )
}

/* ---------------------------- En-tête de page ---------------------------- */
/* Titre, retour, méta et actions à droite : l'action principale est la seule en couleur. */

export function PageHeader({
  title,
  back,
  meta,
  actions,
  subtitle,
  className,
}: {
  title: React.ReactNode
  back?: { href: string; label: string }
  meta?: React.ReactNode
  actions?: React.ReactNode
  /** Phrase sous le titre (accueil, résumé). */
  subtitle?: React.ReactNode
  className?: string
}) {
  return (
    <div className={cn("flex flex-wrap items-start gap-x-3 gap-y-3 sm:items-center", className)}>
      {back && (
        <a
          href={back.href}
          aria-label={back.label}
          className="-ml-1.5 inline-grid size-8 shrink-0 place-items-center rounded-lg text-muted-foreground transition-colors hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
        >
          <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-5" />
        </a>
      )}
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <div className="flex min-w-0 flex-wrap items-center gap-x-3 gap-y-1.5">
          <h1 className="font-display text-[24px] leading-tight font-semibold tracking-[-0.025em] md:text-[28px]">{title}</h1>
          {meta}
        </div>
        {subtitle && <p className="text-[15px] text-pretty text-muted-foreground">{subtitle}</p>}
      </div>
      {actions && <div className="flex w-full items-center gap-2 print:hidden sm:w-auto [&>*]:flex-1 sm:[&>*]:flex-none">{actions}</div>}
    </div>
  )
}

/* --------------------------- Indicateur chiffré --------------------------- */

export function MetricCard({
  label,
  value,
  delta,
  hint,
  spark,
  className,
}: {
  label: string
  /** Valeur déjà formatée ; null = pas encore de donnée (affiche « – »). */
  value: string | null
  /** Variation en % par rapport à la période précédente. */
  delta?: number | null
  hint?: string
  /** Petite courbe des derniers jours (une seule série, sans axe). */
  spark?: number[]
  className?: string
}) {
  const up = delta != null && delta >= 0
  return (
    <Card className={cn("gap-1.5 px-5 py-4", className)}>
      <p className="text-[13px] text-muted-foreground">{label}</p>
      <div className="flex flex-wrap items-baseline gap-x-2 gap-y-0.5">
        <p className="font-display text-[22px] font-semibold tracking-[-0.025em] whitespace-nowrap tabular md:text-[26px]">{value ?? "–"}</p>
        {delta != null && (
          <span className={cn("inline-flex items-center gap-0.5 text-xs font-medium whitespace-nowrap tabular", up ? "text-success" : "text-danger")}>
            <HugeiconsIcon icon={up ? ArrowUpRight01Icon : ArrowDownRight01Icon} strokeWidth={2.2} className="size-3.5" />
            {Math.abs(delta).toLocaleString("fr-FR")} %
            <span className="sr-only">{up ? "en hausse" : "en baisse"}</span>
          </span>
        )}
      </div>
      {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
      {spark && spark.length > 1 && <Sparkline values={spark} />}
    </Card>
  )
}

/** Courbe miniature : trait de 2 px, dernier point marqué ; purement décorative (la valeur est écrite au-dessus). */
export function Sparkline({ values, className }: { values: number[]; className?: string }) {
  const w = 120
  const h = 32
  const max = Math.max(...values, 1)
  const min = Math.min(...values, 0)
  const x = (i: number) => (i / (values.length - 1)) * (w - 4) + 2
  const y = (v: number) => h - 3 - ((v - min) / (max - min || 1)) * (h - 6)
  const d = values.map((v, i) => `${i ? "L" : "M"}${x(i).toFixed(1)},${y(v).toFixed(1)}`).join(" ")
  const last = values.length - 1
  return (
    <svg viewBox={`0 0 ${w} ${h}`} preserveAspectRatio="none" aria-hidden className={cn("mt-2 h-8 w-full overflow-visible", className)}>
      <path d={`${d} L${x(last)},${h} L${x(0)},${h} Z`} className="fill-primary/[0.07]" />
      <path d={d} fill="none" strokeWidth={2} strokeLinecap="round" strokeLinejoin="round" vectorEffect="non-scaling-stroke" className="stroke-primary" />
      <circle cx={x(last)} cy={y(values[last]!)} r={3} className="fill-primary stroke-card" strokeWidth={2} vectorEffect="non-scaling-stroke" />
    </svg>
  )
}
