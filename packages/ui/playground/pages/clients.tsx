import { useMemo, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { ArrowRight01Icon, CallIcon, Search01Icon, UserGroupIcon, WhatsappIcon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Card } from "../../src/components/ui/card"
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "../../src/components/ui/sheet"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "../../src/components/ui/table"
import { OrderStatusBadge, PageHeader, Price } from "../../src/components/commerce"
import { formatFCFA } from "../../src/lib/utils"
import { customers, type ExampleCustomer } from "../data"
import { ExampleNotice } from "./shared"
import { intlPhone, telHref, waHref } from "../../src/lib/countries"

const NB = " "
const initials = (n: string) => n.split(/\s+/).map((w) => w[0]).join("").slice(0, 2).toUpperCase()

/** Clients : liste et historique d'achat (A.5.1). Un client = un numéro de téléphone. */
export function ClientsPage() {
  const [q, setQ] = useState("")
  const [open, setOpen] = useState<ExampleCustomer | null>(null)
  const list = useMemo(() => {
    const t = q.trim().toLowerCase().replace(/\s+/g, "")
    return customers
      .filter((c) => !t || c.name.toLowerCase().replace(/\s+/g, "").includes(t) || c.phone.replace(/\s+/g, "").includes(t))
      .sort((a, b) => b.spent - a.spent)
  }, [q])
  const repeat = customers.filter((c) => c.orders.length > 1).length

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Clients" />

      <div className="grid grid-cols-2 gap-3 md:grid-cols-3">
        <Card className="gap-1 px-5 py-4">
          <span className="text-sm text-muted-foreground">Clients</span>
          <span className="text-2xl font-semibold tabular">{customers.length}</span>
        </Card>
        <Card className="gap-1 px-5 py-4">
          <span className="text-sm text-muted-foreground">Clients revenus</span>
          <span className="text-2xl font-semibold tabular">{repeat}</span>
        </Card>
        <Card className="col-span-2 gap-1 px-5 py-4 md:col-span-1">
          <span className="text-sm text-muted-foreground">Encaissé, tous clients</span>
          <span className="text-2xl font-semibold tabular">{formatFCFA(customers.reduce((s, c) => s + c.spent, 0))}</span>
        </Card>
      </div>

      <div className="relative max-w-sm">
        <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
        <input
          type="search"
          value={q}
          onChange={(e) => setQ(e.target.value)}
          placeholder="Nom ou téléphone"
          aria-label="Rechercher un client"
          className="h-11 w-full rounded-lg border border-input bg-card pr-3 pl-9 text-base outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 md:h-9 md:text-sm"
        />
      </div>

      <Card className="gap-0 overflow-hidden py-0">
        {list.length === 0 ? (
          <div className="flex flex-col items-center gap-2 px-6 py-12 text-center">
            <HugeiconsIcon icon={UserGroupIcon} strokeWidth={1.6} className="size-8 text-muted-foreground" />
            <p className="font-medium">Aucun client ne correspond</p>
          </div>
        ) : (
          <>
            <ul className="md:hidden" aria-label="Clients">
              {list.map((c) => (
                <li key={c.phone} className="border-b border-border/70 last:border-0">
                  <button type="button" onClick={() => setOpen(c)} className="flex w-full items-center gap-3 px-4 py-3 text-left active:bg-muted/60">
                    <span aria-hidden className="grid size-10 shrink-0 place-items-center rounded-full bg-secondary text-sm font-semibold">{initials(c.name)}</span>
                    <span className="flex min-w-0 flex-1 flex-col">
                      <span className="truncate font-medium">{c.name}</span>
                      <span className="text-[13px] text-muted-foreground tabular">{c.orders.length} commande{c.orders.length > 1 ? "s" : ""}, {c.city}</span>
                    </span>
                    <Price amount={c.spent} className="text-[15px]" />
                    <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 text-muted-foreground/70" />
                  </button>
                </li>
              ))}
            </ul>
            <Table className="hidden md:table">
              <TableHeader>
                <TableRow className="hover:bg-transparent">
                  <TableHead>Client</TableHead>
                  <TableHead>Téléphone</TableHead>
                  <TableHead>Commune</TableHead>
                  <TableHead className="text-right">Commandes</TableHead>
                  <TableHead className="text-right">Encaissé</TableHead>
                  <TableHead>Dernière commande</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {list.map((c) => (
                  <TableRow key={c.phone} className="relative">
                    <TableCell>
                      <button
                        type="button"
                        onClick={() => setOpen(c)}
                        className="flex items-center gap-3 font-medium after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-ring focus-visible:after:ring-inset"
                      >
                        <span aria-hidden className="grid size-8 place-items-center rounded-full bg-secondary text-xs font-semibold">{initials(c.name)}</span>
                        {c.name}
                      </button>
                    </TableCell>
                    <TableCell className="tabular">{c.phone}</TableCell>
                    <TableCell>{c.city}</TableCell>
                    <TableCell className="text-right tabular">{c.orders.length}</TableCell>
                    <TableCell className="text-right"><Price amount={c.spent} /></TableCell>
                    <TableCell className="text-muted-foreground">{c.lastDate}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </>
        )}
      </Card>
      <p className="text-center text-xs text-muted-foreground">«{NB}Encaissé{NB}» ne compte que les paiements réussis.</p>

      <Sheet open={!!open} onOpenChange={(o) => !o && setOpen(null)}>
        <SheetContent side="right" className="w-full gap-0 sm:max-w-md">
          {open && (
            <>
              <SheetHeader className="gap-3 border-b border-border/70 p-5 pr-12">
                <div className="flex items-center gap-3">
                  <span aria-hidden className="grid size-12 place-items-center rounded-full bg-secondary font-semibold">{initials(open.name)}</span>
                  <div className="flex flex-col">
                    <SheetTitle className="text-lg">{open.name}</SheetTitle>
                    <SheetDescription className="tabular">{intlPhone(open.phone)}, {open.city}</SheetDescription>
                  </div>
                </div>
                <div className="flex gap-2">
                  <Button asChild variant="outline" className="flex-1">
                    <a href={telHref(open.phone)}>
                      <HugeiconsIcon icon={CallIcon} strokeWidth={2} />
                      Appeler
                    </a>
                  </Button>
                  <Button asChild variant="outline" className="flex-1">
                    <a href={waHref(open.phone)} target="_blank" rel="noreferrer">
                      <HugeiconsIcon icon={WhatsappIcon} strokeWidth={2} />
                      WhatsApp
                    </a>
                  </Button>
                </div>
              </SheetHeader>
              <div className="flex flex-col gap-4 overflow-y-auto p-5">
                <dl className="grid grid-cols-2 gap-3">
                  <div className="rounded-xl bg-muted/60 p-3">
                    <dt className="text-xs text-muted-foreground">Commandes</dt>
                    <dd className="text-lg font-semibold tabular">{open.orders.length}</dd>
                  </div>
                  <div className="rounded-xl bg-muted/60 p-3">
                    <dt className="text-xs text-muted-foreground">Encaissé</dt>
                    <dd className="text-lg font-semibold tabular">{formatFCFA(open.spent)}</dd>
                  </div>
                </dl>
                <h3 className="text-sm font-semibold">Historique d’achat</h3>
                <ul className="flex flex-col gap-2">
                  {open.orders.map((o) => (
                    <li key={o.id}>
                      <a href={`#/commandes/${o.id}`} className="flex flex-col gap-1.5 rounded-xl border border-border/70 p-3 hover:bg-accent/50 focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
                        <span className="flex items-center justify-between gap-2">
                          <span className="font-medium tabular">n°{NB}{o.id}</span>
                          <OrderStatusBadge status={o.status} />
                        </span>
                        <span className="text-sm text-muted-foreground">{o.lines.map((l) => `${l.qty} × ${l.name}`).join(", ")}</span>
                        <span className="flex justify-between text-sm">
                          <span className="text-muted-foreground">{o.date}</span>
                          <span className="font-medium tabular">{formatFCFA(o.total)}</span>
                        </span>
                      </a>
                    </li>
                  ))}
                </ul>
              </div>
            </>
          )}
        </SheetContent>
      </Sheet>
    </div>
  )
}
