import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { CheckmarkCircle02Icon, LegalDocument01Icon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Badge } from "../../src/components/ui/badge"
import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Field, FieldDescription, FieldError, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { Label } from "../../src/components/ui/label"
import { Switch } from "../../src/components/ui/switch"
import { emailError } from "./auth"
import { formatPhone, getCountry, phoneDigits, phoneError } from "../../src/lib/countries"
import { shopExample } from "../data"
import { setProto, useProto, type SellerLegal } from "../store"

const NB = " "

/** Les informations légales sont complètes : nom, adresse, e-mail et téléphone (art. 5). */
export const legalComplete = (l: SellerLegal | null) => !!l && !!l.name.trim() && !!l.address.trim() && !!l.email.trim() && !!l.phone

/**
 * Informations légales du vendeur, affichées dans « Conditions de vente » de la boutique.
 * Loi ivoirienne n° 2013-546 du 30 juillet 2013 : art. 5 (identité du vendeur) et art. 6 (prix, taxes, livraison).
 */
export function LegalInfoCard() {
  const proto = useProto()
  const [v, setV] = useState<SellerLegal>(
    proto.legal ?? { name: "", address: shopExample.address, email: proto.session?.email ?? "", phone: proto.session?.phone ?? shopExample.phone, rccm: "", ncc: "", capital: "", taxesIncluded: true },
  )
  const [tried, setTried] = useState(false)
  const set = (p: Partial<SellerLegal>) => setV((x) => ({ ...x, ...p }))
  const errors = {
    name: v.name.trim().length < 2 ? "Indiquez votre nom ou celui de votre entreprise." : null,
    address: v.address.trim().length < 5 ? "Indiquez une adresse où l’on peut vous joindre." : null,
    email: emailError(v.email),
    phone: phoneError(v.phone),
  }
  return (
    <Card id="informations-legales" className="scroll-mt-20">
      <CardHeader>
        <CardTitle className="flex flex-wrap items-center gap-2">
          <HugeiconsIcon icon={LegalDocument01Icon} strokeWidth={1.8} className="size-5" />
          Informations légales du vendeur
          {legalComplete(proto.legal) ? (
            <Badge variant="success"><HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} />Complètes</Badge>
          ) : (
            <Badge variant="warning">À compléter avant de publier</Badge>
          )}
        </CardTitle>
        <CardDescription>
          La loi sur les transactions électroniques (n°{NB}2013-546, article{NB}5) oblige tout vendeur en ligne à donner à ses clients un accès simple et permanent à son identité. Elles s’affichent dans la page «{NB}Conditions de vente{NB}» de votre boutique.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form
          noValidate
          className="grid gap-4 md:grid-cols-2"
          onSubmit={(e) => {
            e.preventDefault()
            setTried(true)
            if (Object.values(errors).some(Boolean)) return
            setProto({ legal: { ...v, name: v.name.trim(), address: v.address.trim(), email: v.email.trim() } })
            toast.success("Informations légales enregistrées", { description: "Elles apparaissent dans les conditions de vente de la boutique." })
          }}
        >
          <Field data-invalid={(tried && !!errors.name) || undefined}>
            <FieldLabel htmlFor="lg-name">Nom ou raison sociale</FieldLabel>
            <Input id="lg-name" autoComplete="organization" value={v.name} onChange={(e) => set({ name: e.target.value })} aria-invalid={(tried && !!errors.name) || undefined} placeholder="Ex. : Awa Koné, ou Chez Awa SARL" />
            {tried && errors.name && <FieldError>{errors.name}</FieldError>}
          </Field>
          <Field data-invalid={(tried && !!errors.address) || undefined}>
            <FieldLabel htmlFor="lg-address">Adresse complète</FieldLabel>
            <Input id="lg-address" autoComplete="street-address" value={v.address} onChange={(e) => set({ address: e.target.value })} aria-invalid={(tried && !!errors.address) || undefined} />
            {tried && errors.address && <FieldError>{errors.address}</FieldError>}
          </Field>
          <Field data-invalid={(tried && !!errors.email) || undefined}>
            <FieldLabel htmlFor="lg-email">E-mail de contact</FieldLabel>
            <Input id="lg-email" type="email" autoComplete="email" value={v.email} onChange={(e) => set({ email: e.target.value })} aria-invalid={(tried && !!errors.email) || undefined} />
            {tried && errors.email && <FieldError>{errors.email}</FieldError>}
          </Field>
          <Field data-invalid={(tried && !!errors.phone) || undefined}>
            <FieldLabel htmlFor="lg-phone">Téléphone</FieldLabel>
            <div className="flex gap-2">
              <span className="inline-flex h-9 items-center rounded-lg bg-secondary px-3 text-sm tabular">+{getCountry().dial}</span>
              <Input id="lg-phone" type="tel" inputMode="tel" className="tabular" value={formatPhone(v.phone)} onChange={(e) => set({ phone: phoneDigits(e.target.value) })} aria-invalid={(tried && !!errors.phone) || undefined} />
            </div>
            {tried && errors.phone && <FieldError>{errors.phone}</FieldError>}
          </Field>
          <div className="flex flex-col gap-1 border-t border-border/70 pt-4 md:col-span-2">
            <p className="text-sm font-medium">Si votre activité est une entreprise immatriculée</p>
            <p className="text-sm text-muted-foreground">Facultatif pour un commerçant non immatriculé. Obligatoire sinon.</p>
          </div>
          <Field>
            <FieldLabel htmlFor="lg-rccm">Numéro RCCM</FieldLabel>
            <Input id="lg-rccm" value={v.rccm} onChange={(e) => set({ rccm: e.target.value })} placeholder="Ex. : CI-ABJ-2024-B-12345" />
          </Field>
          <Field>
            <FieldLabel htmlFor="lg-ncc">Numéro de compte contribuable</FieldLabel>
            <Input id="lg-ncc" value={v.ncc} onChange={(e) => set({ ncc: e.target.value })} />
            <FieldDescription>Si vous êtes assujetti à la TVA.</FieldDescription>
          </Field>
          <Field>
            <FieldLabel htmlFor="lg-capital">Capital social</FieldLabel>
            <Input id="lg-capital" value={v.capital} onChange={(e) => set({ capital: e.target.value })} placeholder={`Ex. : 1 000 000 ${getCountry().currencyLabel}`} />
          </Field>
          <div className="flex min-h-11 items-center justify-between gap-3 rounded-lg bg-muted/60 px-3 md:self-end">
            <Label htmlFor="lg-taxes" className="flex flex-col items-start gap-0.5 font-normal">
              <span className="text-sm font-medium">Mes prix incluent les taxes</span>
              <span className="text-xs text-muted-foreground">Indiqué à côté de chaque prix (article{NB}6).</span>
            </Label>
            <Switch id="lg-taxes" checked={v.taxesIncluded} onCheckedChange={(c) => set({ taxesIncluded: c })} />
          </div>
          <div className="md:col-span-2">
            <Button type="submit">Enregistrer</Button>
          </div>
        </form>
      </CardContent>
    </Card>
  )
}

/** Acceptation des conditions d'utilisation, avec sa trace (article 36 : signature électronique simple). */
export function TermsCard() {
  const { termsAccepted } = useProto()
  return (
    <Card>
      <CardHeader>
        <CardTitle>Conditions d’utilisation acceptées</CardTitle>
        <CardDescription>
          {termsAccepted
            ? `Version ${termsAccepted.version}, acceptée le ${termsAccepted.at} avec votre ${termsAccepted.via}. Cette acceptation vaut signature électronique (loi n° 2013-546, article 36).`
            : "Pas encore acceptées."}
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-wrap gap-2">
        <Button asChild variant="outline" size="sm"><a href="#/site/cgu">Lire les conditions</a></Button>
        <Button variant="ghost" size="sm" onClick={() => toast("Prototype", { description: "Une copie au format PDF serait envoyée par e-mail. Vous pouvez aussi demander une version papier à signer (article 39)." })}>
          Recevoir une copie
        </Button>
      </CardContent>
    </Card>
  )
}
