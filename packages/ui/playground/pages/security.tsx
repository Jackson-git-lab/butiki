/*
 * Sécurité du compte commerçant, sur le modèle de Shopify :
 * moyens de connexion (Google en premier), validation en deux étapes, vérification d'identité,
 * appareils connectés et activité de connexion.
 */
import { useMemo, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import {
  Alert02Icon,
  CheckmarkCircle02Icon,
  Clock01Icon,
  ComputerIcon,
  IdentityCardIcon,
  Mail01Icon,
  SecurityCheckIcon,
  SmartPhone01Icon,
} from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { Label } from "../../src/components/ui/label"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { ImageUploader, type UploadedImage } from "../../src/components/image-uploader"
import { cn } from "../../src/lib/utils"
import { intlPhone } from "../../src/lib/countries"
import { shopExample } from "../data"
import { setProto, useProto, type KycState } from "../store"
import { GoogleButton } from "./auth"

const NB = " "

/* ------------------------------- Statut d'identité ------------------------------- */

export const KYC_LABEL: Record<KycState, { label: string; variant: "neutral" | "warning" | "success" | "danger"; desc: string }> = {
  aucune: { label: "À faire", variant: "neutral", desc: "Obligatoire pour encaisser en ligne par Wave ou par carte." },
  examen: { label: "En cours d’examen", variant: "warning", desc: "Notre équipe vérifie vos documents, en général sous 24 heures ouvrées." },
  verifiee: { label: "Vérifiée", variant: "success", desc: "Votre identité est vérifiée. Vos clients voient « Vendeur vérifié par Butiki »." },
  refusee: { label: "Refusée", variant: "danger", desc: "Les documents envoyés n’ont pas pu être acceptés. Le paiement en ligne est suspendu." },
}

export function KycBadge({ state }: { state: KycState }) {
  const k = KYC_LABEL[state]
  return <Badge variant={k.variant}>{k.label}</Badge>
}

/** Vérification d'identité : pièce officielle (recto, verso) et photo du visage. */
export function KycDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const [doc, setDoc] = useState("cni")
  const [name, setName] = useState("")
  const [front, setFront] = useState<UploadedImage[]>([])
  const [back, setBack] = useState<UploadedImage[]>([])
  const [selfie, setSelfie] = useState<UploadedImage[]>([])
  const [tried, setTried] = useState(false)
  const needsBack = doc !== "passeport"
  const errors = {
    name: name.trim().split(/\s+/).length < 2 ? "Indiquez votre prénom et votre nom, comme sur la pièce." : null,
    front: !front.length ? "Ajoutez la photo de la pièce." : null,
    back: needsBack && !back.length ? "Ajoutez le verso de la pièce." : null,
    selfie: !selfie.length ? "Ajoutez une photo de votre visage." : null,
  }
  const bad = Object.values(errors).some(Boolean)
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90svh] overflow-y-auto sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>Vérifier votre identité</DialogTitle>
          <DialogDescription>Comme les grandes plateformes de vente, nous vérifions qui encaisse l’argent des clients. Vos documents sont chiffrés, vus seulement par l’équipe de vérification, et jamais montrés à vos clients.</DialogDescription>
        </DialogHeader>
        <form
          id="kyc-form"
          noValidate
          className="flex flex-col gap-5"
          onSubmit={(e) => {
            e.preventDefault()
            setTried(true)
            if (bad) return
            setProto({ kyc: "examen" })
            onOpenChange(false)
            toast.success("Documents envoyés", { description: "Nous vous prévenons par SMS dès que la vérification est faite." })
          }}
        >
          <fieldset className="flex flex-col gap-2">
            <legend className="mb-2 text-sm font-medium">Pièce d’identité</legend>
            <RadioGroup value={doc} onValueChange={(v: string) => setDoc(v)} className="grid gap-2 sm:grid-cols-2">
              {[
                ["cni", "Carte nationale d’identité"],
                ["passeport", "Passeport"],
                ["consulaire", "Carte consulaire"],
                ["permis", "Permis de conduire"],
              ].map(([v, l]) => (
                <Label key={v} htmlFor={`kyc-${v}`} className={cn("flex min-h-11 cursor-pointer items-center gap-2.5 rounded-lg px-3 font-normal shadow-[inset_0_0_0_1px_var(--border)]", doc === v && "shadow-[inset_0_0_0_2px_var(--primary)]")}>
                  <RadioGroupItem id={`kyc-${v}`} value={v!} />
                  {l}
                </Label>
              ))}
            </RadioGroup>
          </fieldset>
          <Field data-invalid={(tried && !!errors.name) || undefined}>
            <FieldLabel htmlFor="kyc-name">Nom complet, comme sur la pièce</FieldLabel>
            <Input id="kyc-name" autoComplete="name" value={name} onChange={(e) => setName(e.target.value)} aria-invalid={(tried && !!errors.name) || undefined} />
            {tried && errors.name ? <FieldError>{errors.name}</FieldError> : <FieldDescription>Il doit correspondre au titulaire de votre compte Wave Business ou de votre compte marchand.</FieldDescription>}
          </Field>
          <div className={cn("grid gap-4", needsBack && "sm:grid-cols-2")}>
            <Field>
              <FieldLabel htmlFor="kyc-front">{needsBack ? "Recto" : "Page avec la photo"}</FieldLabel>
              <ImageUploader value={front} onChange={setFront} max={1} inputId="kyc-front" />
              {tried && errors.front && <FieldError>{errors.front}</FieldError>}
            </Field>
            {needsBack && (
              <Field>
                <FieldLabel htmlFor="kyc-back">Verso</FieldLabel>
                <ImageUploader value={back} onChange={setBack} max={1} inputId="kyc-back" />
                {tried && errors.back && <FieldError>{errors.back}</FieldError>}
              </Field>
            )}
          </div>
          <Field>
            <FieldLabel htmlFor="kyc-selfie">Photo de votre visage</FieldLabel>
            <ImageUploader value={selfie} onChange={setSelfie} max={1} inputId="kyc-selfie" />
            {tried && errors.selfie ? <FieldError>{errors.selfie}</FieldError> : <FieldDescription>De face, sans lunettes de soleil, bien éclairé. Elle est comparée à la photo de la pièce.</FieldDescription>}
          </Field>
          <p className="text-xs text-muted-foreground">Une pièce expirée, floue ou au nom d’une autre personne est refusée. Une même pièce ne peut vérifier qu’un seul compte.</p>
        </form>
        <DialogFooter>
          <DialogClose asChild><Button variant="outline">Plus tard</Button></DialogClose>
          <Button type="submit" form="kyc-form">Envoyer pour vérification</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

