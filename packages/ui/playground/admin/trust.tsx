/*
 * Confiance et sécurité : vérifications d'identité des commerçants et signaux de risque.
 * Comme chez Shopify, l'équipe examine les boutiques à risque avant qu'elles n'encaissent en ligne.
 */
import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Alert02Icon, CheckmarkCircle02Icon, IdentityCardIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldError, FieldLabel } from "../../src/components/ui/field"
import { Textarea } from "../../src/components/ui/textarea"
import { PageHeader } from "../../src/components/commerce"
import { ExampleNotice } from "../pages/shared"
import { KycBadge } from "../pages/security"
import { setProto, useProto } from "../store"
import { logAction, setAdmin, useAdmin, type AdminShop } from "./data"

const NB = " "

/** État d'identité réel d'une boutique : la boutique exemple suit le prototype du commerçant. */
export function useShopKyc() {
  const proto = useProto()
  return (s: AdminShop) => (s.id === "b1" ? proto.kyc : s.kyc)
}

export function RiskSignals({ shop }: { shop: AdminShop }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex items-center gap-2">
          Signaux de risque
          {shop.risks.length ? <Badge variant="danger">{shop.risks.length}</Badge> : <Badge variant="success">Aucun</Badge>}
        </CardTitle>
        <CardDescription>Détectés automatiquement à l’inscription et pendant l’activité.</CardDescription>
      </CardHeader>
      <CardContent>
        {shop.risks.length ? (
          <ul className="flex flex-col gap-2 text-sm">
            {shop.risks.map((r) => (
              <li key={r} className="flex items-start gap-2">
                <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0 text-warning" />
                {r}
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-sm text-muted-foreground">Rien d’inhabituel.</p>
        )}
      </CardContent>
    </Card>
  )
}

const CHECKS = ["La pièce est officielle, lisible et non expirée", "Le nom correspond au titulaire du compte Wave ou marchand", "Le visage correspond à la photo de la pièce", "La pièce n’a pas servi pour un autre compte"]

export function VerificationsPage() {
  const a = useAdmin()
  const kycOf = useShopKyc()
  const [act, setAct] = useState<{ shop: AdminShop; kind: "valider" | "refuser" } | null>(null)
  const [reason, setReason] = useState("")
  const [tried, setTried] = useState(false)
  const pending = a.shops.filter((s) => kycOf(s) === "examen")
  const done = a.shops.filter((s) => kycOf(s) === "verifiee" || kycOf(s) === "refusee")
  const err = act?.kind === "refuser" && reason.trim().length < 10 ? "Expliquez le motif au commerçant (10 caractères au moins)." : null

  const apply = () => {
    if (!act) return
    const state = act.kind === "valider" ? "verifiee" : "refusee"
    if (act.shop.id === "b1") {
      // Refus : le paiement en ligne de la boutique est suspendu.
      setProto(state === "refusee" ? { kyc: state, wave: { connected: false, label: null }, card: { connected: false, label: null } } : { kyc: state })
    }
    setAdmin({ shops: a.shops.map((s) => (s.id === act.shop.id ? { ...s, kyc: state } : s)) })
    logAction(state === "verifiee" ? "a validé l’identité du commerçant" : "a refusé l’identité du commerçant", act.shop.name, reason.trim() || "Documents conformes")
    toast.success(state === "verifiee" ? "Identité validée" : "Identité refusée", { description: "Le commerçant est prévenu par SMS." })
    setAct(null)
    setReason("")
    setTried(false)
  }

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Vérifications d’identité" />
      <p className="max-w-2xl text-sm text-muted-foreground">
        Obligatoires avant d’encaisser en ligne. Les documents sont chiffrés, visibles seulement par les administrateurs, et supprimés 5 ans après la fermeture du compte (durée à valider avec un juriste).
      </p>
      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3">
          <CardTitle>À examiner</CardTitle>
          <CardDescription>Objectif{NB}: une réponse sous 24 heures ouvrées.</CardDescription>
        </CardHeader>
        {pending.length ? (
          <ul className="border-t border-border/70">
            {pending.map((s) => (
              <li key={s.id} className="flex flex-col gap-4 border-b border-border/70 px-6 py-5 last:border-0">
                <div className="flex flex-wrap items-center gap-2">
                  <a href={`#/admin/boutiques/${s.id}`} className="font-medium underline-offset-2 hover:underline">{s.name}</a>
                  <span className="text-sm text-muted-foreground">{s.owner}, {s.city}</span>
                  {s.risks.length > 0 && <Badge variant="danger">{s.risks.length} signal{s.risks.length > 1 ? "aux" : ""} de risque</Badge>}
                </div>
                <div className="grid gap-3 sm:grid-cols-3">
                  {["Pièce, recto", "Pièce, verso", "Photo du visage"].map((d) => (
                    <div key={d} className="flex h-32 flex-col items-center justify-center gap-1 rounded-xl border-2 border-dashed border-border text-center text-xs text-muted-foreground">
                      <HugeiconsIcon icon={IdentityCardIcon} strokeWidth={1.6} className="size-6" />
                      {d}
                      <span>Prototype{NB}: document non affiché</span>
                    </div>
                  ))}
                </div>
                {s.risks.length > 0 && (
                  <ul className="flex flex-col gap-1.5 text-sm">
                    {s.risks.map((r) => (
                      <li key={r} className="flex items-start gap-2"><HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0 text-warning" />{r}</li>
                    ))}
                  </ul>
                )}
                <div className="flex flex-wrap gap-2">
                  <Button variant="outline" onClick={() => setAct({ shop: s, kind: "refuser" })}>Refuser</Button>
                  <Button onClick={() => setAct({ shop: s, kind: "valider" })}>Valider l’identité</Button>
                </div>
              </li>
            ))}
          </ul>
        ) : (
          <p className="border-t border-border/70 px-6 py-8 text-center text-sm text-muted-foreground">Aucune vérification en attente.</p>
        )}
      </Card>
      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3"><CardTitle>Déjà traitées</CardTitle></CardHeader>
        <ul className="border-t border-border/70">
          {done.map((s) => (
            <li key={s.id} className="flex items-center gap-3 border-b border-border/70 px-6 py-3 text-sm last:border-0">
              <a href={`#/admin/boutiques/${s.id}`} className="min-w-0 flex-1 truncate py-1 font-medium underline-offset-2 hover:underline">{s.name}</a>
              <KycBadge state={kycOf(s)} />
            </li>
          ))}
        </ul>
      </Card>

      <Dialog open={!!act} onOpenChange={(o) => { if (!o) { setAct(null); setReason(""); setTried(false) } }}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{act?.kind === "valider" ? `Valider l’identité de ${act.shop.owner}${" "}?` : "Refuser l’identité ?"}</DialogTitle>
            <DialogDescription>
              {act?.kind === "valider" ? "Vérifiez chaque point avant de valider." : "Le paiement en ligne de la boutique est suspendu. Le commerçant reçoit le motif et peut envoyer de nouveaux documents."}
            </DialogDescription>
          </DialogHeader>
          {act?.kind === "valider" ? (
            <ul className="flex flex-col gap-2 text-sm">
              {CHECKS.map((c) => (
                <li key={c} className="flex items-start gap-2"><HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0 text-success" />{c}</li>
              ))}
            </ul>
          ) : (
            <form id="kyc-refuse" noValidate onSubmit={(e) => { e.preventDefault(); setTried(true); if (!err) apply() }}>
              <Field data-invalid={(tried && !!err) || undefined}>
                <FieldLabel htmlFor="kyc-reason">Motif envoyé au commerçant</FieldLabel>
                <Textarea id="kyc-reason" rows={3} value={reason} onChange={(e) => setReason(e.target.value)} aria-invalid={(tried && !!err) || undefined} />
                {tried && err && <FieldError>{err}</FieldError>}
              </Field>
            </form>
          )}
          <DialogFooter>
            <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
            {act?.kind === "valider" ? <Button onClick={apply}>Valider</Button> : <Button type="submit" form="kyc-refuse" variant="destructive">Refuser</Button>}
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}

/** Signalements de boutiques par les clients, dans la page Modération. */
export function ShopReportsCard() {
  const a = useAdmin()
  return (
    <Card className="gap-0 pb-0">
      <CardHeader className="pb-3">
        <CardTitle>Boutiques signalées</CardTitle>
        <CardDescription>Envoyés par les clients depuis «{NB}Signaler cette boutique{NB}». Plusieurs signalements «{NB}rien reçu{NB}» justifient une suspension rapide.</CardDescription>
      </CardHeader>
      <ul className="border-t border-border/70">
        {a.shopReports.map((r) => {
          const shop = a.shops.find((s) => s.id === r.shopId)!
          return (
            <li key={r.id} className="flex flex-col gap-3 border-b border-border/70 px-6 py-4 last:border-0 md:flex-row md:items-center">
              <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                <span className="flex flex-wrap items-center gap-2">
                  <a href={`#/admin/boutiques/${shop.id}`} className="font-medium underline-offset-2 hover:underline">{shop.name}</a>
                  {r.status === "ouvert" ? <Badge variant="warning">À examiner</Badge> : <Badge variant="neutral">{r.status === "suspendue" ? "Boutique suspendue" : "Classé"}</Badge>}
                  {r.count > 1 && <Badge variant="danger">{r.count} clients</Badge>}
                </span>
                <span className="text-sm">{r.reason}</span>
                <span className="text-xs text-muted-foreground">{r.detail} {r.date}</span>
              </div>
              {r.status === "ouvert" && (
                <div className="flex gap-2">
                  <Button
                    variant="outline"
                    onClick={() => {
                      setAdmin({ shopReports: a.shopReports.map((x) => (x.id === r.id ? { ...x, status: "classe" } : x)) })
                      logAction("a classé le signalement", shop.name, "Pas d’élément suffisant")
                      toast("Signalement classé")
                    }}
                  >
                    Classer
                  </Button>
                  <Button asChild variant="destructive">
                    <a href={`#/admin/boutiques/${shop.id}`}>Examiner la boutique</a>
                  </Button>
                </div>
              )}
            </li>
          )
        })}
      </ul>
    </Card>
  )
}

