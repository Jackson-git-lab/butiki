import { useState } from "react"

import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { ToggleGroup, ToggleGroupItem } from "../../src/components/ui/toggle-group"
import { MetricCard, PageHeader } from "../../src/components/commerce"
import { cn, formatFCFA } from "../../src/lib/utils"
import { orders, visitsWeek, type ExampleOrder } from "../data"
import { ExampleNotice } from "./shared"

const NB = " "
/* Les 7 derniers jours de l'exemple : aujourd'hui = 2 décembre 2026. */
export const DAYS = ["26 nov.", "27 nov.", "28 nov.", "29 nov.", "30 nov.", "1 déc.", "2 déc."]
export const SHORT = ["jeu.", "ven.", "sam.", "dim.", "lun.", "mar.", "mer."]
export const dayOf = (o: ExampleOrder) => (o.today ? "2 déc." : o.date.startsWith("Hier") ? "1 déc." : o.date.split(",")[0]!)
export const paid = (o: ExampleOrder) => o.payment === "reussi"
const counted = (o: ExampleOrder) => o.status !== "annulee" && o.status !== "remboursee"

/** Barres verticales, une seule série : pas de légende, le titre la nomme ; valeur au survol ou au clavier. */
export function SalesChart({ values, className }: { values: number[]; className?: string }) {
  const [hover, setHover] = useState<number | null>(null)
  const max = Math.max(...values, 1)
  return (
    <div className="flex flex-col gap-2">
      <div className={cn("relative flex h-48 items-end gap-1.5 border-b border-border md:gap-3", className)} role="list" aria-label="Ventes encaissées par jour">
        {values.map((v, i) => (
          <div key={DAYS[i]} role="listitem" className="relative flex h-full flex-1 items-end">
            <button
              type="button"
              aria-label={`${DAYS[i]}${NB}: ${formatFCFA(v)}`}
              onMouseEnter={() => setHover(i)}
              onMouseLeave={() => setHover(null)}
              onFocus={() => setHover(i)}
              onBlur={() => setHover(null)}
              className="group flex h-full w-full items-end justify-center rounded-md focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
            >
              <span
                className={cn("w-full max-w-10 rounded-t-[4px] bg-primary transition-opacity", hover !== null && hover !== i && "opacity-40", v === 0 && "bg-border")}
                style={{ height: v ? `${Math.max(4, (v / max) * 100)}%` : "2px" }}
              />
            </button>
            {hover === i && (
              <span className="pointer-events-none absolute bottom-full left-1/2 z-10 mb-2 -translate-x-1/2 rounded-lg bg-popover px-2.5 py-1.5 text-xs whitespace-nowrap text-popover-foreground shadow-pop">
                <span className="block text-muted-foreground">{DAYS[i]}</span>
                <span className="font-semibold tabular">{formatFCFA(v)}</span>
              </span>
            )}
          </div>
        ))}
      </div>
      <div className="flex gap-1.5 md:gap-3" aria-hidden>
        {DAYS.map((d, i) => (
          <span key={d} className="flex-1 text-center text-[11px] text-muted-foreground">
            <span className="md:hidden">{SHORT[i]}</span>
            <span className="hidden md:inline">{d}</span>
          </span>
        ))}
      </div>
    </div>
  )
}

/** Liste avec barres de longueur : une seule teinte, l'identité est portée par le libellé. */
function RankList({ rows, unit }: { rows: Array<{ label: string; value: number; detail: string }>; unit: (v: number) => string }) {
  const max = Math.max(...rows.map((r) => r.value), 1)
  return (
    <ol className="flex flex-col gap-3">
      {rows.map((r) => (
        <li key={r.label} className="flex flex-col gap-1.5">
          <div className="flex items-baseline justify-between gap-3 text-sm">
            <span className="truncate font-medium">{r.label}</span>
            <span className="shrink-0 tabular">{unit(r.value)}</span>
          </div>
          <div className="h-1.5 overflow-hidden rounded-full bg-muted" aria-hidden>
            <div className="h-full rounded-full bg-primary" style={{ width: `${(r.value / max) * 100}%` }} />
          </div>
          <span className="text-xs text-muted-foreground">{r.detail}</span>
        </li>
      ))}
    </ol>
  )
}

