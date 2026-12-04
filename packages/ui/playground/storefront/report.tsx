import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { CheckmarkCircle02Icon, Flag02Icon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Field, FieldDescription, FieldError, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { Label } from "../../src/components/ui/label"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Textarea } from "../../src/components/ui/textarea"
import { cn } from "../../src/lib/utils"
import { examplePhone, formatPhone, getCountry, phoneDigits, phoneError } from "../../src/lib/countries"
import { useProto } from "../store"
import { NB, StoreFrame, StoreTitle } from "./frame"

export const REPORT_REASONS = [
  ["non-recu", "J’ai payé mais je n’ai rien reçu"],
  ["different", "Le produit reçu est très différent ou contrefait"],
  ["usurpation", "La boutique se fait passer pour une autre marque ou personne"],
  ["interdit", "Elle vend des produits interdits"],
  ["autre", "Autre problème"],
] as const

/**
 * Signaler une boutique à Butiki (comme le formulaire de Shopify contre les boutiques frauduleuses).
 * Le signalement arrive dans la file de modération de l'administration Butiki.
 */
export function ReportPage() {
  const proto = useProto()
  const [reason, setReason] = useState("")
  const [order, setOrder] = useState("")
  const [phone, setPhone] = useState("")
  const [text, setText] = useState("")
  const [tried, setTried] = useState(false)
  const [sent, setSent] = useState<string | null>(null)
  const errors = {
    reason: !reason ? "Choisissez le problème." : null,
    phone: phoneError(phone),
    text: text.trim().length < 20 ? "Décrivez ce qui s’est passé en quelques phrases (20 caractères au moins)." : null,
  }
  if (sent) {
    return (
      <StoreFrame>
        <div className="mx-auto flex w-full max-w-xl flex-col items-center gap-4 px-5 py-20 text-center">
          <span className="grid size-14 place-items-center rounded-full bg-success-soft text-success">
            <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-7" />
          </span>
          <h1 className="font-display text-2xl font-semibold tracking-tight">Signalement envoyé à Butiki</h1>
          <p className="text-pretty text-muted-foreground">
            Référence <span className="font-medium text-foreground tabular">{sent}</span>. Notre équipe l’examine sous 48{NB}heures et peut suspendre la boutique. Nous vous répondons par SMS.
          </p>
          <p className="rounded-xl bg-muted px-4 py-3 text-left text-sm text-muted-foreground">
            Butiki ne reçoit pas l’argent des achats{NB}: il va directement au vendeur. Si vous avez payé par Wave ou par carte, contactez aussi le service client de Wave ou votre banque, avec la référence du paiement.
          </p>
          <Button asChild variant="outline" className="rounded-full">
            <a href="#/boutique">Retour à la boutique</a>
          </Button>
        </div>
      </StoreFrame>
    )
  }
  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-xl flex-col gap-6 px-5 pt-8 pb-16">
        <div className="flex flex-col gap-2">
          <StoreTitle>Signaler cette boutique</StoreTitle>
          <p className="text-muted-foreground">Votre message va à l’équipe de Butiki, la plateforme qui héberge {proto.shopName}, et pas à la boutique.</p>
        </div>
        <form
          noValidate
          className="flex flex-col gap-5"
          onSubmit={(e) => {
            e.preventDefault()
            setTried(true)
            if (Object.values(errors).some(Boolean)) return
            setSent(`S-${String(Date.now()).slice(-6)}`)
          }}
        >
          <fieldset className="flex flex-col gap-2" aria-invalid={(tried && !!errors.reason) || undefined}>
            <legend className="mb-2 text-sm font-medium">Quel est le problème{" "}?</legend>
            <RadioGroup value={reason} onValueChange={setReason} className="gap-2">
              {REPORT_REASONS.map(([v, l]) => (
                <Label key={v} htmlFor={`rp-${v}`} className={cn("flex min-h-12 cursor-pointer items-center gap-3 rounded-xl bg-card px-4 font-normal shadow-[inset_0_0_0_1px_var(--border)]", reason === v && "shadow-[inset_0_0_0_2px_var(--primary)]")}>
                  <RadioGroupItem id={`rp-${v}`} value={v} />
                  {l}
                </Label>
              ))}
            </RadioGroup>
            {tried && errors.reason && <FieldError>{errors.reason}</FieldError>}
          </fieldset>
          <Field>
            <FieldLabel htmlFor="rp-order">Numéro de commande (facultatif)</FieldLabel>
            <Input id="rp-order" inputMode="numeric" className="h-12 text-base tabular" value={order} onChange={(e) => setOrder(e.target.value.replace(/\D/g, "").slice(0, 8))} />
          </Field>
          <Field data-invalid={(tried && !!errors.phone) || undefined}>
            <FieldLabel htmlFor="rp-phone">Votre numéro, pour vous répondre</FieldLabel>
            <div className="flex gap-2">
              <span className="inline-flex h-12 items-center rounded-lg bg-secondary px-3 text-base tabular">+{getCountry().dial}</span>
              <Input id="rp-phone" type="tel" inputMode="tel" autoComplete="tel-national" className="h-12 text-base tabular" placeholder={formatPhone(examplePhone())} value={formatPhone(phone)} onChange={(e) => setPhone(phoneDigits(e.target.value))} aria-invalid={(tried && !!errors.phone) || undefined} />
            </div>
            {tried && errors.phone && <FieldError>{errors.phone}</FieldError>}
          </Field>
          <Field data-invalid={(tried && !!errors.text) || undefined}>
            <FieldLabel htmlFor="rp-text">Ce qui s’est passé</FieldLabel>
            <Textarea id="rp-text" rows={5} maxLength={1000} value={text} onChange={(e) => setText(e.target.value)} aria-invalid={(tried && !!errors.text) || undefined} />
            {tried && errors.text ? <FieldError>{errors.text}</FieldError> : <FieldDescription>Dates, montants, échanges avec le vendeur. Ne donnez jamais vos codes Wave.</FieldDescription>}
          </Field>
          <Button type="submit" size="lg" className="h-12 rounded-full text-base">
            <HugeiconsIcon icon={Flag02Icon} strokeWidth={2} />
            Envoyer le signalement
          </Button>
        </form>
      </div>
    </StoreFrame>
  )
}
