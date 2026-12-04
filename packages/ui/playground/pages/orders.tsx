import { useMemo, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowRight01Icon, Download04Icon, FilterHorizontalIcon, PlusSignIcon, Search01Icon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Card } from "../../src/components/ui/card"
import { Checkbox } from "../../src/components/ui/checkbox"
import { Input } from "../../src/components/ui/input"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "../../src/components/ui/table"
import { ToggleGroup, ToggleGroupItem } from "../../src/components/ui/toggle-group"
import { Label } from "../../src/components/ui/label"
import { Sheet, SheetClose, SheetContent, SheetDescription, SheetFooter, SheetHeader, SheetTitle, SheetTrigger } from "../../src/components/ui/sheet"
import { toast } from "sonner"
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "../../src/components/ui/empty"
import { OrderStatusBadge, PageHeader, PaymentStatusBadge, Price } from "../../src/components/commerce"
import { isToHandle, itemCount, orderRisk, orders, type ExampleOrder } from "../data"
import { RiskBadge } from "./risk"
import { ExampleNotice } from "./shared"
import { getCountry } from "../../src/lib/countries"

const views: Array<{ id: string; label: string; filter: (o: ExampleOrder) => boolean }> = [
  { id: "toutes", label: "Toutes", filter: () => true },
  { id: "a_traiter", label: "À traiter", filter: isToHandle },
  { id: "non_payees", label: "Non payées", filter: (o) => o.payment === "en_attente" || o.payment === "echoue" || o.payment === "a_la_livraison" },
  { id: "expediees", label: "Expédiées", filter: (o) => o.status === "expediee" },
  { id: "terminees", label: "Terminées", filter: (o) => ["livree", "annulee", "remboursee"].includes(o.status) },
]

const METHODS = ["Wave", "Carte Visa", "À la livraison"] as const

/** Export CSV réel des commandes affichées (séparateur « ; » pour Excel en français). */
function exportCsv(rows: ExampleOrder[]) {
  const head = ["Commande", "Date", "Client", "Téléphone", `Total (${getCountry().currencyLabel})`, "Moyen de paiement", "Ville"]
  const body = rows.map((o) => [o.id, o.date, o.customer, o.phone, String(o.total), o.method, o.city])
  const csv = [head, ...body].map((r) => r.map((c) => `"${c.replace(/"/g, '""')}"`).join(";")).join("\r\n")
  const url = URL.createObjectURL(new Blob(["\ufeff" + csv], { type: "text/csv;charset=utf-8" }))
  const a = document.createElement("a")
  a.href = url
  a.download = "commandes-exemple.csv"
  a.click()
  URL.revokeObjectURL(url)
  toast.success(`${rows.length} commande${rows.length > 1 ? "s" : ""} exportée${rows.length > 1 ? "s" : ""}`)
}