export function StatsPage() {
  const [period, setPeriod] = useState<"jour" | "semaine">("semaine")
  const [table, setTable] = useState(false)
  const inPeriod = orders.filter((o) => (period === "jour" ? o.today : true))
  const paidOrders = inPeriod.filter(paid)
  const sales = paidOrders.reduce((s, o) => s + o.total, 0)
  const visits = period === "jour" ? visitsWeek[6]! : visitsWeek.reduce((a, b) => a + b, 0)
  const perDay = DAYS.map((d) => orders.filter((o) => paid(o) && dayOf(o) === d).reduce((s, o) => s + o.total, 0))

  const productMap = new Map<string, { qty: number; revenue: number }>()
  inPeriod.filter(counted).forEach((o) =>
    o.lines.forEach((l) => {
      const cur = productMap.get(l.name) ?? { qty: 0, revenue: 0 }
      productMap.set(l.name, { qty: cur.qty + l.qty, revenue: cur.revenue + l.qty * l.price })
    }),
  )
  const top = [...productMap.entries()].sort((a, b) => b[1].qty - a[1].qty || b[1].revenue - a[1].revenue).slice(0, 5)
  const methods = (["Wave", "Carte Visa", "À la livraison"] as const).map((m) => {
    const os = inPeriod.filter((o) => counted(o) && o.method === m)
    return { label: m, value: os.length, detail: formatFCFA(os.reduce((s, o) => s + o.total, 0)) }
  })

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        title="Statistiques"
        actions={
          <ToggleGroup type="single" value={period} onValueChange={(v) => v && setPeriod(v as typeof period)} variant="outline" aria-label="Période">
            <ToggleGroupItem value="jour" className="px-3.5">Aujourd’hui</ToggleGroupItem>
            <ToggleGroupItem value="semaine" className="px-3.5">7 derniers jours</ToggleGroupItem>
          </ToggleGroup>
        }
      />

      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <MetricCard label="Ventes encaissées" value={formatFCFA(sales)} />
        <MetricCard label="Commandes" value={String(inPeriod.length)} />
        <MetricCard label="Panier moyen" value={paidOrders.length ? formatFCFA(Math.round(sales / paidOrders.length)) : "–"} />
        <MetricCard label="Visites" value={String(visits)} hint={`${((inPeriod.length / visits) * 100).toLocaleString("fr-FR", { maximumFractionDigits: 1 })}${NB}% commandent`} />
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Ventes encaissées par jour</CardTitle>
          <CardDescription>Les 7 derniers jours. Seuls les paiements réussis sont comptés.</CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col gap-3">
          {table ? (
            <table className="w-full text-sm">
              <caption className="sr-only">Ventes encaissées par jour</caption>
              <thead>
                <tr className="text-left text-muted-foreground">
                  <th scope="col" className="py-2 font-normal">Jour</th>
                  <th scope="col" className="py-2 text-right font-normal">Encaissé</th>
                </tr>
              </thead>
              <tbody>
                {DAYS.map((d, i) => (
                  <tr key={d} className="border-t border-border/70">
                    <td className="py-2">{d}</td>
                    <td className="py-2 text-right tabular">{formatFCFA(perDay[i]!)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            <SalesChart values={perDay} />
          )}
          <button
            type="button"
            onClick={() => setTable((t) => !t)}
            className="inline-flex min-h-11 items-center self-start text-sm font-medium text-primary-ink underline-offset-2 hover:underline md:min-h-8"
          >
            {table ? "Voir le graphique" : "Voir les chiffres en tableau"}
          </button>
        </CardContent>
      </Card>

      <div className="grid gap-5 md:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Produits les plus vendus</CardTitle>
            <CardDescription>Commandes annulées et remboursées exclues.</CardDescription>
          </CardHeader>
          <CardContent>
            {top.length ? (
              <RankList
                rows={top.map(([name, v]) => ({ label: name, value: v.qty, detail: formatFCFA(v.revenue) }))}
                unit={(v) => `${v} vendu${v > 1 ? "s" : ""}`}
              />
            ) : (
              <p className="text-sm text-muted-foreground">Aucune vente sur cette période.</p>
            )}
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle>Moyens de paiement</CardTitle>
            <CardDescription>Nombre de commandes et montant total.</CardDescription>
          </CardHeader>
          <CardContent>
            <RankList rows={methods} unit={(v) => `${v} commande${v > 1 ? "s" : ""}`} />
          </CardContent>
        </Card>
      </div>
      <p className="text-xs text-muted-foreground">
        Visites{NB}: exemple. Dans le vrai produit, elles sont mesurées par la boutique, sans outil publicitaire. Statistiques détaillées (provenance des visites, export) incluses dans l’offre Pro.
      </p>
    </div>
  )
}
