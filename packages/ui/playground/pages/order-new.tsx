import { useState } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Delete02Icon, PlusSignIcon } from "@hugeicons/core-free-icons"
import { toast } from "sonner"

import { Button } from "../../src/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "../../src/components/ui/card"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Select, SelectContent, SelectGroup, SelectItem, SelectLabel, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Label } from "../../src/components/ui/label"
import { PageHeader } from "../../src/components/commerce"
import { cn, formatFCFA } from "../../src/lib/utils"
import { products, shippingFor } from "../data"
import { useProto } from "../store"
import { ExampleNotice, Thumb } from "./shared"
import { formatPhone, getCountry, phoneDigits, phoneError } from "../../src/lib/countries"

const NB = " "
const sellable = products.filter((p) => p.status === "actif" && p.stock > 0)
type Line = { productId: string; variant: string; qty: number }

const variantsOf = (id: string) => {
  const p = products.find((x) => x.id === id)!
  return p.options.reduce<string[]>((acc, o) => acc.flatMap((a) => o.values.map((v) => (a ? `${a}, ${v}` : v))), [""]).filter(Boolean)
}

/** Créer une commande à la main : pour les ventes prises par téléphone ou WhatsApp. */
export function OrderNewPage() {
  const proto = useProto()
  const [name, setName] = useState("")
  const [phone, setPhone] = useState("")
  const [lines, setLines] = useState<Line[]>([])
  const [mode, setMode] = useState<"livraison" | "retrait">("livraison")
  const [city, setCity] = useState("")
  const [payment, setPayment] = useState<"a_la_livraison" | "deja_paye">("a_la_livraison")
  const [tried, setTried] = useState(false)

  const subtotal = lines.reduce((s, l) => s + products.find((p) => p.id === l.productId)!.price * l.qty, 0)
  const shipping = mode === "retrait" ? 0 : city ? shippingFor(subtotal, city, proto.zones, proto.freeFrom) : null
  const digits = phone.replace(/\D/g, "")
  const errors = {
    name: name.trim().length < 2 ? "Indiquez le nom du client." : null,
    phone: phoneError(digits),
    lines: lines.length === 0 ? "Ajoutez au moins un produit." : null,
    city: mode === "livraison" && !city ? "Choisissez la commune de livraison." : null,
  }
  const addLine = (id: string) => {
    const v = variantsOf(id)
    setLines((ls) => [...ls, { productId: id, variant: v[0] ?? "", qty: 1 }])
  }

  return (
    <form
      noValidate
      className="flex flex-col gap-5"
      onSubmit={(e) => {
        e.preventDefault()
        setTried(true)
        if (Object.values(errors).some(Boolean)) {
          toast.error("La commande n’est pas créée", { description: "Corrigez les champs signalés en rouge." })
          return
        }
        toast.success("Commande créée", {
          description: payment === "a_la_livraison" ? "Le client reçoit un SMS avec le lien de suivi." : "Marquée payée. Le client reçoit un SMS avec le lien de suivi.",
        })
        window.location.hash = "/commandes"
      }}
    >
      <ExampleNotice />
      <PageHeader back={{ href: "#/commandes", label: "Retour aux commandes" }} title="Créer une commande" />
      <p className="-mt-2 max-w-2xl text-sm text-muted-foreground">Pour une vente prise par téléphone ou sur WhatsApp. Le stock est mis à jour et le client reçoit le lien de suivi.</p>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="flex min-w-0 flex-col gap-5">
          <Card>
            <CardHeader>
              <CardTitle>Produits</CardTitle>
            </CardHeader>
            <CardContent className="flex flex-col gap-3">
              {lines.map((l, i) => {
                const p = products.find((x) => x.id === l.productId)!
                const vs = variantsOf(p.id)
                return (
                  <div key={i} className="flex flex-wrap items-center gap-3 rounded-xl border border-border/70 p-3">
                    <Thumb src={p.images[0]?.src} className="size-12" />
                    <div className="flex min-w-0 flex-1 flex-col gap-1">
                      <span className="truncate font-medium">{p.name}</span>
                      <span className="text-sm text-muted-foreground tabular">{formatFCFA(p.price)}</span>
                    </div>
                    {vs.length > 0 && (
                      <Select value={l.variant} onValueChange={(v) => setLines((ls) => ls.map((x, j) => (j === i ? { ...x, variant: v } : x)))}>
                        <SelectTrigger className="w-full sm:w-48" aria-label={`Variante de ${p.name}`}><SelectValue /></SelectTrigger>
                        <SelectContent>
                          {vs.map((v) => <SelectItem key={v} value={v}>{v}</SelectItem>)}
                        </SelectContent>
                      </Select>
                    )}
                    <Input
                      aria-label={`Quantité de ${p.name}`}
                      inputMode="numeric"
                      className="w-20 text-center tabular"
                      value={String(l.qty)}
                      onChange={(e) => {
                        const q = Math.min(p.stock, Math.max(1, Number(e.target.value.replace(/\D/g, "")) || 1))
                        setLines((ls) => ls.map((x, j) => (j === i ? { ...x, qty: q } : x)))
                      }}
                    />
                    <Button type="button" variant="ghost" size="icon" className="size-11 md:size-9" aria-label={`Retirer ${p.name}`} onClick={() => setLines((ls) => ls.filter((_, j) => j !== i))}>
                      <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                    </Button>
                  </div>
                )
              })}
              <Select value="" onValueChange={addLine}>
                <SelectTrigger className={cn("w-full sm:w-72", tried && errors.lines && "border-danger")} aria-label="Ajouter un produit" aria-invalid={(tried && !!errors.lines) || undefined}>
                  <span className="flex items-center gap-2 text-muted-foreground">
                    <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} className="size-4" />
                    Ajouter un produit
                  </span>
                </SelectTrigger>
                <SelectContent>
                  {sellable.map((p) => (
                    <SelectItem key={p.id} value={p.id}>
                      {p.name}, {formatFCFA(p.price)}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
              {tried && errors.lines && <p className="text-sm text-danger">{errors.lines}</p>}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Client</CardTitle>
              <CardDescription>S’il a déjà commandé, son historique est complété.</CardDescription>
            </CardHeader>
            <CardContent>
              <FieldGroup className="grid gap-4 md:grid-cols-2">
                <Field data-invalid={(tried && !!errors.name) || undefined}>
                  <FieldLabel htmlFor="on-name">Nom</FieldLabel>
                  <Input id="on-name" value={name} onChange={(e) => setName(e.target.value)} aria-invalid={(tried && !!errors.name) || undefined} />
                  {tried && errors.name && <FieldError>{errors.name}</FieldError>}
                </Field>
                <Field data-invalid={(tried && !!errors.phone) || undefined}>
                  <FieldLabel htmlFor="on-phone">Téléphone</FieldLabel>
                  <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                    <InputGroupAddon><InputGroupText>+{getCountry().dial}</InputGroupText></InputGroupAddon>
                    <InputGroupInput id="on-phone" type="tel" inputMode="numeric" className="tabular" value={formatPhone(digits)} onChange={(e) => setPhone(phoneDigits(e.target.value))} aria-invalid={(tried && !!errors.phone) || undefined} />
                  </InputGroup>
                  {tried && errors.phone && <FieldError>{errors.phone}</FieldError>}
                </Field>
              </FieldGroup>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Livraison et paiement</CardTitle>
            </CardHeader>
            <CardContent className="flex flex-col gap-5">
              <RadioGroup value={mode} onValueChange={(v) => setMode(v as typeof mode)} aria-label="Mode de réception" className="grid gap-2 sm:grid-cols-2">
                {([
                  ["livraison", "Livraison à domicile"],
                  ["retrait", "Retrait à la boutique"],
                ] as const).map(([v, t]) => (
                  <Label key={v} htmlFor={`on-mode-${v}`} className={cn("flex min-h-12 cursor-pointer items-center gap-3 rounded-xl px-4 font-normal shadow-[inset_0_0_0_1px_var(--border)]", mode === v && "shadow-[inset_0_0_0_2px_var(--primary)]")}>
                    <RadioGroupItem value={v} id={`on-mode-${v}`} />
                    {t}
                  </Label>
                ))}
              </RadioGroup>
              {mode === "livraison" && (
                <Field data-invalid={(tried && !!errors.city) || undefined}>
                  <FieldLabel htmlFor="on-city">Commune</FieldLabel>
                  <Select value={city} onValueChange={setCity}>
                    <SelectTrigger id="on-city" className="w-full sm:w-72" aria-invalid={(tried && !!errors.city) || undefined}><SelectValue placeholder="Choisir" /></SelectTrigger>
                    <SelectContent>
                      {proto.zones.map((z) => (
                        <SelectGroup key={z.id}>
                          <SelectLabel>{z.name}, {formatFCFA(z.fee)}</SelectLabel>
                          {z.areas.map((a) => <SelectItem key={a} value={a}>{a}</SelectItem>)}
                        </SelectGroup>
                      ))}
                    </SelectContent>
                  </Select>
                  {tried && errors.city && <FieldError>{errors.city}</FieldError>}
                </Field>
              )}
              <fieldset className="flex flex-col gap-2">
                <legend className="mb-2 text-sm font-medium">Paiement</legend>
                <RadioGroup value={payment} onValueChange={(v) => setPayment(v as typeof payment)} className="gap-2">
                  {([
                    ["a_la_livraison", "À payer à la livraison", "Le livreur encaisse."],
                    ["deja_paye", "Déjà payé", "Par Wave ou en espèces, directement à vous."],
                  ] as const).map(([v, t, d]) => (
                    <Label key={v} htmlFor={`on-pay-${v}`} className={cn("flex cursor-pointer items-center gap-3 rounded-xl p-3.5 font-normal shadow-[inset_0_0_0_1px_var(--border)]", payment === v && "shadow-[inset_0_0_0_2px_var(--primary)]")}>
                      <RadioGroupItem value={v} id={`on-pay-${v}`} />
                      <span className="flex flex-col">
                        <span className="text-sm font-medium">{t}</span>
                        <span className="text-[13px] text-muted-foreground">{d}</span>
                      </span>
                    </Label>
                  ))}
                </RadioGroup>
              </fieldset>
            </CardContent>
          </Card>
        </div>

        <Card className="h-fit lg:sticky lg:top-24">
          <CardHeader>
            <CardTitle>Récapitulatif</CardTitle>
          </CardHeader>
          <CardContent className="flex flex-col gap-4">
            <dl className="flex flex-col gap-2 text-sm">
              <div className="flex justify-between"><dt className="text-muted-foreground">Articles</dt><dd className="tabular">{formatFCFA(subtotal)}</dd></div>
              <div className="flex justify-between">
                <dt className="text-muted-foreground">Livraison</dt>
                <dd className="tabular">{mode === "retrait" ? "Retrait gratuit" : shipping == null ? "Selon la commune" : shipping === 0 ? "Offerte" : formatFCFA(shipping)}</dd>
              </div>
              <div className="flex items-baseline justify-between border-t border-border/70 pt-3">
                <dt className="font-medium">Total</dt>
                <dd className="text-xl font-semibold tabular">{formatFCFA(subtotal + (shipping ?? 0))}</dd>
              </div>
            </dl>
            <Button type="submit" size="lg">Créer la commande</Button>
            <FieldDescription>Prototype{NB}: la commande n’est pas ajoutée à la liste d’exemple.</FieldDescription>
          </CardContent>
        </Card>
      </div>
    </form>
  )
}