export function OrdersPage({ initialView = "toutes" }: { initialView?: string }) {
  const [view, setView] = useState(views.some((v) => v.id === initialView) ? initialView : "toutes")
  const [methods, setMethods] = useState<Set<string>>(new Set(METHODS))
  const [q, setQ] = useState("")
  const [selected, setSelected] = useState<Set<string>>(new Set())

  const rows = useMemo(() => {
    const f = views.find((v) => v.id === view)?.filter ?? (() => true)
    const term = q.trim().toLowerCase()
    return orders.filter(f).filter((o) => methods.has(o.method)).filter((o) => !term || o.id.includes(term) || o.customer.toLowerCase().includes(term) || o.phone.replace(/\s/g, "").includes(term.replace(/\s/g, "")))
  }, [view, q, methods])

  const allChecked = rows.length > 0 && rows.every((r) => selected.has(r.id))
  const toggleAll = () => setSelected(allChecked ? new Set() : new Set(rows.map((r) => r.id)))
  const toggle = (id: string) =>
    setSelected((s) => {
      const n = new Set(s)
      if (n.has(id)) n.delete(id)
      else n.add(id)
      return n
    })

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        title="Commandes"
        actions={
          <>
            <Button variant="outline" onClick={() => exportCsv(rows)} disabled={rows.length === 0}>
              <HugeiconsIcon icon={Download04Icon} strokeWidth={2} />
              Exporter
            </Button>
            <Button asChild>
              <a href="#/commandes/nouvelle">
                <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                Créer une commande
              </a>
            </Button>
          </>
        }
      />

      <Card className="gap-0 overflow-hidden py-0">
        <div className="flex flex-col gap-3 border-b border-border/70 px-3 pt-3 pb-3 md:flex-row md:items-center md:px-4">
          <ToggleGroup
            type="single"
            value={view}
            onValueChange={(v) => v && setView(v)}
            aria-label="Afficher les commandes"
            className="max-w-full justify-start gap-1 overflow-x-auto [scrollbar-width:none]"
          >
            {views.map((v) => (
              <ToggleGroupItem
                key={v.id}
                value={v.id}
                className="h-8 flex-none rounded-lg! px-3 text-[13px] text-foreground/75 data-[state=on]:bg-secondary data-[state=on]:font-semibold data-[state=on]:text-foreground"
              >
                {v.label}
              </ToggleGroupItem>
            ))}
          </ToggleGroup>
          <div className="flex items-center gap-2 md:ml-auto">
            <div className="relative flex-1 md:w-64 md:flex-none">
              <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={q}
                onChange={(e) => setQ(e.target.value)}
                placeholder="N°, client ou téléphone"
                aria-label="Rechercher une commande"
                className="pl-9"
                type="search"
              />
            </div>
            <Sheet>
              <SheetTrigger asChild>
                <Button variant="outline" size="icon" aria-label="Filtrer par moyen de paiement" className="relative size-11 md:size-9">
                  <HugeiconsIcon icon={FilterHorizontalIcon} strokeWidth={2} />
                  {methods.size < METHODS.length && <span className="absolute top-1.5 right-1.5 size-2 rounded-full bg-primary" aria-hidden />}
                </Button>
              </SheetTrigger>
              <SheetContent side="bottom" className="rounded-t-3xl pb-[env(safe-area-inset-bottom)] sm:mx-auto sm:max-w-md">
                <SheetHeader>
                  <SheetTitle>Moyen de paiement</SheetTitle>
                  <SheetDescription>Afficher les commandes payées avec :</SheetDescription>
                </SheetHeader>
                <div className="flex flex-col gap-1 px-4">
                  {METHODS.map((m) => (
                    <Label key={m} className="flex min-h-11 items-center gap-3 font-normal">
                      <Checkbox
                        checked={methods.has(m)}
                        onCheckedChange={(c) =>
                          setMethods((prev) => {
                            const n = new Set(prev)
                            if (c) n.add(m)
                            else n.delete(m)
                            return n
                          })
                        }
                      />
                      {m}
                    </Label>
                  ))}
                </div>
                <SheetFooter className="flex-row">
                  <Button variant="outline" className="flex-1" onClick={() => setMethods(new Set(METHODS))}>Tout afficher</Button>
                  <SheetClose asChild>
                    <Button className="flex-1">Voir {rows.length} commande{rows.length > 1 ? "s" : ""}</Button>
                  </SheetClose>
                </SheetFooter>
              </SheetContent>
            </Sheet>
          </div>
        </div>

        {selected.size > 0 && (
          <div className="flex items-center gap-3 border-b border-border/70 bg-info-soft/60 px-4 py-2 text-sm md:px-5" role="status">
            <span className="font-medium tabular">{selected.size} sélectionnée{selected.size > 1 ? "s" : ""}</span>
            <Button size="sm" variant="outline">Marquer comme expédiées</Button>
            <Button size="sm" variant="ghost" onClick={() => setSelected(new Set())}>Annuler</Button>
          </div>
        )}

        {rows.length === 0 ? (
          <Empty className="py-12">
            <EmptyHeader>
              <EmptyMedia variant="icon"><HugeiconsIcon icon={Search01Icon} strokeWidth={2} /></EmptyMedia>
              <EmptyTitle>Aucune commande trouvée</EmptyTitle>
              <EmptyDescription>Vérifiez le numéro, essayez avec le téléphone du client ou retirez les filtres.</EmptyDescription>
            </EmptyHeader>
            <Button
              variant="outline"
              onClick={() => {
                setQ("")
                setView("toutes")
                setMethods(new Set(METHODS))
              }}
            >
              Tout afficher
            </Button>
          </Empty>
        ) : (
          <>
            {/* Mobile : liste */}
            <ul className="md:hidden" aria-label="Commandes">
              {rows.map((o) => (
                <li key={o.id} className="border-b border-border/70 last:border-0">
                  <a href={`#/commandes/${o.id}`} className="flex gap-3 px-4 py-3.5 active:bg-muted/60">
                    <span className="flex min-w-0 flex-1 flex-col gap-1.5">
                      <span className="flex items-baseline justify-between gap-3">
                        <span className="text-[15px] font-semibold tabular">n° {o.id}</span>
                        <Price amount={o.total} className="text-[15px]" />
                      </span>
                      <span className="truncate text-[13px] text-muted-foreground">{o.customer} · {o.date}</span>
                      <span className="flex flex-wrap gap-1.5">
                        <PaymentStatusBadge status={o.payment} />
                        <OrderStatusBadge status={o.status} />
                        {isToHandle(o) && orderRisk(o).level !== "faible" && <RiskBadge level={orderRisk(o).level} />}
                      </span>
                    </span>
                    <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="mt-1 size-4 text-muted-foreground/70" />
                  </a>
                </li>
              ))}
            </ul>

            {/* Bureau : tableau */}
            <Table className="hidden md:table">
              <TableHeader>
                <TableRow className="hover:bg-transparent">
                  <TableHead className="w-10">
                    <Checkbox checked={allChecked} onCheckedChange={toggleAll} aria-label="Tout sélectionner" />
                  </TableHead>
                  <TableHead>Commande</TableHead>
                  <TableHead>Date</TableHead>
                  <TableHead>Client</TableHead>
                  <TableHead className="text-right">Total</TableHead>
                  <TableHead>Paiement</TableHead>
                  <TableHead>Statut</TableHead>
                  <TableHead>Articles</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((o) => (
                  <TableRow key={o.id} data-state={selected.has(o.id) ? "selected" : undefined} className="relative cursor-pointer">
                    <TableCell className="relative z-10">
                      <Checkbox checked={selected.has(o.id)} onCheckedChange={() => toggle(o.id)} aria-label={`Sélectionner la commande ${o.id}`} />
                    </TableCell>
                    <TableCell className="font-semibold tabular">
                      <a href={`#/commandes/${o.id}`} className="after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-ring focus-visible:after:ring-inset">
                        n° {o.id}
                      </a>
                    </TableCell>
                    <TableCell className="text-muted-foreground">{o.date}</TableCell>
                    <TableCell>
                      <span className="flex flex-wrap items-center gap-2">
                        {o.customer}
                        {isToHandle(o) && orderRisk(o).level !== "faible" && <RiskBadge level={orderRisk(o).level} />}
                      </span>
                    </TableCell>
                    <TableCell className="text-right"><Price amount={o.total} /></TableCell>
                    <TableCell><PaymentStatusBadge status={o.payment} /></TableCell>
                    <TableCell><OrderStatusBadge status={o.status} /></TableCell>
                    <TableCell className="text-muted-foreground tabular">{itemCount(o)} article{itemCount(o) > 1 ? "s" : ""}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </>
        )}
      </Card>
      <p className="text-center text-xs text-muted-foreground tabular">{rows.length} commande{rows.length > 1 ? "s" : ""}</p>
    </div>
  )
}
