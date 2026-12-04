import { useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Alert02Icon, ArrowRight01Icon, CheckmarkCircle02Icon, RefreshIcon, Search01Icon, UserAdd01Icon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "../../src/components/ui/table"
import { Textarea } from "../../src/components/ui/textarea"
import { ToggleGroup, ToggleGroupItem } from "../../src/components/ui/toggle-group"
import { MetricCard, OrderStatusBadge, PageHeader, PaymentStatusBadge } from "../../src/components/commerce"
import { cn, formatFCFA, parseAmount } from "../../src/lib/utils"
import { orders } from "../data"
import { ExampleNotice } from "../pages/shared"
import { bannedCategories, logAction, setAdmin, STATUS_LABEL, useAdmin, type AdminShop, type ShopStatus } from "./data"
import { intlPhone } from "../../src/lib/countries"
import { KycBadge } from "../pages/security"
import { RiskSignals, ShopReportsCard, useShopKyc } from "./trust"

const NB = " "
export type Role = "admin" | "support"
const base = (role: Role) => (role === "admin" ? "#/admin" : "#/support")
const group = new Intl.NumberFormat("fr-FR")

/* ------------------------------ Pièces communes ------------------------------ */

const STATUS_TONE: Record<ShopStatus, "success" | "info" | "neutral" | "danger" | "warning"> = {
  active: "success",
  essai: "info",
  pause: "neutral",
  suspendue: "danger",
  a_valider: "warning",
}
export function ShopStatusBadge({ status }: { status: ShopStatus }) {
  return <Badge variant={STATUS_TONE[status]}>{STATUS_LABEL[status]}</Badge>
}

/** Action sensible : confirmation et motif obligatoire, inscrits au journal (§5). */
function ReasonDialog({
  open,
  onOpenChange,
  title,
  description,
  action,
  destructive,
  onConfirm,
  children,
}: {
  open: boolean
  onOpenChange: (o: boolean) => void
  title: string
  description: string
  action: string
  destructive?: boolean
  onConfirm: (reason: string) => void
  children?: ReactNode
}) {
  const [reason, setReason] = useState("")
  const [tried, setTried] = useState(false)
  const error = reason.trim().length < 10 ? "Expliquez le motif en une phrase (10 caractères au moins). Il est inscrit au journal." : null
  return (
    <Dialog
      open={open}
      onOpenChange={(o) => {
        onOpenChange(o)
        if (!o) {
          setReason("")
          setTried(false)
        }
      }}
    >
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>
        <form
          id="reason-form"
          noValidate
          className="flex flex-col gap-4"
          onSubmit={(e) => {
            e.preventDefault()
            setTried(true)
            if (error) return
            onConfirm(reason.trim())
            onOpenChange(false)
            setReason("")
            setTried(false)
          }}
        >
          {children}
          <Field data-invalid={(tried && !!error) || undefined}>
            <FieldLabel htmlFor="reason">Motif</FieldLabel>
            <Textarea id="reason" rows={3} value={reason} onChange={(e) => setReason(e.target.value)} aria-invalid={(tried && !!error) || undefined} />
            {tried && error ? <FieldError>{error}</FieldError> : <FieldDescription>Visible par l’équipe dans le journal.</FieldDescription>}
          </Field>
        </form>
        <DialogFooter>
          <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
          <Button type="submit" form="reason-form" variant={destructive ? "destructive" : "default"}>{action}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

function ReadOnlyNote() {
  return <p className="text-sm text-muted-foreground">Lecture seule{NB}: le support ne fait aucune modification ni action financière.</p>
}

/* -------------------------------- Tableau de bord -------------------------------- */

export function AdminDashboard() {
  const a = useAdmin()
  const active = a.shops.filter((s) => s.status === "active")
  const volume = a.shops.reduce((s, x) => s + x.volume30, 0)
  const ordersCount = a.shops.reduce((s, x) => s + x.orders30, 0)
  const gaps = a.recon.filter((r) => !r.ok).length
  const openReports = a.reports.filter((r) => r.status === "ouvert").length
  const toValidate = a.shops.filter((s) => s.status === "a_valider").length
  const kycOf = useShopKyc()
  const kycPending = a.shops.filter((s) => kycOf(s) === "examen").length
  const shopReports = a.shopReports.filter((r) => r.status === "ouvert").length
  const todo = [
    { n: kycPending, label: `vérification${kycPending > 1 ? "s" : ""} d’identité`, href: "#/admin/verifications" },
    { n: shopReports, label: `boutique${shopReports > 1 ? "s" : ""} signalée${shopReports > 1 ? "s" : ""} par des clients`, href: "#/admin/moderation" },
    { n: toValidate, label: `boutique${toValidate > 1 ? "s" : ""} à valider`, href: "#/admin/boutiques?statut=a_valider" },
    { n: openReports, label: `signalement${openReports > 1 ? "s" : ""} à examiner`, href: "#/admin/moderation" },
    { n: gaps, label: `écart${gaps > 1 ? "s" : ""} de paiement à vérifier`, href: "#/admin/paiements" },
  ]
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        title="Tableau de bord"
        subtitle={`${todo.reduce((n, t) => n + t.n, 0)} éléments à traiter. ${active.length} boutiques actives sur ${a.shops.length}.`}
      />
      <div className="grid grid-cols-1 gap-3 min-[380px]:grid-cols-2 lg:grid-cols-4">
        <MetricCard label="Boutiques actives" value={String(active.length)} hint={`${a.shops.filter((s) => s.status === "essai").length} en essai`} />
        <MetricCard label="Volume d’affaires, 30 jours" value={formatFCFA(volume)} hint="Payé sur les comptes des commerçants" />
        <MetricCard label="Commandes, 30 jours" value={group.format(ordersCount)} />
        <MetricCard label="Taux de conversion moyen" value={`1,9${NB}%`} hint="Visites qui commandent (exemple)" />
      </div>
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        <Card className="gap-0 pb-0">
          <CardHeader className="pb-3"><CardTitle>À traiter</CardTitle></CardHeader>
          <ul className="border-t border-border/70">
            {todo.map((t) => (
              <li key={t.label}>
                <a href={t.href} className="flex items-center gap-3 border-b border-border/70 px-6 py-3.5 hover:bg-accent/40 focus-visible:bg-accent/40 focus-visible:outline-none">
                  <span className={cn("grid size-8 place-items-center rounded-full text-sm font-semibold tabular", t.n ? "bg-warning-soft text-warning" : "bg-muted text-muted-foreground")}>{t.n}</span>
                  <span className="flex-1 text-sm">{t.label}</span>
                  <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 text-muted-foreground" />
                </a>
              </li>
            ))}
          </ul>
        </Card>
        <Card className="gap-0 pb-0">
          <CardHeader className="pb-3">
            <CardTitle>Incidents</CardTitle>
            <CardDescription>État des prestataires, vu par Butiki.</CardDescription>
          </CardHeader>
          <ul className="border-t border-border/70 text-sm">
            <li className="flex items-center gap-3 border-b border-border/70 px-6 py-3.5">
              <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-5 text-success" />
              <span className="flex-1">Wave{NB}: répond normalement</span>
              <span className="text-xs text-muted-foreground">il y a 1 min</span>
            </li>
            <li className="flex items-center gap-3 border-b border-border/70 px-6 py-3.5">
              <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-5 text-success" />
              <span className="flex-1">Paiement par carte{NB}: répond normalement</span>
              <span className="text-xs text-muted-foreground">il y a 1 min</span>
            </li>
            <li className="flex items-center gap-3 px-6 py-3.5">
              <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-5 text-warning" />
              <span className="flex-1">SMS{NB}: délais d’envoi plus longs (exemple)</span>
              <span className="text-xs text-muted-foreground">depuis 14:20</span>
            </li>
          </ul>
        </Card>
      </div>
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        <Card>
          <CardHeader>
            <CardTitle>Volume d’affaires par boutique, 30 jours</CardTitle>
            <CardDescription>Payé directement sur les comptes des commerçants.</CardDescription>
          </CardHeader>
          <CardContent>
            <ol className="flex flex-col gap-3.5">
              {[...a.shops].sort((x, y) => y.volume30 - x.volume30).slice(0, 5).map((s) => (
                <li key={s.id} className="flex flex-col gap-1.5">
                  <div className="flex items-baseline justify-between gap-3 text-sm">
                    <a href={`#/admin/boutiques/${s.id}`} className="inline-flex min-h-6 items-center truncate font-medium underline-offset-2 hover:underline">{s.name}</a>
                    <span className="shrink-0 tabular">{formatFCFA(s.volume30)}</span>
                  </div>
                  <div className="h-1.5 overflow-hidden rounded-full bg-muted" aria-hidden>
                    <div className="h-full rounded-full bg-primary" style={{ width: `${(s.volume30 / Math.max(...a.shops.map((x) => x.volume30), 1)) * 100}%` }} />
                  </div>
                </li>
              ))}
            </ol>
          </CardContent>
        </Card>
        <Card className="gap-0 pb-0">
          <CardHeader className="pb-3">
            <CardTitle>Boutiques par statut</CardTitle>
          </CardHeader>
          <ul className="border-t border-border/70">
            {(["active", "essai", "a_valider", "pause", "suspendue"] as const).map((st) => {
              const n = a.shops.filter((s) => s.status === st).length
              return (
                <li key={st}>
                  <a href={`#/admin/boutiques?statut=${st}`} className="flex items-center gap-3 border-b border-border/70 px-6 py-3 text-sm hover:bg-accent/40 focus-visible:bg-accent/40 focus-visible:outline-none">
                    <ShopStatusBadge status={st} />
                    <span className="ml-auto font-semibold tabular">{n}</span>
                    <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 text-muted-foreground" />
                  </a>
                </li>
              )
            })}
          </ul>
        </Card>
      </div>
    </div>
  )
}

/* ---------------------------------- Boutiques ---------------------------------- */

export function ShopsPage({ role, initial }: { role: Role; initial: string | null }) {
  const a = useAdmin()
  const [status, setStatus] = useState<ShopStatus | "toutes">((initial as ShopStatus) in STATUS_LABEL ? (initial as ShopStatus) : "toutes")
  const [q, setQ] = useState("")
  const t = q.trim().toLowerCase().replace(/\s+/g, "")
  const list = a.shops.filter(
    (s) => (status === "toutes" || s.status === status) && (!t || `${s.name}${s.owner}${s.phone}`.toLowerCase().replace(/\s+/g, "").includes(t)),
  )
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Boutiques" />
      <div className="-mx-4 overflow-x-auto px-4 [scrollbar-width:none] md:mx-0 md:px-0 [&::-webkit-scrollbar]:hidden">
        <ToggleGroup type="single" value={status} onValueChange={(v) => v && setStatus(v as typeof status)} variant="outline" aria-label="Filtrer par statut" className="w-max">
          {(["toutes", "active", "essai", "a_valider", "pause", "suspendue"] as const).map((s) => (
            <ToggleGroupItem key={s} value={s} className="px-3.5 whitespace-nowrap">
              {s === "toutes" ? "Toutes" : STATUS_LABEL[s]}
              <span className="font-normal tabular">{s === "toutes" ? a.shops.length : a.shops.filter((x) => x.status === s).length}</span>
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
      </div>
      <SearchInput value={q} onChange={setQ} label="Nom, commerçant ou téléphone" />
      <Card className="gap-0 overflow-hidden py-0">
        <Table>
          <TableHeader>
            <TableRow className="hover:bg-transparent">
              <TableHead>Boutique</TableHead>
              <TableHead>Statut</TableHead>
              <TableHead className="hidden md:table-cell">Offre</TableHead>
              <TableHead className="hidden text-right md:table-cell">Commandes, 30 j</TableHead>
              <TableHead className="hidden text-right lg:table-cell">Volume, 30 j</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.map((s) => (
              <TableRow key={s.id} className="relative">
                <TableCell>
                  <a href={`${base(role)}/boutiques/${s.id}`} className="flex flex-col after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-ring focus-visible:after:ring-inset">
                    <span className="flex flex-wrap items-center gap-2 font-medium">
                      {s.name}
                      {role === "admin" && s.risks.length > 0 && s.status !== "suspendue" && <Badge variant="danger">{s.risks.length} signal{s.risks.length > 1 ? "aux" : ""} de risque</Badge>}
                    </span>
                    <span className="text-xs text-muted-foreground">{s.owner}, {s.city}</span>
                  </a>
                </TableCell>
                <TableCell><ShopStatusBadge status={s.status} /></TableCell>
                <TableCell className="hidden md:table-cell">{s.plan ?? "–"}</TableCell>
                <TableCell className="hidden text-right tabular md:table-cell">{s.orders30}</TableCell>
                <TableCell className="hidden text-right tabular lg:table-cell">{formatFCFA(s.volume30)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        {list.length === 0 && <p className="px-6 py-10 text-center text-sm text-muted-foreground">Aucune boutique ne correspond.</p>}
      </Card>
    </div>
  )
}

function SearchInput({ value, onChange, label }: { value: string; onChange: (v: string) => void; label: string }) {
  return (
    <div className="relative max-w-md">
      <HugeiconsIcon icon={Search01Icon} strokeWidth={2} className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
      <input
        type="search"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={label}
        aria-label={label}
        className="h-11 w-full rounded-lg border border-input bg-card pr-3 pl-9 text-base outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 md:h-9 md:text-sm"
      />
    </div>
  )
}

export function ShopDetailPage({ id, role }: { id: string; role: Role }) {
  const a = useAdmin()
  const kycOf = useShopKyc()
  const shop = a.shops.find((s) => s.id === id)
  const [dialog, setDialog] = useState<"suspendre" | "reactiver" | "valider" | null>(null)
  if (!shop) return <p className="py-16 text-center text-muted-foreground">Cette boutique n’existe pas.</p>
  const update = (patch: Partial<AdminShop>) => setAdmin({ shops: a.shops.map((s) => (s.id === shop.id ? { ...s, ...patch } : s)) })
  const shopOrders = shop.id === "b1" ? orders : []
  const log = a.log.filter((l) => l.target === shop.name)

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        back={{ href: `${base(role)}/boutiques`, label: "Retour aux boutiques" }}
        title={shop.name}
        meta={<ShopStatusBadge status={shop.status} />}
        actions={
          role === "admin" && (
            <>
              {shop.status === "a_valider" && <Button onClick={() => setDialog("valider")}>Valider</Button>}
              {shop.status === "suspendue" ? (
                <Button variant="outline" onClick={() => setDialog("reactiver")}>Réactiver</Button>
              ) : (
                <Button variant="destructive" onClick={() => setDialog("suspendre")}>Suspendre</Button>
              )}
            </>
          )
        }
      />
      {role === "support" && <ReadOnlyNote />}
      {shop.status === "suspendue" && shop.suspendReason && (
        <p role="note" className="flex items-start gap-2 rounded-xl bg-danger-soft px-4 py-3 text-sm text-danger">
          <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0" />
          Suspendue{NB}: {shop.suspendReason}
        </p>
      )}

      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="flex min-w-0 flex-col gap-5">
          <div className="grid grid-cols-1 gap-3 min-[380px]:grid-cols-2 md:grid-cols-3">
            <MetricCard label="Commandes, 30 j" value={String(shop.orders30)} />
            <MetricCard label="Volume, 30 j" value={formatFCFA(shop.volume30)} />
            <MetricCard label="Produits" value={String(shop.products)} className="min-[380px]:col-span-2 md:col-span-1" />
          </div>
          {role === "admin" && <RiskSignals shop={shop} />}
          <Card className="gap-0 pb-0">
            <CardHeader className="pb-3">
              <CardTitle>Dernières commandes</CardTitle>
              <CardDescription>Pour aider le commerçant ou son client. Les données de paiement sensibles ne sont jamais affichées.</CardDescription>
            </CardHeader>
            {shopOrders.length ? (
              <ul className="border-t border-border/70">
                {shopOrders.slice(0, 6).map((o) => (
                  <li key={o.id} className="flex flex-wrap items-center gap-x-3 gap-y-1 border-b border-border/70 px-6 py-3 text-sm last:border-0">
                    <span className="w-16 font-medium tabular">n°{NB}{o.id}</span>
                    <span className="min-w-0 flex-1 truncate text-muted-foreground">{o.customer}, {o.date}</span>
                    <PaymentStatusBadge status={o.payment} />
                    <OrderStatusBadge status={o.status} />
                    <span className="w-24 text-right tabular">{formatFCFA(o.total)}</span>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="border-t border-border/70 px-6 py-6 text-sm text-muted-foreground">Pas de détail de commande dans l’exemple pour cette boutique.</p>
            )}
          </Card>
          <Card className="gap-0 pb-0">
            <CardHeader className="pb-3"><CardTitle>Journal de la boutique</CardTitle></CardHeader>
            {log.length ? (
              <ul className="border-t border-border/70">
                {log.map((l, i) => (
                  <li key={i} className="border-b border-border/70 px-6 py-3 text-sm last:border-0">
                    <p><span className="font-medium">{l.who}</span> {l.what}</p>
                    {l.reason && <p className="text-muted-foreground">Motif{NB}: {l.reason}</p>}
                    <p className="text-xs text-muted-foreground">{l.when}</p>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="border-t border-border/70 px-6 py-6 text-sm text-muted-foreground">Aucune action de l’équipe sur cette boutique.</p>
            )}
          </Card>
        </div>
        <Card className="h-fit">
          <CardHeader><CardTitle>Informations</CardTitle></CardHeader>
          <CardContent>
            <dl className="flex flex-col gap-3 text-sm">
              {([
                ["Commerçant", shop.owner],
                ["Téléphone", intlPhone(shop.phone)],
                ["Ville", shop.city],
                ["Catégorie", shop.category],
                ["Offre", shop.plan ?? "Aucune (essai ou pause)"],
                ["Créée le", shop.created],
                ["Identité", <KycBadge key="k" state={kycOf(shop)} />],
                ["Wave", shop.wave ? "Compte connecté" : "Non connecté"],
                ["Carte", shop.card ? "Compte connecté" : "Non connecté"],
              ] as Array<[string, ReactNode]>).map(([k, v]) => (
                <div key={String(k)} className="flex justify-between gap-3">
                  <dt className="text-muted-foreground">{k}</dt>
                  <dd className="text-right tabular">{v}</dd>
                </div>
              ))}
            </dl>
            <p className="mt-4 text-xs text-muted-foreground">Les clés API des commerçants sont chiffrées et ne sont jamais affichées, même à l’équipe.</p>
          </CardContent>
        </Card>
      </div>

      <ReasonDialog
        open={dialog === "suspendre"}
        onOpenChange={(o) => !o && setDialog(null)}
        title={`Suspendre ${shop.name}\u202f?`}
        description={"La boutique affiche «\u00a0Boutique indisponible\u00a0» et ne prend plus de commandes. Le commerçant est prévenu par SMS avec le motif. Rien n’est supprimé."}
        action="Suspendre la boutique"
        destructive
        onConfirm={(reason) => {
          update({ status: "suspendue", suspendReason: reason })
          logAction("a suspendu la boutique", shop.name, reason)
          toast(`${shop.name} suspendue`, { description: "Le commerçant a été prévenu par SMS." })
        }}
      />
      <ReasonDialog
        open={dialog === "reactiver"}
        onOpenChange={(o) => !o && setDialog(null)}
        title={`Réactiver ${shop.name}\u202f?`}
        description="La boutique reprend les commandes immédiatement."
        action="Réactiver"
        onConfirm={(reason) => {
          update({ status: shop.plan ? "active" : "pause", suspendReason: undefined })
          logAction("a réactivé la boutique", shop.name, reason)
          toast.success(`${shop.name} réactivée`)
        }}
      />
      <ReasonDialog
        open={dialog === "valider"}
        onOpenChange={(o) => !o && setDialog(null)}
        title={`Valider ${shop.name}\u202f?`}
        description="La boutique passe en essai et le commerçant peut la préparer."
        action="Valider"
        onConfirm={(reason) => {
          update({ status: "essai" })
          logAction("a validé la boutique", shop.name, reason)
          toast.success(`${shop.name} validée`)
        }}
      />
    </div>
  )
}

/* ---------------------------------- Modération ---------------------------------- */

export function ModerationPage() {
  const a = useAdmin()
  const [act, setAct] = useState<{ id: string; kind: "retirer" | "rejeter" } | null>(null)
  const current = act ? a.reports.find((r) => r.id === act.id) : null
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Modération" />
      <ShopReportsCard />
      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3">
          <CardTitle>Produits signalés</CardTitle>
          <CardDescription>Par les clients ou par la détection automatique des mots interdits.</CardDescription>
        </CardHeader>
        <ul className="border-t border-border/70">
          {a.reports.map((r) => {
            const shop = a.shops.find((s) => s.id === r.shopId)!
            return (
              <li key={r.id} className="flex flex-col gap-3 border-b border-border/70 px-6 py-4 last:border-0 md:flex-row md:items-center">
                <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                  <span className="flex flex-wrap items-center gap-2">
                    <span className="font-medium">{r.product}</span>
                    {r.status === "ouvert" ? <Badge variant="warning">À examiner</Badge> : r.status === "retire" ? <Badge variant="neutral">Produit retiré</Badge> : <Badge variant="neutral">Rejeté</Badge>}
                  </span>
                  <span className="text-sm">{r.reason}</span>
                  <span className="text-xs text-muted-foreground">
                    <a href={`#/admin/boutiques/${shop.id}`} className="underline-offset-2 hover:underline">{shop.name}</a>, {r.by}, {r.date}
                  </span>
                </div>
                {r.status === "ouvert" && (
                  <div className="flex gap-2">
                    <Button variant="outline" onClick={() => setAct({ id: r.id, kind: "rejeter" })}>Rejeter</Button>
                    <Button variant="destructive" onClick={() => setAct({ id: r.id, kind: "retirer" })}>Retirer le produit</Button>
                  </div>
                )}
              </li>
            )
          })}
        </ul>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>Produits interdits</CardTitle>
          <CardDescription>Liste affichée aux commerçants à l’inscription. À valider avec un juriste.</CardDescription>
        </CardHeader>
        <CardContent>
          <ul className="grid gap-2 text-sm md:grid-cols-2">
            {bannedCategories.map((c) => (
              <li key={c} className="rounded-lg bg-muted/60 px-3 py-2">{c}</li>
            ))}
          </ul>
        </CardContent>
      </Card>
      {current && (
        <ReasonDialog
          open
          onOpenChange={(o) => !o && setAct(null)}
          title={act!.kind === "retirer" ? "Retirer le produit de la boutique\u202f?" : "Rejeter le signalement\u202f?"}
          description={act!.kind === "retirer" ? "Le produit passe en brouillon et le commerçant est prévenu avec le motif." : "Le produit reste en vente. Le signalement est classé."}
          action={act!.kind === "retirer" ? "Retirer le produit" : "Rejeter"}
          destructive={act!.kind === "retirer"}
          onConfirm={(reason) => {
            setAdmin({ reports: a.reports.map((r) => (r.id === current.id ? { ...r, status: act!.kind === "retirer" ? "retire" : "rejete" } : r)) })
            logAction(act!.kind === "retirer" ? "a retiré le produit" : "a rejeté le signalement", current.product, reason)
            toast.success(act!.kind === "retirer" ? "Produit retiré" : "Signalement rejeté")
          }}
        />
      )}
    </div>
  )
}

/* ---------------------------------- Paiements ---------------------------------- */

export function AdminPaymentsPage({ role }: { role: Role }) {
  const a = useAdmin()
  const [onlyGaps, setOnlyGaps] = useState<"tous" | "ecarts">("tous")
  const list = a.recon.filter((r) => onlyGaps === "tous" || !r.ok)
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Paiements" />
      <p className="max-w-2xl text-sm text-muted-foreground">
        L’argent va directement sur les comptes des commerçants. Butiki ne détient aucun fonds et ne fait aucun reversement. Ce rapprochement vérifie seulement que le statut des commandes correspond au relevé de Wave ou du prestataire carte.
      </p>
      <ToggleGroup type="single" value={onlyGaps} onValueChange={(v) => v && setOnlyGaps(v as typeof onlyGaps)} variant="outline" aria-label="Filtrer" className="w-max">
        <ToggleGroupItem value="tous" className="px-3.5">Tous</ToggleGroupItem>
        <ToggleGroupItem value="ecarts" className="px-3.5">Écarts <span className="font-normal tabular">{a.recon.filter((r) => !r.ok).length}</span></ToggleGroupItem>
      </ToggleGroup>
      <Card className="gap-0 overflow-hidden py-0">
        <Table>
          <TableHeader>
            <TableRow className="hover:bg-transparent">
              <TableHead>Référence</TableHead>
              <TableHead className="hidden md:table-cell">Boutique</TableHead>
              <TableHead className="text-right">Montant</TableHead>
              <TableHead>Butiki</TableHead>
              <TableHead>Prestataire</TableHead>
              <TableHead><span className="sr-only">Action</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.map((r) => (
              <TableRow key={r.ref}>
                <TableCell>
                  <span className="flex flex-col">
                    <span className="font-mono text-xs">{r.ref}</span>
                    <span className="text-xs text-muted-foreground">{r.provider}, {r.date}</span>
                  </span>
                </TableCell>
                <TableCell className="hidden md:table-cell">{a.shops.find((s) => s.id === r.shopId)?.name}</TableCell>
                <TableCell className="text-right tabular">{formatFCFA(r.amount)}</TableCell>
                <TableCell>{r.butiki}</TableCell>
                <TableCell>
                  <span className="flex items-center gap-1.5">
                    {r.ok ? (
                      <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-4 text-success" />
                    ) : (
                      <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-4 text-warning" />
                    )}
                    {r.partner}
                    <span className="sr-only">{r.ok ? ", concordant" : ", écart"}</span>
                  </span>
                </TableCell>
                <TableCell className="text-right">
                  {!r.ok && role === "admin" && (
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => {
                        setAdmin({ recon: a.recon.map((x) => (x.ref === r.ref ? { ...x, butiki: x.partner === "Réussi" ? "Payé" : x.partner, ok: true } : x)) })
                        logAction("a revérifié la transaction", r.ref)
                        toast.success("Statut mis à jour", { description: `La commande n°${NB}${r.order} reprend le statut du prestataire.` })
                      }}
                    >
                      <HugeiconsIcon icon={RefreshIcon} strokeWidth={2} />
                      Revérifier
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        {list.length === 0 && <p className="px-6 py-10 text-center text-sm text-muted-foreground">Aucun écart. Tout correspond.</p>}
      </Card>
    </div>
  )
}

/* -------------------------------- Offres et tarifs -------------------------------- */

export function PlansAdminPage() {
  const a = useAdmin()
  const [edit, setEdit] = useState<string | null>(null)
  const [price, setPrice] = useState<number | null>(null)
  const [trial, setTrial] = useState(false)
  const [days, setDays] = useState(String(a.trialDays))
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Offres et tarifs" />
      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3">
          <CardTitle>Offres</CardTitle>
          <CardDescription>Un changement de prix s’applique aux nouveaux abonnements et au renouvellement suivant, avec un préavis aux commerçants.</CardDescription>
        </CardHeader>
        <ul className="border-t border-border/70">
          {Object.entries(a.prices).map(([name, p]) => (
            <li key={name} className="flex items-center gap-3 border-b border-border/70 px-6 py-4 last:border-0">
              <span className="flex-1 font-medium">{name}</span>
              <span className="tabular">{formatFCFA(p)} par mois</span>
              <Button variant="outline" size="sm" onClick={() => { setEdit(name); setPrice(p) }}>Modifier</Button>
            </li>
          ))}
        </ul>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle>Essai gratuit</CardTitle>
          <CardDescription>Durée pendant laquelle un commerçant prépare sa boutique sans payer.</CardDescription>
          <CardAction><Button variant="outline" size="sm" onClick={() => setTrial(true)}>Modifier</Button></CardAction>
        </CardHeader>
        <CardContent><p className="text-2xl font-semibold tabular">{a.trialDays}{NB}jours</p></CardContent>
      </Card>

      <ReasonDialog
        open={!!edit}
        onOpenChange={(o) => !o && setEdit(null)}
        title={`Modifier le prix de ${edit}`}
        description={"Action sensible\u00a0: elle touche tous les commerçants de cette offre."}
        action="Enregistrer le prix"
        onConfirm={(reason) => {
          if (!edit || !price) return
          setAdmin({ prices: { ...a.prices, [edit]: price } })
          logAction(`a modifié le prix de l’offre ${edit}`, "Offres et tarifs", reason)
          toast.success("Prix enregistré", { description: "Les commerçants concernés seront prévenus 30 jours avant." })
        }}
      >
        <Field>
          <FieldLabel htmlFor="plan-price">Prix mensuel</FieldLabel>
          <InputGroup className="h-11 rounded-lg bg-card md:h-9">
            <InputGroupInput id="plan-price" inputMode="numeric" className="tabular" value={price == null ? "" : group.format(price)} onChange={(e) => setPrice(parseAmount(e.target.value))} />
            <InputGroupAddon align="inline-end"><InputGroupText>FCFA</InputGroupText></InputGroupAddon>
          </InputGroup>
        </Field>
      </ReasonDialog>
      <ReasonDialog
        open={trial}
        onOpenChange={setTrial}
        title="Modifier la durée de l’essai"
        description="S’applique aux nouvelles inscriptions seulement."
        action="Enregistrer"
        onConfirm={(reason) => {
          const n = Math.max(1, Math.min(60, Number(days) || a.trialDays))
          setAdmin({ trialDays: n })
          logAction("a modifié la durée d’essai", "Paramètres de la plateforme", reason)
          toast.success("Durée de l’essai enregistrée")
        }}
      >
        <Field>
          <FieldLabel htmlFor="trial-days">Durée</FieldLabel>
          <InputGroup className="h-11 rounded-lg bg-card md:h-9">
            <InputGroupInput id="trial-days" inputMode="numeric" className="tabular" value={days} onChange={(e) => setDays(e.target.value.replace(/\D/g, ""))} />
            <InputGroupAddon align="inline-end"><InputGroupText>jours</InputGroupText></InputGroupAddon>
          </InputGroup>
        </Field>
      </ReasonDialog>
    </div>
  )
}

/* -------------------------------- Équipe interne -------------------------------- */

export function InternalUsersPage() {
  const a = useAdmin()
  const [open, setOpen] = useState(false)
  const [email, setEmail] = useState("")
  const [role, setRole] = useState<"ADMIN" | "SUPPORT">("SUPPORT")
  const [tried, setTried] = useState(false)
  const error = !/^\S+@\S+\.\S+$/.test(email) ? "Saisissez une adresse e-mail valide." : null
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader
        title="Utilisateurs internes"
        actions={
          <Button onClick={() => setOpen(true)}>
            <HugeiconsIcon icon={UserAdd01Icon} strokeWidth={2} />
            Inviter
          </Button>
        }
      />
      <Card className="gap-0 overflow-hidden py-0">
        <Table>
          <TableHeader>
            <TableRow className="hover:bg-transparent">
              <TableHead>Nom</TableHead>
              <TableHead>Rôle</TableHead>
              <TableHead className="hidden md:table-cell">Dernière connexion</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {a.users.map((u) => (
              <TableRow key={u.email}>
                <TableCell>
                  <span className="flex flex-col">
                    <span className="font-medium">{u.name}</span>
                    <span className="text-xs text-muted-foreground">{u.email}</span>
                  </span>
                </TableCell>
                <TableCell>{u.role === "ADMIN" ? <Badge variant="info">Administrateur</Badge> : <Badge variant="neutral">Support, lecture seule</Badge>}</TableCell>
                <TableCell className="hidden text-muted-foreground md:table-cell">{u.last}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>
      <p className="text-sm text-muted-foreground">L’administration n’est accessible que par le réseau privé de l’équipe (VPN), avec une double vérification à la connexion.</p>

      <Dialog open={open} onOpenChange={(o) => { setOpen(o); if (!o) { setEmail(""); setTried(false) } }}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Inviter un membre de l’équipe</DialogTitle>
            <DialogDescription>Le support consulte sans rien modifier. L’administrateur peut tout faire, avec un motif pour les actions sensibles.</DialogDescription>
          </DialogHeader>
          <form
            id="iu-form"
            noValidate
            onSubmit={(e) => {
              e.preventDefault()
              setTried(true)
              if (error) return
              setAdmin({ users: [...a.users, { name: email.split("@")[0]!, email, role, last: "Invitation envoyée" }] })
              logAction(`a invité ${email} (${role === "ADMIN" ? "administrateur" : "support"})`, "Utilisateurs internes")
              toast.success("Invitation envoyée")
              setOpen(false)
              setEmail("")
              setTried(false)
            }}
          >
            <FieldGroup className="gap-4">
              <Field data-invalid={(tried && !!error) || undefined}>
                <FieldLabel htmlFor="iu-email">E-mail professionnel</FieldLabel>
                <Input id="iu-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} aria-invalid={(tried && !!error) || undefined} />
                {tried && error && <FieldError>{error}</FieldError>}
              </Field>
              <Field>
                <FieldLabel htmlFor="iu-role">Rôle</FieldLabel>
                <Select value={role} onValueChange={(v) => setRole(v as typeof role)}>
                  <SelectTrigger id="iu-role" className="w-full"><SelectValue /></SelectTrigger>
                  <SelectContent>
                    <SelectItem value="SUPPORT">Support, lecture seule</SelectItem>
                    <SelectItem value="ADMIN">Administrateur</SelectItem>
                  </SelectContent>
                </Select>
              </Field>
            </FieldGroup>
          </form>
          <DialogFooter>
            <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
            <Button type="submit" form="iu-form">Envoyer l’invitation</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}

/* ---------------------------------- Journal ---------------------------------- */

export function LogPage() {
  const a = useAdmin()
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Journal" />
      <p className="max-w-2xl text-sm text-muted-foreground">Qui a fait quoi, et quand. Le journal ne peut être ni modifié ni effacé.</p>
      <Card className="gap-0 py-0">
        <ol>
          {a.log.map((l, i) => (
            <li key={i} className="flex flex-col gap-0.5 border-b border-border/70 px-6 py-4 text-sm last:border-0">
              <p><span className="font-medium">{l.who}</span> {l.what} <span className="text-muted-foreground">({l.target})</span></p>
              {l.reason && <p className="text-muted-foreground">Motif{NB}: {l.reason}</p>}
              <p className="text-xs text-muted-foreground">{l.when}</p>
            </li>
          ))}
        </ol>
      </Card>
    </div>
  )
}

/* ------------------------------ Support : recherche ------------------------------ */

export function SupportSearchPage() {
  const a = useAdmin()
  const [q, setQ] = useState("")
  const t = q.trim().toLowerCase().replace(/\s+/g, "").replace(/^n°/, "")
  const shops = t ? a.shops.filter((s) => `${s.name}${s.owner}${s.phone}`.toLowerCase().replace(/\s+/g, "").includes(t)) : []
  const found = t ? orders.filter((o) => o.id === t || o.phone.replace(/\s+/g, "").includes(t)) : []
  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Rechercher" />
      <ReadOnlyNote />
      <SearchInput value={q} onChange={setQ} label="Téléphone, numéro de commande ou boutique" />
      {!t && <p className="text-sm text-muted-foreground">Exemples{NB}: 07 00 00 01 01, 1048, Boutique exemple 3.</p>}
      {t && (
        <div aria-live="polite" className="flex flex-col gap-5">
          <Card className="gap-0 pb-0">
            <CardHeader className="pb-3"><CardTitle>Boutiques ({shops.length})</CardTitle></CardHeader>
            <ul className="border-t border-border/70">
              {shops.map((s) => (
                <li key={s.id}>
                  <a href={`#/support/boutiques/${s.id}`} className="flex items-center gap-3 border-b border-border/70 px-6 py-3 hover:bg-accent/40 focus-visible:bg-accent/40 focus-visible:outline-none">
                    <span className="flex min-w-0 flex-1 flex-col">
                      <span className="font-medium">{s.name}</span>
                      <span className="text-xs text-muted-foreground tabular">{s.owner}, {intlPhone(s.phone)}</span>
                    </span>
                    <ShopStatusBadge status={s.status} />
                  </a>
                </li>
              ))}
              {!shops.length && <li className="px-6 py-4 text-sm text-muted-foreground">Aucune boutique.</li>}
            </ul>
          </Card>
          <Card className="gap-0 pb-0">
            <CardHeader className="pb-3"><CardTitle>Commandes ({found.length})</CardTitle></CardHeader>
            <ul className="border-t border-border/70">
              {found.map((o) => (
                <li key={o.id} className="flex flex-wrap items-center gap-x-3 gap-y-1 border-b border-border/70 px-6 py-3 text-sm">
                  <span className="font-medium tabular">n°{NB}{o.id}</span>
                  <span className="min-w-0 flex-1 truncate text-muted-foreground">Boutique exemple, {o.customer}, {o.date}</span>
                  <PaymentStatusBadge status={o.payment} />
                  <OrderStatusBadge status={o.status} />
                </li>
              ))}
              {!found.length && <li className="px-6 py-4 text-sm text-muted-foreground">Aucune commande.</li>}
            </ul>
          </Card>
        </div>
      )}
    </div>
  )
}
