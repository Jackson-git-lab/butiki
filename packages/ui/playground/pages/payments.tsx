import { useState } from "react"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"
import {
  CheckmarkCircle02Icon,
  CircleIcon,
  CreditCardIcon,
  DeliveryTruck01Icon,
  InformationCircleIcon,
  LockIcon,
  SmartPhone01Icon,
} from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { Label } from "../../src/components/ui/label"
import { Spinner } from "../../src/components/ui/spinner"
import { Switch } from "../../src/components/ui/switch"
import { PageHeader, PaymentStatusBadge } from "../../src/components/commerce"
import { cn, formatFCFA } from "../../src/lib/utils"
import { orders } from "../data"
import { setProto, useProto, type Connection } from "../store"

const NB = " "

/*
 * Modèle d'encaissement : chaque commerçant encaisse sur SON compte marchand.
 * Butiki crée la demande de paiement avec la clé du commerçant et reçoit la confirmation,
 * mais l'argent ne transite jamais par Butiki : pas de solde, pas de reversement.
 */

export function PaymentsPage() {
  const proto = useProto()
  const [connect, setConnect] = useState<"wave" | "card" | null>(null)
  // Comme Shopify pour ses paiements : validation en deux étapes et identité envoyée avant d'encaisser en ligne.
  const ready = !!proto.twoStep && (proto.kyc === "examen" || proto.kyc === "verifiee")
  const tryConnect = (m: "wave" | "card") => {
    if (ready) return setConnect(m)
    toast("Encore une étape avant d’encaisser en ligne", { description: "Activez la validation en deux étapes et vérifiez votre identité, dans Paramètres." })
    document.getElementById("pay-ready")?.focus()
  }

  return (
    <div className="flex flex-col gap-5">
      <PageHeader title="Paiements" />
      <p className="max-w-2xl text-sm text-muted-foreground">
        Vos clients paient directement sur votre propre compte. Butiki ne reçoit ni ne garde votre argent, et ne prend aucune commission sur vos ventes.
      </p>

      {!ready && (
        <Card id="pay-ready" tabIndex={-1} className="outline-none">
          <CardHeader>
            <CardTitle>Avant d’encaisser en ligne</CardTitle>
            <CardDescription>Ces deux protections empêchent qu’un fraudeur prenne votre boutique et détourne l’argent de vos clients.</CardDescription>
          </CardHeader>
          <CardContent>
            <ol className="flex flex-col gap-3">
              {[
                { done: !!proto.twoStep, t: "Activer la validation en deux étapes", d: "Un code en plus à chaque nouvel appareil." },
                { done: proto.kyc === "examen" || proto.kyc === "verifiee", t: "Vérifier votre identité", d: proto.kyc === "refusee" ? "Documents refusés : envoyez-en de nouveaux." : "Pièce d’identité et photo du visage, examinées sous 24 heures ouvrées." },
              ].map((x) => (
                <li key={x.t} className="flex items-start gap-3">
                  <HugeiconsIcon icon={x.done ? CheckmarkCircle02Icon : CircleIcon} strokeWidth={2} className={cn("mt-0.5 size-5 shrink-0", x.done ? "text-success" : "text-muted-foreground")} />
                  <span className="flex flex-col">
                    <span className={cn("text-sm font-medium", x.done && "text-muted-foreground line-through")}>{x.t}<span className="sr-only">{x.done ? ", fait" : ", à faire"}</span></span>
                    <span className="text-xs text-muted-foreground">{x.d}</span>
                  </span>
                </li>
              ))}
            </ol>
            <Button asChild className="mt-4">
              <a href="#/parametres?onglet=securite">Ouvrir la sécurité du compte</a>
            </Button>
          </CardContent>
        </Card>
      )}

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3">
          <CardTitle>Moyens de paiement</CardTitle>
          <CardDescription>Connectez vos comptes marchands pour accepter les paiements en ligne.</CardDescription>
        </CardHeader>
        <ul className="border-t border-border/70">
          <MethodRow
            icon={SmartPhone01Icon}
            name="Wave"
            state={proto.wave}
            hint="Nécessite un compte Wave Business à votre nom."
            fees="frais prélevés par Wave selon votre contrat"
            onConnect={() => tryConnect("wave")}
            onDisconnect={() => {
              setProto({ wave: { connected: false, label: null } })
              toast("Compte Wave déconnecté", { description: "Vos clients ne peuvent plus payer par Wave." })
            }}
          />
          <MethodRow
            icon={CreditCardIcon}
            name="Carte Visa"
            state={proto.card}
            hint="Nécessite un compte marchand chez un prestataire de paiement par carte."
            fees="frais prélevés par votre prestataire selon votre contrat"
            onConnect={() => tryConnect("card")}
            onDisconnect={() => {
              setProto({ card: { connected: false, label: null } })
              toast("Compte carte déconnecté", { description: "Vos clients ne peuvent plus payer par carte." })
            }}
          />
          <li className="flex items-center gap-3 px-5 py-4">
            <MethodIcon icon={DeliveryTruck01Icon} />
            <span className="min-w-0 flex-1">
              <Label htmlFor="cod" className="block text-sm font-medium">Paiement à la livraison</Label>
              <span className="block text-xs text-muted-foreground">Le client paie le livreur en espèces. Aucun compte à connecter.</span>
            </span>
            <Switch
              id="cod"
              checked={proto.cod}
              onCheckedChange={(c) => {
                setProto({ cod: c })
                toast.success(c ? "Paiement à la livraison activé" : "Paiement à la livraison désactivé")
              }}
            />
          </li>
        </ul>
      </Card>

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3">
          <CardTitle>Transactions</CardTitle>
          <CardDescription>Les paiements en ligne de vos clients, avec leur référence chez Wave ou la banque.</CardDescription>
        </CardHeader>
        <ul className="border-t border-border/70">
          {orders.filter((o) => o.method !== "À la livraison").map((o) => (
            <li key={o.id}>
              <a href={`#/commandes/${o.id}`} className="flex items-center gap-3 border-b border-border/70 px-5 py-3 hover:bg-accent/40 focus-visible:bg-accent/40 focus-visible:outline-none">
                <MethodIcon icon={o.method === "Wave" ? SmartPhone01Icon : CreditCardIcon} />
                <span className="flex min-w-0 flex-1 flex-col">
                  <span className="text-sm font-medium tabular">Commande n°{NB}{o.id}</span>
                  <span className="truncate text-xs text-muted-foreground">{o.method}, réf. EXEMPLE-{o.id}, {o.date}</span>
                </span>
                <span className="flex flex-col items-end gap-1">
                  <span className={cn("text-sm font-medium tabular", (o.payment === "echoue" || o.payment === "en_attente") && "text-muted-foreground line-through decoration-muted-foreground/40", o.payment === "rembourse" && "text-muted-foreground")}>
                    {o.payment === "rembourse" ? "−" : ""}{formatFCFA(o.total)}
                  </span>
                  <PaymentStatusBadge status={o.payment} />
                </span>
              </a>
            </li>
          ))}
        </ul>
        <p className="px-5 py-3 text-xs text-muted-foreground">Les montants barrés n’ont pas été encaissés.</p>
      </Card>

      <Card>
        <CardContent className="flex gap-3 text-sm">
          <HugeiconsIcon icon={InformationCircleIcon} strokeWidth={2} className="mt-0.5 size-4 shrink-0 text-muted-foreground" />
          <div className="flex flex-col gap-1.5 text-muted-foreground">
            <p>
              <span className="font-medium text-foreground">Où va l’argent{"\u202f"}?</span> Chaque paiement arrive sur votre compte Wave Business ou votre compte marchand carte, selon les délais de ces prestataires.
            </p>
            <p>
              <span className="font-medium text-foreground">Remboursements{NB}:</span> ils sont faits depuis votre compte, qui doit avoir le solde nécessaire.
            </p>
          </div>
        </CardContent>
      </Card>

      {connect === "wave" && <ConnectWave onClose={() => setConnect(null)} />}
      {connect === "card" && <ConnectCard onClose={() => setConnect(null)} />}
    </div>
  )
}

