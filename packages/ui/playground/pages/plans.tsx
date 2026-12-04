import { useEffect, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Alert02Icon, CheckmarkCircle02Icon, Clock01Icon, CreditCardIcon, SmartPhone01Icon, Tick02Icon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"
import { getCountry } from "../../src/lib/countries"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Label } from "../../src/components/ui/label"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Spinner } from "../../src/components/ui/spinner"
import { PageHeader } from "../../src/components/commerce"
import { cn } from "../../src/lib/utils"
import { PLANS, TRIAL_DAYS_LEFT, type Plan } from "../data"
import { legalComplete } from "./legal-info"
import { setProto, useProto } from "../store"

const NB = " "
/** Les offres Butiki sont fixées en FCFA, quel que soit le pays de la boutique. */
const planPrice = (n: number) => `${new Intl.NumberFormat("fr-FR").format(n).replace(/\s/g, NB)}${NB}FCFA`
type PayStep = "choose" | "waiting" | "success" | "failed"

export function PlansPage() {
  const proto = useProto()
  const [selected, setSelected] = useState<Plan | null>(null)

  return (
    <div className="flex flex-col gap-5">
      <PageHeader
        title="Offre et facturation"
        meta={proto.plan ? <Badge variant="success">Offre {PLANS.find((p) => p.id === proto.plan)?.name} active</Badge> : <Badge variant="info">Essai gratuit</Badge>}
      />
      <p className="max-w-2xl text-sm text-muted-foreground">
        {proto.plan
          ? "Votre boutique est en ligne. Vous pouvez changer d’offre à tout moment : la différence est calculée au jour près."
          : `Votre essai se termine dans ${TRIAL_DAYS_LEFT}${NB}jours. Choisissez une offre pour ouvrir votre boutique au public et recevoir des commandes. Rien de ce que vous avez préparé n’est perdu.`}
      </p>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-4 md:grid-cols-3">
        {PLANS.map((plan) => {
          const current = proto.plan === plan.id
          const highlight = plan.id === "essentiel" && !proto.plan
          return (
            <Card key={plan.id} className={cn("gap-4", (current || highlight) && "shadow-[0_0_0_2px_var(--primary)]")}>
              <CardHeader>
                <CardTitle className="flex items-center gap-2 text-base">
                  {plan.name}
                  {current && <Badge variant="success">Votre offre</Badge>}
                  {highlight && <Badge variant="info">Pour commencer</Badge>}
                </CardTitle>
                <CardDescription>{plan.summary}</CardDescription>
              </CardHeader>
              <CardContent className="flex flex-col gap-4">
                {/* Les offres sont fixées en FCFA ; hors zone FCFA, le prix local reste à définir (pas de conversion inventée). */}
                <p className="flex flex-wrap items-baseline gap-x-1">
                  <span className="font-display text-3xl font-semibold tracking-[-0.02em] tabular">{planPrice(plan.price).replace(`${NB}FCFA`, "")}</span>
                  <span className="text-sm text-muted-foreground">FCFA par mois</span>
                </p>
                {getCountry().currency !== "XOF" && <p className="-mt-3 text-xs text-muted-foreground">Prix en {getCountry().currencyLabel} à définir</p>}
                {plan.indicative && <p className="-mt-3 text-xs text-muted-foreground">Prix indicatif, à confirmer</p>}
                <ul className="flex flex-col gap-2 text-sm">
                  {plan.features.map((f) => (
                    <li key={f} className="flex items-start gap-2">
                      <HugeiconsIcon icon={Tick02Icon} strokeWidth={2.2} className="mt-0.5 size-4 shrink-0 text-success" />
                      {f}
                    </li>
                  ))}
                </ul>
              </CardContent>
              <CardFooter className="mt-auto">
                <Button className="w-full" variant={current ? "outline" : highlight || !proto.plan ? "default" : "outline"} disabled={current} onClick={() => setSelected(plan)}>
                  {current ? "Offre actuelle" : proto.plan ? `Passer à ${plan.name}` : `Choisir ${plan.name}`}
                </Button>
              </CardFooter>
            </Card>
          )
        })}
      </div>

      <p className="text-xs text-muted-foreground">
        Sans engagement, payable par Wave ou carte Visa. Aucune commission Butiki sur vos ventes : l’argent arrive directement sur vos comptes, et seuls les frais de Wave ou de votre prestataire carte s’appliquent.
      </p>

      <Card>
        <CardHeader>
          <CardTitle>Factures</CardTitle>
          <CardDescription>
            {proto.plan ? "Votre première facture est disponible." : "Vos factures apparaîtront ici après votre premier paiement."}
          </CardDescription>
        </CardHeader>
      </Card>

      {selected && <SubscribeDialog plan={selected} onClose={() => setSelected(null)} />}
    </div>
  )
}

