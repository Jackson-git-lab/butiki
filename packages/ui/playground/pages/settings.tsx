import { useEffect, useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Delete02Icon, LockIcon, UserAdd01Icon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "../../src/components/ui/dialog"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Switch } from "../../src/components/ui/switch"
import { PageHeader } from "../../src/components/commerce"
import { shopExample } from "../data"
import { setProto, useProto } from "../store"
import { ExampleNotice } from "./shared"
import { SecuritySection } from "./security"
import { LegalInfoCard, TermsCard } from "./legal-info"
import { formatPhone, getCountry, intlPhone, phoneError } from "../../src/lib/countries"

const spaced = (v: string) => formatPhone(v)

/** Paramètres : boutique, notifications, équipe (offres Pro et Business), compte. */
export function SettingsPage() {
  const proto = useProto()
  const [name, setName] = useState(proto.shopName)
  const [invite, setInvite] = useState(false)
  // « Sécurité du compte » depuis le menu du compte : on fait défiler jusqu'à la section.
  useEffect(() => {
    const tab = new URLSearchParams(window.location.hash.split("?")[1] ?? "").get("onglet")
    const id = tab === "securite" ? "securite" : tab === "legal" ? "informations-legales" : null
    if (!id) return
    const t = window.setTimeout(() => document.getElementById(id)?.scrollIntoView({ block: "start" }), 60)
    return () => window.clearTimeout(t)
  }, [])
  const teamAllowed = proto.plan === "pro" || proto.plan === "business" || proto.plan === null
  const seats = proto.plan === "business" ? 10 : 3
  const employees = proto.team.filter((m) => m.role === "Employé").length
  const notif = [
    { id: "n-order", label: "Nouvelle commande", desc: "Par SMS, dès qu’un client commande.", on: true },
    { id: "n-paid", label: "Paiement reçu", desc: "Par SMS, quand Wave ou la carte confirme.", on: true },
    { id: "n-stock", label: "Stock bas", desc: "Quand un produit passe sous son seuil d’alerte.", on: true },
    { id: "n-wa", label: "Notifications WhatsApp", desc: "Les mêmes alertes, sur WhatsApp. Offre Pro.", on: false, pro: true },
  ]

  return (
    <div className="flex flex-col gap-5">
      <ExampleNotice />
      <PageHeader title="Paramètres" />

      <Card>
        <CardHeader>
          <CardTitle>Boutique</CardTitle>
        </CardHeader>
        <CardContent>
          <form
            noValidate
            className="grid gap-4 md:grid-cols-2"
            onSubmit={(e) => {
              e.preventDefault()
              if (!name.trim()) return
              setProto({ shopName: name.trim() })
              toast.success("Paramètres enregistrés")
            }}
          >
            <Field>
              <FieldLabel htmlFor="st-name">Nom de la boutique</FieldLabel>
              <Input id="st-name" value={name} onChange={(e) => setName(e.target.value)} />
            </Field>
            <Field>
              <FieldLabel htmlFor="st-cat">Catégorie</FieldLabel>
              <Select defaultValue="mode">
                <SelectTrigger id="st-cat" className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="mode">Mode et accessoires</SelectItem>
                  <SelectItem value="beaute">Beauté et bien-être</SelectItem>
                  <SelectItem value="alimentation">Alimentation</SelectItem>
                  <SelectItem value="artisanat">Artisanat</SelectItem>
                  <SelectItem value="autre">Autre</SelectItem>
                </SelectContent>
              </Select>
            </Field>
            <Field>
              <FieldLabel htmlFor="st-currency">Pays et monnaie</FieldLabel>
              <Input id="st-currency" value={`${getCountry().name}, ${getCountry().currencyLabel}`} readOnly aria-readonly className="text-muted-foreground" />
              <FieldDescription>Choisi à la création. Pour changer de pays, contactez l’assistance.</FieldDescription>
            </Field>
            <AdminLanguageField />
            <Field>
              <FieldLabel htmlFor="st-email">E-mail pour les factures</FieldLabel>
              <Input id="st-email" type="email" autoComplete="email" placeholder="Facultatif" />
            </Field>
            <div className="md:col-span-2">
              <Button type="submit">Enregistrer</Button>
            </div>
          </form>
        </CardContent>
      </Card>

      <LegalInfoCard />

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-4">
          <CardTitle>Notifications</CardTitle>
          <CardDescription>
            Ce que Butiki vous envoie sur votre téléphone. <a href="#/messages" className="inline-flex min-h-6 items-center font-medium text-primary-ink underline-offset-2 hover:underline">Voir tous les messages</a>
          </CardDescription>
        </CardHeader>
        <ul className="border-t border-border/70">
          {notif.map((n) => (
            <li key={n.id} className="flex items-center justify-between gap-4 border-b border-border/70 px-6 py-4 last:border-0">
              <label htmlFor={n.id} className="flex flex-col gap-0.5">
                <span className="flex items-center gap-2 text-sm font-medium">
                  {n.label}
                  {n.pro && <Badge variant="neutral"><HugeiconsIcon icon={LockIcon} strokeWidth={2} />Pro</Badge>}
                </span>
                <span className="text-sm text-muted-foreground">{n.desc}</span>
              </label>
              <Switch id={n.id} defaultChecked={n.on} disabled={n.pro && proto.plan === "essentiel"} />
            </li>
          ))}
        </ul>
      </Card>

      <Card className="gap-0 pb-0">
        <CardHeader className="pb-4">
          <CardTitle className="flex flex-wrap items-center gap-2">
            Équipe
            <Badge variant="neutral">Offres Pro et Business</Badge>
          </CardTitle>
          <CardDescription>
            Un employé gère les produits et les commandes. Il n’a pas accès aux paiements ni à la facturation.
            {teamAllowed && ` ${employees} sur ${seats} employés.`}
          </CardDescription>
          {teamAllowed && (
            <CardAction>
              <Button variant="outline" onClick={() => setInvite(true)} disabled={employees >= seats}>
                <HugeiconsIcon icon={UserAdd01Icon} strokeWidth={2} />
                <span className="hidden sm:inline">Inviter un employé</span>
                <span className="sm:hidden">Inviter</span>
              </Button>
            </CardAction>
          )}
        </CardHeader>
        <ul className="border-t border-border/70">
          {proto.team.map((m) => (
            <li key={m.phone} className="flex items-center gap-3 border-b border-border/70 px-6 py-4 last:border-0">
              <span aria-hidden className="grid size-10 shrink-0 place-items-center rounded-full bg-secondary text-sm font-semibold">
                {m.name.split(/\s+/).map((w) => w[0]).join("").slice(0, 2).toUpperCase()}
              </span>
              <span className="flex min-w-0 flex-1 flex-col">
                <span className="truncate font-medium">{m.name}</span>
                <span className="text-sm text-muted-foreground tabular">{intlPhone(m.phone)}</span>
              </span>
              {m.status === "invité" ? <Badge variant="info">Invitation envoyée</Badge> : <Badge variant="neutral">{m.role}</Badge>}
              {m.role === "Employé" && (
                <Button
                  variant="ghost"
                  size="icon"
                  className="size-9"
                  aria-label={`Retirer ${m.name} de l’équipe`}
                  onClick={() => {
                    setProto({ team: proto.team.filter((x) => x.phone !== m.phone) })
                    toast(`${m.name} retiré de l’équipe`, { description: "Son accès est coupé immédiatement." })
                  }}
                >
                  <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                </Button>
              )}
            </li>
          ))}
        </ul>
        {!teamAllowed && (
          <p className="border-t border-border/70 px-6 py-4 text-sm text-muted-foreground">
            Passez à l’offre Pro pour inviter jusqu’à 3 employés. <a href="#/offres" className="font-medium text-primary-ink underline-offset-2 hover:underline">Voir les offres</a>
          </p>
        )}
      </Card>

      <TermsCard />

      <SecuritySection />

      <Card>
        <CardContent className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex flex-col text-sm">
            <span className="font-medium">{proto.session?.name || "Commerçant exemple"}, propriétaire</span>
            <span className="text-muted-foreground">{proto.session?.email ?? intlPhone(shopExample.phone)}</span>
          </div>
          <Button
            variant="outline"
            onClick={() => {
              setProto({ session: null })
              window.location.hash = "/connexion"
            }}
          >
            Se déconnecter
          </Button>
        </CardContent>
      </Card>

      <InviteDialog open={invite} onOpenChange={setInvite} />
    </div>
  )
}

function InviteDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const proto = useProto()
  const [name, setName] = useState("")
  const [phone, setPhone] = useState("")
  const [tried, setTried] = useState(false)
  const digits = phone.replace(/\D/g, "")
  const errors = {
    name: name.trim().length < 2 ? "Indiquez le nom de l’employé." : null,
    phone: phoneError(digits) ? phoneError(digits) : proto.team.some((m) => m.phone.replace(/\D/g, "") === digits) ? "Ce numéro fait déjà partie de l’équipe." : null,
  }
  return (
    <Dialog
      open={open}
      onOpenChange={(o) => {
        onOpenChange(o)
        if (!o) {
          setName("")
          setPhone("")
          setTried(false)
        }
      }}
    >
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>Inviter un employé</DialogTitle>
          <DialogDescription>Il reçoit un SMS avec un lien pour se connecter. Il pourra gérer les produits et les commandes.</DialogDescription>
        </DialogHeader>
        <form
          id="invite-form"
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            setTried(true)
            if (errors.name || errors.phone) return
            setProto({ team: [...proto.team, { name: name.trim(), phone: spaced(digits), role: "Employé", status: "invité" }] })
            toast.success("Invitation envoyée", { description: `SMS envoyé au ${intlPhone(digits)}.` })
            onOpenChange(false)
            setName("")
            setPhone("")
            setTried(false)
          }}
        >
          <FieldGroup className="gap-4">
            <Field data-invalid={(tried && !!errors.name) || undefined}>
              <FieldLabel htmlFor="inv-name">Nom</FieldLabel>
              <Input id="inv-name" value={name} onChange={(e) => setName(e.target.value)} aria-invalid={(tried && !!errors.name) || undefined} />
              {tried && errors.name && <FieldError>{errors.name}</FieldError>}
            </Field>
            <Field data-invalid={(tried && !!errors.phone) || undefined}>
              <FieldLabel htmlFor="inv-phone">Téléphone</FieldLabel>
              <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                <InputGroupAddon><InputGroupText>+{getCountry().dial}</InputGroupText></InputGroupAddon>
                <InputGroupInput id="inv-phone" type="tel" inputMode="numeric" className="tabular" value={spaced(phone)} onChange={(e) => setPhone(e.target.value)} aria-invalid={(tried && !!errors.phone) || undefined} />
              </InputGroup>
              {tried && errors.phone && <FieldError>{errors.phone}</FieldError>}
            </Field>
          </FieldGroup>
        </form>
        <DialogFooter>
          <DialogClose asChild><Button variant="outline">Annuler</Button></DialogClose>
          <Button type="submit" form="invite-form">Envoyer l’invitation</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

/** Langue de l'espace commerçant. Les noms de langue restent dans leur propre langue. */
function AdminLanguageField() {
  const proto = useProto()
  const lang = proto.adminLang ?? getCountry().lang ?? "fr"
  return (
    <Field>
      <FieldLabel id="st-lang">Langue de l’espace commerçant</FieldLabel>
      <div role="radiogroup" aria-labelledby="st-lang" className="grid h-10 grid-cols-2 gap-1 rounded-xl bg-muted p-1">
        {([["fr", "Français"], ["en", "English"]] as const).map(([k, label]) => (
          <button
            key={k}
            type="button"
            role="radio"
            lang={k}
            data-no-translate=""
            aria-checked={lang === k}
            onClick={() => setProto({ adminLang: k })}
            className={"rounded-lg text-sm font-medium transition-colors outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50 active:scale-[0.98] " + (lang === k ? "bg-card shadow-sm" : "text-muted-foreground hover:text-foreground")}
          >
            {label}
          </button>
        ))}
      </div>
      <FieldDescription>La langue de vos écrans. Votre boutique a son propre réglage.</FieldDescription>
    </Field>
  )
}