function MethodIcon({ icon }: { icon: IconSvgElement }) {
  return (
    <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-muted">
      <HugeiconsIcon icon={icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
    </span>
  )
}

function MethodRow({
  icon,
  name,
  state,
  hint,
  fees,
  onConnect,
  onDisconnect,
}: {
  icon: IconSvgElement
  name: string
  state: Connection
  hint: string
  fees: string
  onConnect: () => void
  onDisconnect: () => void
}) {
  return (
    <li className="flex flex-wrap items-center gap-x-3 gap-y-3 border-b border-border/70 px-5 py-4">
      <MethodIcon icon={icon} />
      <span className="min-w-0 flex-1 basis-[calc(100%-3rem)] sm:basis-0">
        <span className="flex flex-wrap items-center gap-2">
          <span className="text-sm font-medium">{name}</span>
          {state.connected ? (
            <Badge variant="success"><HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-3.5!" />Connecté</Badge>
          ) : (
            <Badge variant="neutral">Non connecté</Badge>
          )}
        </span>
        {state.connected ? (
          <>
            <span className="mt-1 block text-xs font-medium tabular">{state.label}</span>
            <span className="block text-xs text-muted-foreground">{fees.charAt(0).toUpperCase() + fees.slice(1)}.</span>
          </>
        ) : (
          <span className="mt-1 block text-xs text-muted-foreground">{hint}</span>
        )}
      </span>
      {state.connected ? (
        <Button variant="outline" size="sm" onClick={onDisconnect} className="ml-12 sm:ml-auto">Déconnecter</Button>
      ) : (
        <Button size="sm" onClick={onConnect} className="ml-12 sm:ml-auto">Connecter</Button>
      )}
    </li>
  )
}

/** Connexion d'un compte Wave Business : guide en 3 étapes, puis clé API et secret de signature. */
function ConnectWave({ onClose }: { onClose: () => void }) {
  const [key, setKey] = useState("")
  const [secret, setSecret] = useState("")
  const [tried, setTried] = useState(false)
  const [checking, setChecking] = useState(false)
  const keyErr = key.trim().length < 12 ? "Collez la clé API complète, telle qu’affichée dans le portail Wave Business." : null
  const secretErr = secret.trim().length < 12 ? "Collez le secret de signature : il sert à vérifier que les confirmations viennent bien de Wave." : null

  const submit = () => {
    if (keyErr || secretErr) {
      setTried(true)
      return
    }
    setChecking(true)
    // Prototype : Butiki vérifierait ici la clé auprès de Wave avant de l'enregistrer (chiffrée).
    window.setTimeout(() => {
      setProto({ wave: { connected: true, label: "Wave Business •• " + key.trim().slice(-4) } })
      toast.success("Compte Wave connecté", { description: "Vos clients peuvent payer par Wave." })
      onClose()
    }, 1200)
  }

  return (
    <Dialog open onOpenChange={(o) => !o && !checking && onClose()}>
      <DialogContent className="sm:max-w-lg" showCloseButton={!checking}>
        <DialogHeader>
          <DialogTitle>Connecter votre compte Wave</DialogTitle>
          <DialogDescription>Les paiements Wave de vos clients arriveront directement sur votre compte Wave Business.</DialogDescription>
        </DialogHeader>
        <ol className="flex flex-col gap-2.5 rounded-xl bg-muted/60 p-4 text-sm">
          {[
            "Ouvrez un compte Wave Business à votre nom, si ce n’est pas déjà fait.",
            "Dans le portail Wave Business, section Développeurs, créez une clé API avec l’accès aux paiements (Checkout).",
            "Copiez la clé API et le secret de signature, puis collez-les ci-dessous.",
          ].map((t, i) => (
            <li key={t} className="flex gap-3">
              <span className="grid size-5 shrink-0 place-items-center rounded-full bg-card text-xs font-semibold shadow-card tabular">{i + 1}</span>
              <span>{t}</span>
            </li>
          ))}
        </ol>
        <FieldGroup className="gap-4">
          <Field data-invalid={(tried && !!keyErr) || undefined}>
            <FieldLabel htmlFor="wave-key">Clé API</FieldLabel>
            <Input id="wave-key" autoComplete="off" spellCheck={false} className="font-mono text-sm" value={key} onChange={(e) => setKey(e.target.value)} aria-invalid={(tried && !!keyErr) || undefined} />
            {tried && keyErr && <FieldError>{keyErr}</FieldError>}
          </Field>
          <Field data-invalid={(tried && !!secretErr) || undefined}>
            <FieldLabel htmlFor="wave-secret">Secret de signature</FieldLabel>
            <Input id="wave-secret" type="password" autoComplete="off" className="font-mono text-sm" value={secret} onChange={(e) => setSecret(e.target.value)} aria-invalid={(tried && !!secretErr) || undefined} />
            {tried && secretErr ? <FieldError>{secretErr}</FieldError> : <FieldDescription>Prototype : saisissez au moins 12 caractères dans chaque champ.</FieldDescription>}
          </Field>
        </FieldGroup>
        <p className="flex items-start gap-2 text-xs text-muted-foreground">
          <HugeiconsIcon icon={LockIcon} strokeWidth={2} className="mt-px size-3.5 shrink-0" />
          Vos clés sont chiffrées et ne sont plus jamais affichées. Elles servent uniquement à créer les paiements de vos clients.
        </p>
        <DialogFooter>
          <DialogClose asChild>
            <Button variant="outline" disabled={checking}>Annuler</Button>
          </DialogClose>
          <Button onClick={submit} disabled={checking}>
            {checking && <Spinner />}
            {checking ? "Vérification…" : "Connecter"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

/** Connexion du compte marchand carte. Le prestataire reste à choisir (voir l'architecture, § 7). */
function ConnectCard({ onClose }: { onClose: () => void }) {
  const [id, setId] = useState("")
  const [key, setKey] = useState("")
  const [tried, setTried] = useState(false)
  const idErr = id.trim().length < 4 ? "Indiquez l’identifiant marchand fourni par votre prestataire." : null
  const keyErr = key.trim().length < 12 ? "Collez la clé API complète fournie par votre prestataire." : null
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>Connecter votre compte carte</DialogTitle>
          <DialogDescription>Les paiements par carte arriveront directement sur votre compte marchand. Butiki ne voit jamais les numéros de carte.</DialogDescription>
        </DialogHeader>
        <FieldGroup className="gap-4">
          <Field data-invalid={(tried && !!idErr) || undefined}>
            <FieldLabel htmlFor="card-id">Identifiant marchand</FieldLabel>
            <Input id="card-id" autoComplete="off" spellCheck={false} value={id} onChange={(e) => setId(e.target.value)} aria-invalid={(tried && !!idErr) || undefined} />
            {tried && idErr && <FieldError>{idErr}</FieldError>}
          </Field>
          <Field data-invalid={(tried && !!keyErr) || undefined}>
            <FieldLabel htmlFor="card-key">Clé API</FieldLabel>
            <Input id="card-key" type="password" autoComplete="off" className="font-mono text-sm" value={key} onChange={(e) => setKey(e.target.value)} aria-invalid={(tried && !!keyErr) || undefined} />
            {tried && keyErr ? <FieldError>{keyErr}</FieldError> : <FieldDescription>Prestataires pris en charge : liste à définir.</FieldDescription>}
          </Field>
        </FieldGroup>
        <DialogFooter>
          <DialogClose asChild>
            <Button variant="outline">Annuler</Button>
          </DialogClose>
          <Button
            onClick={() => {
              if (idErr || keyErr) return setTried(true)
              setProto({ card: { connected: true, label: "Compte marchand •• " + id.trim().slice(-4) } })
              toast.success("Compte carte connecté", { description: "Vos clients peuvent payer par carte." })
              onClose()
            }}
          >
            Connecter
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