/** Paiement du premier mois : choix du moyen, puis états explicites (en attente, réussi, échoué). */
function SubscribeDialog({ plan, onClose }: { plan: Plan; onClose: () => void }) {
  const proto = useProto()
  const [method, setMethod] = useState<"wave" | "visa">("wave")
  const [step, setStep] = useState<PayStep>("choose")
  const firstTime = !proto.published

  // Prototype : la confirmation du prestataire est simulée après un court délai.
  useEffect(() => {
    if (step !== "waiting") return
    const t = window.setTimeout(() => setStep("success"), 2200)
    return () => window.clearTimeout(t)
  }, [step])

  const finish = () => {
    setProto({ plan: plan.id, published: true })
    toast.success(firstTime ? "Votre boutique est en ligne" : `Offre ${plan.name} activée`)
    onClose()
    if (firstTime) window.location.hash = "/"
  }

  return (
    <Dialog open onOpenChange={(o) => !o && step !== "waiting" && onClose()}>
      <DialogContent className="sm:max-w-md" showCloseButton={step !== "waiting"}>
        {step === "choose" && firstTime && !legalComplete(proto.legal) && (
          <>
            <DialogHeader>
              <DialogTitle>Avant d’ouvrir votre boutique</DialogTitle>
              <DialogDescription>
                La loi sur les transactions électroniques (n°{"\u00a0"}2013-546, article{"\u00a0"}5) oblige à afficher l’identité du vendeur{"\u00a0"}: nom ou raison sociale, adresse, e-mail et téléphone. Complétez-les, puis revenez choisir votre offre.
              </DialogDescription>
            </DialogHeader>
            <DialogFooter>
              <Button variant="outline" onClick={onClose}>Plus tard</Button>
              <Button asChild><a href="#/parametres?onglet=legal" onClick={onClose}>Compléter mes informations</a></Button>
            </DialogFooter>
          </>
        )}
        {step === "choose" && (!firstTime || legalComplete(proto.legal)) && (
          <>
            <DialogHeader>
              <DialogTitle>Offre {plan.name}</DialogTitle>
              <DialogDescription>
                {`${planPrice(plan.price)} par mois, sans engagement.${firstTime ? " Votre boutique s’ouvre au public dès le paiement confirmé." : ""}`}
              </DialogDescription>
            </DialogHeader>
            <RadioGroup value={method} onValueChange={(v) => setMethod(v as "wave" | "visa")} aria-label="Moyen de paiement" className="gap-2">
              {[
                { v: "wave", label: "Wave", desc: "Vous confirmez dans l’application Wave.", icon: SmartPhone01Icon },
                { v: "visa", label: "Carte Visa", desc: "Page sécurisée du prestataire de paiement.", icon: CreditCardIcon },
              ].map((m) => (
                <Label
                  key={m.v}
                  htmlFor={`sub-${m.v}`}
                  className="flex cursor-pointer items-center gap-3 rounded-xl bg-card p-3.5 font-normal shadow-card transition-shadow has-[[data-state=checked]]:shadow-[0_0_0_2px_var(--primary)]"
                >
                  <RadioGroupItem value={m.v} id={`sub-${m.v}`} />
                  <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                    <span className="text-sm font-medium">{m.label}</span>
                    <span className="text-xs text-muted-foreground">{m.desc}</span>
                  </span>
                  <HugeiconsIcon icon={m.icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
                </Label>
              ))}
            </RadioGroup>
            <DialogFooter>
              <Button variant="outline" onClick={onClose}>Annuler</Button>
              <Button onClick={() => setStep("waiting")}>{`Payer ${planPrice(plan.price)}`}</Button>
            </DialogFooter>
          </>
        )}

        {step === "waiting" && (
          <div className="flex flex-col items-center gap-3 py-4 text-center" role="status" aria-live="polite">
            <span className="grid size-12 place-items-center rounded-full bg-warning-soft text-warning">
              <HugeiconsIcon icon={Clock01Icon} strokeWidth={2} className="size-6" />
            </span>
            <DialogTitle>{method === "wave" ? "Confirmez dans Wave" : "Paiement en cours"}</DialogTitle>
            <DialogDescription>
              {method === "wave"
                ? "Ouvrez l’application Wave et validez le paiement. Cette page se met à jour toute seule."
                : "Terminez le paiement sur la page sécurisée. Cette page se met à jour toute seule."}
            </DialogDescription>
            <Spinner className="size-5 text-muted-foreground" />
            <p className="text-xs text-muted-foreground">Prototype : la confirmation est simulée.</p>
            <Button variant="ghost" size="sm" onClick={() => setStep("failed")}>Simuler un échec</Button>
          </div>
        )}

        {step === "success" && (
          <div className="flex flex-col items-center gap-3 py-4 text-center">
            <span className="grid size-12 place-items-center rounded-full bg-success-soft text-success">
              <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-6" />
            </span>
            <DialogTitle>Paiement reçu</DialogTitle>
            <DialogDescription>
              Offre {plan.name} active. {firstTime ? "Votre boutique est maintenant visible par vos clients." : "Le changement prend effet tout de suite."}
            </DialogDescription>
            <Button className="mt-2 w-full" onClick={finish}>{firstTime ? "Voir mon espace" : "Fermer"}</Button>
          </div>
        )}

        {step === "failed" && (
          <div className="flex flex-col items-center gap-3 py-4 text-center">
            <span className="grid size-12 place-items-center rounded-full bg-danger-soft text-danger">
              <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-6" />
            </span>
            <DialogTitle>Paiement non abouti</DialogTitle>
            <DialogDescription>Aucune somme n’a été prélevée. Vérifiez votre solde Wave ou essayez avec une carte.</DialogDescription>
            <div className="mt-2 flex w-full flex-col gap-2 sm:flex-row">
              <Button variant="outline" className="flex-1" onClick={onClose}>Plus tard</Button>
              <Button className="flex-1" onClick={() => setStep("choose")}>Réessayer</Button>
            </div>
          </div>
        )}
      </DialogContent>
    </Dialog>
  )
}