/* ------------------------------- Validation en deux étapes ------------------------------- */

function TwoStepDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const proto = useProto()
  const [method, setMethod] = useState<"app" | "sms">("app")
  const [stage, setStage] = useState<"choix" | "code" | "secours">("choix")
  const [code, setCode] = useState("")
  const [tried, setTried] = useState(false)
  // Codes de secours générés une fois, à garder hors du téléphone.
  const backup = useMemo(() => Array.from({ length: 10 }, () => Math.random().toString(36).slice(2, 6).toUpperCase() + "-" + Math.random().toString(36).slice(2, 6).toUpperCase()), [open]) // eslint-disable-line react-hooks/exhaustive-deps
  const err = code.length !== 6 ? "Saisissez les 6 chiffres." : code === "000000" ? "Code incorrect. Réessayez." : null
  const close = (o: boolean) => {
    onOpenChange(o)
    if (!o) {
      setStage("choix")
      setCode("")
      setTried(false)
    }
  }
  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{stage === "secours" ? "Gardez vos codes de secours" : "Activer la validation en deux étapes"}</DialogTitle>
          <DialogDescription>
            {stage === "secours"
              ? "Chaque code ne sert qu’une fois. Ils vous permettent d’entrer si vous perdez votre téléphone. Notez-les sur papier ou gardez-les hors de ce téléphone."
              : "À chaque connexion sur un nouvel appareil, un code vous sera demandé en plus de Google, de l’e-mail ou du SMS."}
          </DialogDescription>
        </DialogHeader>
        {stage === "choix" && (
          <RadioGroup value={method} onValueChange={(v) => setMethod(v as "app" | "sms")} className="gap-2">
            {[
              ["app", "Application d’authentification", "Recommandé. Google Authenticator ou une application similaire. Fonctionne sans réseau."],
              ["sms", "SMS", `Code envoyé au ${intlPhone(proto.session?.phone ?? shopExample.phone)}. Moins sûr si votre puce est volée.`],
            ].map(([v, t, d]) => (
              <Label key={v} htmlFor={`ts-${v}`} className={cn("flex cursor-pointer items-start gap-3 rounded-xl p-3 font-normal shadow-[inset_0_0_0_1px_var(--border)]", method === v && "shadow-[inset_0_0_0_2px_var(--primary)]")}>
                <RadioGroupItem id={`ts-${v}`} value={v!} className="mt-0.5" />
                <span className="flex flex-col gap-0.5">
                  <span className="text-sm font-medium">{t}</span>
                  <span className="text-[13px] text-muted-foreground">{d}</span>
                </span>
              </Label>
            ))}
          </RadioGroup>
        )}
        {stage === "code" && (
          <form
            id="ts-form"
            noValidate
            className="flex flex-col gap-4"
            onSubmit={(e) => {
              e.preventDefault()
              setTried(true)
              if (err) return
              setStage("secours")
            }}
          >
            {method === "app" && (
              <div className="flex items-center gap-4 rounded-xl border-2 border-dashed border-border p-4">
                <span aria-hidden className="grid size-24 shrink-0 place-items-center rounded-lg bg-muted text-center text-xs text-muted-foreground">QR code</span>
                <p className="text-sm text-muted-foreground">Prototype{NB}: dans le produit, un QR code à scanner avec l’application s’affiche ici, avec la clé à saisir à la main si besoin.</p>
              </div>
            )}
            <Field data-invalid={(tried && !!err) || undefined}>
              <FieldLabel htmlFor="ts-code">{method === "app" ? "Code affiché dans l’application" : "Code reçu par SMS"}</FieldLabel>
              <Input id="ts-code" inputMode="numeric" autoComplete="one-time-code" maxLength={6} className="h-12 text-center text-xl tracking-[0.4em] tabular" value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))} aria-invalid={(tried && !!err) || undefined} />
              {tried && err ? <FieldError>{err}</FieldError> : <FieldDescription>Prototype{NB}: 6 chiffres au choix{NB}; 000000 simule un code faux.</FieldDescription>}
            </Field>
          </form>
        )}
        {stage === "secours" && (
          <ol className="grid grid-cols-2 gap-2 rounded-xl bg-muted p-4 font-mono text-sm tabular">
            {backup.map((c) => <li key={c}>{c}</li>)}
          </ol>
        )}
        <DialogFooter>
          {stage === "choix" && (
            <>
              <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
              <Button onClick={() => setStage("code")}>Continuer</Button>
            </>
          )}
          {stage === "code" && (
            <>
              <Button variant="outline" onClick={() => setStage("choix")}>Retour</Button>
              <Button type="submit" form="ts-form">Vérifier</Button>
            </>
          )}
          {stage === "secours" && (
            <>
              <Button
                variant="outline"
                onClick={() => {
                  void navigator.clipboard?.writeText(backup.join("\n"))
                  toast.success("Codes copiés")
                }}
              >
                Copier les codes
              </Button>
              <Button
                onClick={() => {
                  setProto({ twoStep: method })
                  close(false)
                  toast.success("Validation en deux étapes activée", { description: "Un code vous sera demandé sur chaque nouvel appareil." })
                }}
              >
                J’ai gardé mes codes
              </Button>
            </>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

/* ------------------------------- Section complète ------------------------------- */

// Exemples : la ville suit le pays choisi.
const devicesExample = () => [
  { id: "d1", icon: SmartPhone01Icon, name: "Chrome sur Android", place: shopExample.city, when: "Maintenant", current: true },
  { id: "d2", icon: ComputerIcon, name: "Chrome sur Windows", place: shopExample.city, when: "Hier à 18 h 12", current: false },
  { id: "d3", icon: SmartPhone01Icon, name: "Application Butiki sur Android", place: shopExample.city, when: "Il y a 6 jours", current: false },
]
const activityExample = () => [
  { when: "Aujourd’hui à 08 h 41", what: "Connexion avec Google", where: `Chrome sur Android, ${shopExample.city}`, ok: true },
  { when: "Hier à 18 h 12", what: "Connexion avec Google", where: `Chrome sur Windows, ${shopExample.city}`, ok: true },
  { when: "Lundi à 22 h 05", what: "Tentative refusée (code faux 5 fois)", where: "Appareil inconnu, Lagos", ok: false },
]

export function SecuritySection() {
  const proto = useProto()
  const s = proto.session
  const [twoStep, setTwoStep] = useState(false)
  const [kyc, setKyc] = useState(false)
  const [devices, setDevices] = useState(devicesExample)
  const [off, setOff] = useState(false)
  if (!s) return null
  return (
    <section id="securite" aria-labelledby="sec-title" className="flex scroll-mt-20 flex-col gap-5">
      <div className="flex flex-col gap-1 pt-2">
        <h2 id="sec-title" className="text-lg font-semibold tracking-tight">Sécurité du compte</h2>
        <p className="text-sm text-muted-foreground">Votre compte donne accès à vos ventes et aux coordonnées de vos clients. Protégez-le.</p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Moyens de connexion</CardTitle>
          <CardDescription>Google vérifie votre identité{NB}: Butiki ne connaît jamais votre mot de passe Google.</CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col">
          <Row
            icon={<GLogo />}
            title="Google"
            sub={s.provider === "google" ? s.email ?? "" : "Non relié"}
            right={s.provider === "google" ? <Badge variant="success"><HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} />Relié</Badge> : <div className="w-56"><GoogleButton label="Relier Google" onClick={() => toast("Prototype", { description: "La fenêtre de Google s’ouvrirait ici." })} /></div>}
          />
          <Row icon={<HugeiconsIcon icon={Mail01Icon} strokeWidth={1.8} className="size-5" />} title="E-mail" sub={s.email ?? "Aucun"} right={s.email ? <Badge variant="neutral">Pour les reçus et alertes</Badge> : null} />
          <Row icon={<HugeiconsIcon icon={SmartPhone01Icon} strokeWidth={1.8} className="size-5" />} title="Téléphone" sub={intlPhone(s.phone ?? shopExample.phone)} right={s.phoneVerified ? <Badge variant="success"><HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} />Vérifié</Badge> : <Badge variant="warning">À vérifier</Badge>} />
        </CardContent>
      </Card>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle className="flex flex-wrap items-center gap-2">
              Validation en deux étapes
              {proto.twoStep ? <Badge variant="success">Activée</Badge> : <Badge variant="warning">Désactivée</Badge>}
            </CardTitle>
            <CardDescription>
              {proto.twoStep
                ? proto.twoStep === "app" ? "Par application d’authentification." : "Par SMS."
                : "Obligatoire pour connecter Wave ou la carte. Même si quelqu’un vole votre e-mail, il ne peut pas entrer sans ce code."}
            </CardDescription>
          </CardHeader>
          <CardContent>
            {proto.twoStep ? (
              <Button variant="outline" onClick={() => setOff(true)}>Désactiver</Button>
            ) : (
              <Button onClick={() => setTwoStep(true)}>
                <HugeiconsIcon icon={SecurityCheckIcon} strokeWidth={2} />
                Activer
              </Button>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="flex flex-wrap items-center gap-2">
              Vérification d’identité
              <KycBadge state={proto.kyc} />
            </CardTitle>
            <CardDescription>{KYC_LABEL[proto.kyc].desc}</CardDescription>
          </CardHeader>
          <CardContent>
            {(proto.kyc === "aucune" || proto.kyc === "refusee") && (
              <Button onClick={() => setKyc(true)}>
                <HugeiconsIcon icon={IdentityCardIcon} strokeWidth={2} />
                {proto.kyc === "refusee" ? "Envoyer de nouveaux documents" : "Vérifier mon identité"}
              </Button>
            )}
            {proto.kyc === "examen" && (
              <p className="flex items-center gap-2 text-sm text-muted-foreground">
                <HugeiconsIcon icon={Clock01Icon} strokeWidth={2} className="size-4" />
                Envoyé aujourd’hui. Prototype{NB}: validez-le dans Administration Butiki, Vérifications.
              </p>
            )}
            {proto.kyc === "refusee" && <p className="mt-3 text-sm text-danger">Motif{NB}: photo de la pièce floue, les informations ne sont pas lisibles.</p>}
          </CardContent>
        </Card>
      </div>

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3">
          <CardTitle>Appareils connectés</CardTitle>
          <CardDescription>Vous ne reconnaissez pas un appareil{" "}? Déconnectez-le, puis activez la validation en deux étapes.</CardDescription>
          <CardAction>
            <Button
              size="sm"
              variant="outline"
              disabled={devices.length < 2}
              onClick={() => {
                setDevices((d) => d.filter((x) => x.current))
                toast.success("Les autres appareils sont déconnectés")
              }}
            >
              Déconnecter les autres
            </Button>
          </CardAction>
        </CardHeader>
        <ul className="border-t border-border/70">
          {devices.map((d) => (
            <li key={d.id} className="flex items-center gap-3 border-b border-border/70 px-6 py-3 last:border-0">
              <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-muted">
                <HugeiconsIcon icon={d.icon} strokeWidth={1.8} className="size-5" />
              </span>
              <span className="flex min-w-0 flex-1 flex-col">
                <span className="text-sm font-medium">{d.name}</span>
                <span className="text-xs text-muted-foreground">{d.place}, {d.when.toLowerCase()}</span>
              </span>
              {d.current ? (
                <Badge variant="neutral">Cet appareil</Badge>
              ) : (
                <Button size="sm" variant="ghost" onClick={() => setDevices((x) => x.filter((y) => y.id !== d.id))}>Déconnecter</Button>
              )}
            </li>
          ))}
        </ul>
      </Card>

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-3">
          <CardTitle>Activité de connexion</CardTitle>
          <CardDescription>Chaque connexion depuis un nouvel appareil vous est aussi signalée par SMS et par e-mail.</CardDescription>
        </CardHeader>
        <ul className="border-t border-border/70">
          {activityExample().map((a) => (
            <li key={a.when} className="flex items-start gap-3 border-b border-border/70 px-6 py-3 last:border-0">
              <HugeiconsIcon icon={a.ok ? CheckmarkCircle02Icon : Alert02Icon} strokeWidth={2} className={cn("mt-0.5 size-4 shrink-0", a.ok ? "text-success" : "text-warning")} />
              <span className="flex min-w-0 flex-1 flex-col">
                <span className="text-sm font-medium">{a.what}</span>
                <span className="text-xs text-muted-foreground">{a.where}</span>
              </span>
              <span className="shrink-0 text-xs text-muted-foreground">{a.when}</span>
            </li>
          ))}
        </ul>
      </Card>

      <Card>
        <CardContent className="flex gap-3 text-sm">
          <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0 text-warning" />
          <p className="text-muted-foreground">
            <span className="font-medium text-foreground">Attention aux arnaques.</span> Butiki ne vous demandera jamais, par téléphone, SMS ou WhatsApp, vos codes de connexion, votre code secret Wave ou votre clé API. Les messages de Butiki viennent seulement de l’expéditeur «{NB}BUTIKI{NB}» et des adresses en butiki.ci.
          </p>
        </CardContent>
      </Card>

      <TwoStepDialog open={twoStep} onOpenChange={setTwoStep} />
      <KycDialog open={kyc} onOpenChange={setKyc} />
      <Dialog open={off} onOpenChange={setOff}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Désactiver la validation en deux étapes{" "}?</DialogTitle>
            <DialogDescription>Votre compte sera moins protégé. Wave et la carte seront déconnectés, car ils demandent cette protection.</DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <DialogClose asChild><Button variant="outline">Garder activée</Button></DialogClose>
            <Button
              variant="destructive"
              onClick={() => {
                setProto({ twoStep: null, wave: { connected: false, label: null }, card: { connected: false, label: null } })
                setOff(false)
                toast("Validation en deux étapes désactivée")
              }}
            >
              Désactiver
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </section>
  )
}

function Row({ icon, title, sub, right }: { icon: React.ReactNode; title: string; sub: string; right: React.ReactNode }) {
  return (
    <div className="flex flex-wrap items-center gap-3 border-b border-border/70 py-3 first:pt-0 last:border-0 last:pb-0">
      <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-muted">{icon}</span>
      <span className="flex min-w-0 flex-1 flex-col">
        <span className="text-sm font-medium">{title}</span>
        <span className="truncate text-xs text-muted-foreground">{sub}</span>
      </span>
      {right}
    </div>
  )
}

function GLogo() {
  return (
    <svg viewBox="0 0 48 48" aria-hidden className="size-5">
      <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
      <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
      <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
      <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
    </svg>
  )
}
