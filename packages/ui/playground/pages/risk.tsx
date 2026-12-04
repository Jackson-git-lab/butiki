import { HugeiconsIcon } from "@hugeicons/react"
import { Alert02Icon, Call02Icon, CheckmarkCircle02Icon, MinusSignCircleIcon, ShieldUserIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { cn } from "../../src/lib/utils"
import { intlPhone, telHref } from "../../src/lib/countries"
import { orderRisk, type ExampleOrder, type RiskLevel } from "../data"
import { setProto, useProto } from "../store"

export const RISK: Record<RiskLevel, { label: string; variant: "success" | "warning" | "danger"; bars: number; color: string }> = {
  faible: { label: "Risque faible", variant: "success", bars: 1, color: "bg-success" },
  moyen: { label: "Risque moyen", variant: "warning", bars: 2, color: "bg-warning" },
  eleve: { label: "Risque élevé", variant: "danger", bars: 3, color: "bg-danger" },
}

export function RiskBadge({ level }: { level: RiskLevel }) {
  return (
    <Badge variant={RISK[level].variant}>
      <HugeiconsIcon icon={level === "faible" ? CheckmarkCircle02Icon : Alert02Icon} strokeWidth={2} />
      {RISK[level].label}
    </Badge>
  )
}

/** Analyse du risque d'une commande, avec ses raisons et l'action conseillée. */
export function RiskCard({ order }: { order: ExampleOrder }) {
  const proto = useProto()
  const r = orderRisk(order)
  const blocked = proto.blocked.includes(order.phone)
  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex flex-wrap items-center gap-2">
          <HugeiconsIcon icon={ShieldUserIcon} strokeWidth={1.8} className="size-5" />
          Analyse du risque
        </CardTitle>
        <CardDescription>Pour repérer les fausses commandes avant d’expédier.</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-4 text-sm">
        <div className="flex flex-col gap-2">
          <RiskBadge level={r.level} />
          <div aria-hidden className="grid grid-cols-3 gap-1">
            {[1, 2, 3].map((i) => (
              <span key={i} className={cn("h-1.5 rounded-full", i <= RISK[r.level].bars ? RISK[r.level].color : "bg-muted")} />
            ))}
          </div>
        </div>
        {r.reasons.length > 0 && (
          <ul className="flex flex-col gap-2">
            {r.reasons.map((x) => (
              <li key={x.text} className="flex items-start gap-2">
                <HugeiconsIcon icon={x.bad ? Alert02Icon : CheckmarkCircle02Icon} strokeWidth={2} className={cn("mt-0.5 size-4 shrink-0", x.bad ? "text-warning" : "text-success")} />
                <span>{x.text}</span>
              </li>
            ))}
          </ul>
        )}
        <p className="rounded-lg bg-muted/70 px-3 py-2.5">{r.advice}</p>
        <div className="flex flex-col gap-2">
          {r.level !== "faible" && (
            <Button asChild variant="outline" className="w-full">
              <a href={telHref(order.phone)}>
                <HugeiconsIcon icon={Call02Icon} strokeWidth={2} />
                Appeler pour confirmer
              </a>
            </Button>
          )}
          <Button
            variant="ghost"
            className={cn("w-full", !blocked && "text-danger hover:text-danger")}
            onClick={() => {
              setProto({ blocked: blocked ? proto.blocked.filter((p) => p !== order.phone) : [...proto.blocked, order.phone] })
              toast(blocked ? "Numéro débloqué" : "Numéro bloqué", {
                description: blocked ? `${intlPhone(order.phone)} peut de nouveau payer à la livraison.` : `${intlPhone(order.phone)} ne pourra plus payer à la livraison dans votre boutique. Il peut toujours payer par Wave ou par carte.`,
              })
            }}
          >
            <HugeiconsIcon icon={MinusSignCircleIcon} strokeWidth={2} />
            {blocked ? "Débloquer ce numéro" : "Bloquer ce numéro"}
          </Button>
        </div>
      </CardContent>
    </Card>
  )
}
