import { useState, type ReactNode } from "react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Alert02Icon, CreditCardIcon, Money03Icon, Wallet01Icon } from "@hugeicons/core-free-icons"

import { Button } from "../../src/components/ui/button"
import { Label } from "../../src/components/ui/label"
import { Checkbox } from "../../src/components/ui/checkbox"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "../../src/components/ui/field"
import { Input } from "../../src/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "../../src/components/ui/input-group"
import { RadioGroup, RadioGroupItem } from "../../src/components/ui/radio-group"
import { Select, SelectContent, SelectGroup, SelectItem, SelectLabel, SelectTrigger, SelectValue } from "../../src/components/ui/select"
import { Textarea } from "../../src/components/ui/textarea"
import { cn, formatFCFA } from "../../src/lib/utils"
import { shopExample, zoneOf } from "../data"
import { setProto, useProto, type Delivery, type PayMethod } from "../store"
import { cartSubtotal, optionText, productOf } from "./cart"
import { useTotals } from "./lib"
import { NB, StoreFrame, StoreTitle, useOnline } from "./frame"
import { formatPhone, getCountry, intlPhone, phoneDigits, phoneError } from "../../src/lib/countries"


/** Étapes de l'achat : 3 écrans au plus (A.7). */
function Steps({ current }: { current: 1 | 2 | 3 }) {
  const steps = ["Livraison", "Paiement", "Confirmation"]
  return (
    <ol className="flex items-center gap-2 text-sm" aria-label="Étapes de la commande">
      {steps.map((s, i) => {
        const n = i + 1
        const state = n < current ? "done" : n === current ? "current" : "todo"
        return (
          <li key={s} aria-current={state === "current" ? "step" : undefined} className="flex items-center gap-2">
            <span
              className={cn(
                "grid size-6 place-items-center rounded-full text-xs font-semibold tabular",
                state === "todo" ? "bg-muted text-muted-foreground" : "bg-primary text-primary-foreground",
              )}
            >
              {n}
            </span>
            <span className={cn(state === "current" ? "font-medium" : "text-muted-foreground", state !== "current" && "hidden sm:inline")}>{s}</span>
            {n < steps.length && <span aria-hidden className="mx-1 h-px w-5 bg-border sm:w-8" />}
          </li>
        )
      })}
    </ol>
  )
}

function NoCart() {
  return (
    <div className="flex flex-col items-center gap-3 rounded-3xl bg-card px-6 py-16 text-center shadow-card">
      <p className="text-lg font-medium">Votre panier est vide</p>
      <Button asChild className="h-11 rounded-full px-6">
        <a href="#/boutique">Voir les produits</a>
      </Button>
    </div>
  )
}

/** Récapitulatif de la commande, à droite sur ordinateur, en haut sur mobile. */
export function Summary({ delivery, children }: { delivery: Delivery | null; children?: ReactNode }) {
  const { cart } = useProto()
  const t = useTotals(delivery)
  const shipping = t.shipping
  return (
    <section aria-label="Récapitulatif de la commande" className="flex flex-col gap-4 rounded-2xl bg-card p-5 shadow-card">
      <ul className="flex flex-col gap-3">
        {cart.map((l) => {
          const p = productOf(l)
          return (
            <li key={l.key} className="flex items-center gap-3 text-sm">
              <span className="relative shrink-0">
                <img src={p.images[0]?.src} alt="" width={48} height={48} className="size-12 rounded-lg bg-muted object-cover" />
                <span className="absolute -top-1.5 -right-1.5 grid h-5 min-w-5 place-items-center rounded-full bg-foreground px-1 text-[11px] font-semibold text-background tabular">
                  <span className="sr-only">Quantité{NB}: </span>{l.qty}
                </span>
              </span>
              <span className="min-w-0 flex-1">
                <span className="block truncate font-medium">{p.name}</span>
                {optionText(l) && <span className="block truncate text-muted-foreground">{optionText(l)}</span>}
              </span>
              <span className="tabular">{formatFCFA(p.price * l.qty)}</span>
            </li>
          )
        })}
      </ul>
      <dl className="flex flex-col gap-2 border-t border-border/70 pt-3 text-sm">
        <div className="flex justify-between">
          <dt className="text-muted-foreground">Articles</dt>
          <dd className="tabular">{formatFCFA(t.subtotal)}</dd>
        </div>
        <div className="flex justify-between">
          <dt className="text-muted-foreground">Livraison</dt>
          <dd className="tabular">
            {shipping == null ? "Selon la commune" : delivery?.mode === "retrait" ? "Retrait gratuit" : shipping === 0 ? "Offerte" : formatFCFA(shipping)}
          </dd>
        </div>
        {t.promo && (
          <div className="flex justify-between text-success">
            <dt>Code {t.promo.code}</dt>
            <dd className="tabular">−{formatFCFA(t.discount)}</dd>
          </div>
        )}
        <div className="flex items-baseline justify-between border-t border-border/70 pt-3">
          <dt className="font-medium">Total</dt>
          <dd className="text-xl font-semibold tabular">{formatFCFA(t.total)}</dd>
        </div>
      </dl>
      {children}
    </section>
  )
}

/* ------------------------------ Étape 1 : livraison ------------------------------ */

const digits = (v: string) => phoneDigits(v)

export function CheckoutDeliveryPage() {
  const proto = useProto()
  const [d, setD] = useState<Delivery>(
    proto.delivery ?? { name: proto.account?.name ?? "", phone: proto.account?.phone.replace(/\D/g, "") ?? "", mode: "livraison", city: "", area: "", landmark: "" },
  )
  const [tried, setTried] = useState(false)
  const set = (patch: Partial<Delivery>) => setD((x) => ({ ...x, ...patch }))

  const errors = {
    name: d.name.trim().length < 2 ? "Indiquez votre nom, pour que le livreur vous trouve." : null,
    phone: phoneError(d.phone),
    city: d.mode === "livraison" && !d.city ? "Choisissez votre commune." : null,
    area: d.mode === "livraison" && !d.area.trim() ? "Indiquez votre quartier." : null,
  }
  const show = (k: keyof typeof errors) => (tried ? errors[k] : null)
  const subtotal = cartSubtotal(proto.cart)
  const zone = d.city ? zoneOf(d.city, proto.zones) : undefined
  const free = subtotal >= proto.freeFrom
  const fromFee = Math.min(...proto.zones.map((z) => z.fee))

  return (
    <StoreFrame>
      <form
        noValidate
        onSubmit={(e) => {
          e.preventDefault()
          setTried(true)
          if (Object.values(errors).some(Boolean)) {
            const first = (["name", "phone", "city", "area"] as const).find((k) => errors[k])
            document.getElementById(`co-${first}`)?.focus()
            return
          }
          setProto({ delivery: d })
          window.location.hash = "/boutique/commande/paiement"
        }}
        className="mx-auto flex w-full max-w-5xl flex-col gap-6 px-4 pt-5 pb-36 md:px-8 md:pt-10 md:pb-16"
      >
        <div className="flex flex-col gap-4">
          <StoreTitle back={{ href: "#/boutique/panier", label: "Retour au panier" }}>Livraison</StoreTitle>
          <Steps current={1} />
        </div>
        {proto.cart.length === 0 ? (
          <NoCart />
        ) : (
          <div className="grid grid-cols-[minmax(0,1fr)] gap-6 md:grid-cols-[minmax(0,1fr)_360px] md:items-start">
            <div className="flex flex-col gap-5">
              <section aria-labelledby="co-you" className="flex flex-col gap-4 rounded-2xl bg-card p-5 shadow-card">
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <h2 id="co-you" className="font-semibold">Vos coordonnées</h2>
                  {proto.account ? (
                    <span className="text-sm text-muted-foreground">Connecté{NB}: {proto.account.name}</span>
                  ) : (
                    <a href="#/boutique/compte?retour=commande" className="inline-flex min-h-11 items-center text-sm font-medium text-primary-ink underline-offset-2 hover:underline md:min-h-8">
                      J’ai déjà un compte
                    </a>
                  )}
                </div>
                {!proto.account && <p className="-mt-2 text-sm text-muted-foreground">Pas besoin de compte{NB}: vous pouvez commander en invité.</p>}
                <FieldGroup className="gap-4">
                  <Field data-invalid={!!show("name") || undefined}>
                    <FieldLabel htmlFor="co-name">Nom et prénom</FieldLabel>
                    <Input id="co-name" autoComplete="name" value={d.name} onChange={(e) => set({ name: e.target.value })} aria-invalid={!!show("name") || undefined} />
                    {show("name") && <FieldError>{show("name")}</FieldError>}
                  </Field>
                  <Field data-invalid={!!show("phone") || undefined}>
                    <FieldLabel htmlFor="co-phone">Téléphone</FieldLabel>
                    <InputGroup className="h-11 rounded-lg bg-card md:h-9">
                      <InputGroupAddon>
                        <InputGroupText>+{getCountry().dial}</InputGroupText>
                      </InputGroupAddon>
                      <InputGroupInput
                        id="co-phone"
                        type="tel"
                        inputMode="numeric"
                        autoComplete="tel-national"
                        className="tabular"
                        value={formatPhone(d.phone)}
                        onChange={(e) => set({ phone: digits(e.target.value) })}
                        aria-invalid={!!show("phone") || undefined}
                      />
                    </InputGroup>
                    {show("phone") ? <FieldError>{show("phone")}</FieldError> : <FieldDescription>Pour la confirmation par SMS et l’appel du livreur.</FieldDescription>}
                  </Field>
                </FieldGroup>
              </section>

              <section aria-labelledby="co-mode" className="flex flex-col gap-4 rounded-2xl bg-card p-5 shadow-card">
                <h2 id="co-mode" className="font-semibold">Mode de réception</h2>
                <RadioGroup value={d.mode} onValueChange={(v) => set({ mode: v as Delivery["mode"] })} aria-labelledby="co-mode" className="gap-2">
                  {[
                    { v: "livraison", t: "Livraison à domicile", s: zone ? `${zone.name}, sous ${zone.delay}` : "Selon votre commune", price: free ? "Offerte" : zone ? formatFCFA(zone.fee) : `Dès ${formatFCFA(fromFee)}` },
                    ...(proto.pickup ? [{ v: "retrait", t: "Retrait à la boutique", s: shopExample.address, price: "Gratuit" }] : []),
                  ].map((o) => (
                    <label
                      key={o.v}
                      className={cn(
                        "flex min-h-14 cursor-pointer items-center gap-3 rounded-xl px-4 py-3 shadow-[inset_0_0_0_1px_var(--border)] transition-shadow",
                        d.mode === o.v && "shadow-[inset_0_0_0_2px_var(--primary)]",
                      )}
                    >
                      <RadioGroupItem value={o.v} />
                      <span className="flex min-w-0 flex-1 flex-col">
                        <span className="font-medium">{o.t}</span>
                        <span className="text-sm text-muted-foreground">{o.s}</span>
                      </span>
                      <span className="text-sm font-medium tabular">{o.price}</span>
                    </label>
                  ))}
                </RadioGroup>

                {d.mode === "livraison" && (
                  <FieldGroup className="gap-4">
                    <div className="grid gap-4 sm:grid-cols-2">
                      <Field data-invalid={!!show("city") || undefined}>
                        <FieldLabel htmlFor="co-city">Commune</FieldLabel>
                        <Select value={d.city} onValueChange={(v) => set({ city: v })}>
                          <SelectTrigger id="co-city" className="w-full" aria-invalid={!!show("city") || undefined}>
                            <SelectValue placeholder="Choisir" />
                          </SelectTrigger>
                          <SelectContent>
                            {proto.zones.map((z) => (
                              <SelectGroup key={z.id}>
                                <SelectLabel>{z.name}, {formatFCFA(z.fee)}</SelectLabel>
                                {z.areas.map((c) => (
                                  <SelectItem key={c} value={c}>{c}</SelectItem>
                                ))}
                              </SelectGroup>
                            ))}
                          </SelectContent>
                        </Select>
                        {show("city") ? <FieldError>{show("city")}</FieldError> : <FieldDescription>Votre commune n’est pas dans la liste{NB}? Choisissez le retrait ou contactez la boutique.</FieldDescription>}
                      </Field>
                      <Field data-invalid={!!show("area") || undefined}>
                        <FieldLabel htmlFor="co-area">Quartier</FieldLabel>
                        <Input id="co-area" value={d.area} onChange={(e) => set({ area: e.target.value })} aria-invalid={!!show("area") || undefined} placeholder={`Ex.${NB}: Riviera 2`} />
                        {show("area") && <FieldError>{show("area")}</FieldError>}
                      </Field>
                    </div>
                    <Field>
                      <FieldLabel htmlFor="co-landmark">Repère</FieldLabel>
                      <Textarea id="co-landmark" rows={2} value={d.landmark} onChange={(e) => set({ landmark: e.target.value })} placeholder={`Ex.${NB}: portail bleu, en face de la pharmacie`} />
                      <FieldDescription>Facultatif. Aide le livreur à trouver votre porte.</FieldDescription>
                    </Field>
                  </FieldGroup>
                )}
              </section>
            </div>

            <div className="flex flex-col gap-4 md:sticky md:top-20">
              <Summary delivery={d.mode === "retrait" || d.city ? d : null}>
                <Button type="submit" size="lg" className="hidden h-12 rounded-full text-base md:inline-flex">Continuer vers le paiement</Button>
              </Summary>
            </div>
          </div>
        )}

        {proto.cart.length > 0 && (
          <div className="fixed inset-x-0 bottom-0 z-30 border-t border-border/60 bg-background/85 px-4 pt-3 pb-[calc(0.75rem+env(safe-area-inset-bottom))] backdrop-blur-xl md:hidden">
            <Button type="submit" size="lg" className="h-12 w-full rounded-full text-base">Continuer vers le paiement</Button>
          </div>
        )}
      </form>
    </StoreFrame>
  )
}

/* ------------------------------ Étape 2 : paiement ------------------------------ */

const METHOD_INFO: Record<PayMethod, { title: string; hint: string; icon: typeof Wallet01Icon }> = {
  wave: { title: "Wave", hint: "Vous confirmez dans l’application Wave", icon: Wallet01Icon },
  carte: { title: "Carte Visa", hint: "Sur la page sécurisée de votre banque", icon: CreditCardIcon },
  livraison: { title: "À la livraison", hint: "En espèces ou par Wave, à la réception", icon: Money03Icon },
}

export function CheckoutPaymentPage() {
  const proto = useProto()
  const online = useOnline()
  const d = proto.delivery
  // Numéro bloqué par le commerçant (fausses commandes) : plus de paiement à la livraison, le reste reste possible.
  const codBlocked = !!d && proto.blocked.some((b) => phoneDigits(b) === phoneDigits(d.phone))
  const available: PayMethod[] = [
    ...(proto.wave.connected && !proto.waveDown ? (["wave"] as const) : []),
    ...(proto.card.connected ? (["carte"] as const) : []),
    ...(proto.cod && !codBlocked ? (["livraison"] as const) : []),
  ]
  const [method, setMethod] = useState<PayMethod | null>(available[0] ?? null)
  const chosen = method && available.includes(method) ? method : (available[0] ?? null)
  const t = useTotals(d)
  const total = t.total

  const submit = () => {
    if (!chosen || !d || !online) return
    setProto({
      order: { id: "1049", lines: proto.cart, delivery: d, method: chosen, subtotal: t.subtotal, shipping: t.shipping ?? 0, discount: t.discount, promo: t.promo?.code ?? null, total, reservedAt: Date.now() },
    })
    window.location.hash = chosen === "wave" ? "/boutique/paiement?etat=redirection" : chosen === "carte" ? "/boutique/paiement?etat=carte" : "/boutique/paiement?etat=reussi"
  }
  const label = !chosen ? "Payer" : chosen === "livraison" ? "Confirmer la commande" : `Payer ${formatFCFA(total)}`

  const action = (
    <Button size="lg" className="h-12 w-full rounded-full text-base" disabled={!chosen || !online} onClick={submit}>
      {label}
    </Button>
  )

  return (
    <StoreFrame>
      <div className="mx-auto flex w-full max-w-5xl flex-col gap-6 px-4 pt-5 pb-40 md:px-8 md:pt-10 md:pb-16">
        <div className="flex flex-col gap-4">
          <StoreTitle back={{ href: "#/boutique/commande", label: "Retour à la livraison" }}>Paiement</StoreTitle>
          <Steps current={2} />
        </div>
        {proto.cart.length === 0 ? (
          <NoCart />
        ) : !d ? (
          <div className="flex flex-col items-center gap-3 rounded-3xl bg-card px-6 py-16 text-center shadow-card">
            <p className="text-lg font-medium">Indiquez d’abord où recevoir la commande</p>
            <Button asChild className="h-11 rounded-full px-6">
              <a href="#/boutique/commande">Renseigner la livraison</a>
            </Button>
          </div>
        ) : (
          <div className="grid grid-cols-[minmax(0,1fr)] gap-6 md:grid-cols-[minmax(0,1fr)_360px] md:items-start">
            <div className="flex flex-col gap-5">
              <section aria-labelledby="pay-delivery" className="flex items-start justify-between gap-4 rounded-2xl bg-card p-5 shadow-card">
                <div className="flex min-w-0 flex-col gap-1 text-sm">
                  <h2 id="pay-delivery" className="text-base font-semibold">{d.mode === "livraison" ? "Livraison" : "Retrait à la boutique"}</h2>
                  <p>{d.name}, {intlPhone(d.phone)}</p>
                  {d.mode === "livraison" && (
                    <p className="text-muted-foreground">
                      {d.area}, {d.city}
                      {d.landmark && <>. {d.landmark}</>}
                    </p>
                  )}
                </div>
                <a href="#/boutique/commande" className="shrink-0 text-sm font-medium text-primary-ink underline-offset-2 hover:underline">Modifier</a>
              </section>

              <section aria-labelledby="pay-method" className="flex flex-col gap-4 rounded-2xl bg-card p-5 shadow-card">
                <h2 id="pay-method" className="font-semibold">Moyen de paiement</h2>
                {proto.waveDown && proto.wave.connected && (
                  <p role="status" className="flex items-start gap-2 rounded-xl bg-warning-soft px-3.5 py-3 text-sm text-warning">
                    <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="mt-0.5 size-4 shrink-0" />
                    Wave est momentanément indisponible. Choisissez un autre moyen, ou réessayez dans quelques minutes.
                  </p>
                )}
                {available.length ? (
                  <RadioGroup value={chosen ?? ""} onValueChange={(v) => setMethod(v as PayMethod)} aria-labelledby="pay-method" className="gap-2">
                    {available.map((m) => {
                      const info = METHOD_INFO[m]
                      return (
                        <label
                          key={m}
                          className={cn(
                            "flex min-h-16 cursor-pointer items-center gap-3 rounded-xl px-4 py-3 shadow-[inset_0_0_0_1px_var(--border)] transition-shadow",
                            chosen === m && "shadow-[inset_0_0_0_2px_var(--primary)]",
                          )}
                        >
                          <RadioGroupItem value={m} />
                          <span className="flex min-w-0 flex-1 flex-col">
                            <span className="font-medium">{info.title}</span>
                            <span className="text-sm text-muted-foreground">{info.hint}</span>
                          </span>
                          <HugeiconsIcon icon={info.icon} strokeWidth={1.8} className="size-6 shrink-0 text-muted-foreground" />
                        </label>
                      )
                    })}
                  </RadioGroup>
                ) : (
                  <p className="rounded-xl bg-muted px-4 py-3 text-sm text-muted-foreground">
                    Cette boutique n’accepte pas encore de paiement en ligne. Utilisez «{NB}Simuler{NB}» en haut de la page pour connecter un moyen de paiement.
                  </p>
                )}
                {chosen === "livraison" && (
                  <p className="text-sm text-muted-foreground tabular">Vous paierez {formatFCFA(total)} au livreur.</p>
                )}
                {proto.cod && codBlocked && (
                  <p className="text-sm text-muted-foreground">Le paiement à la livraison n’est pas proposé pour ce numéro. Contactez la boutique si vous pensez que c’est une erreur.</p>
                )}
              </section>
              {/* Consentement préalable aux offres par SMS (loi n° 2013-546, art. 14) : décoché par défaut. */}
              <div className="flex items-start gap-3 rounded-2xl bg-card p-5 shadow-card">
                <Checkbox id="sms-optin" className="mt-0.5" />
                <Label htmlFor="sms-optin" className="flex flex-col items-start gap-0.5 font-normal">
                  <span className="text-sm font-medium">Recevoir les nouveautés et les offres de {proto.shopName} par SMS</span>
                  <span className="text-xs text-muted-foreground">Facultatif. Deux messages par mois au plus. Répondez STOP pour arrêter.</span>
                </Label>
              </div>
              {!online && (
                <p role="status" className="rounded-xl bg-warning-soft px-4 py-3 text-sm font-medium text-warning">Pas de connexion. Reconnectez-vous pour payer{NB}: votre panier est conservé.</p>
              )}
            </div>

            <div className="flex flex-col gap-3 md:sticky md:top-20">
              <Summary delivery={d}>
                <div className="hidden md:block">{action}</div>
              </Summary>
              <p className="px-1 text-xs text-muted-foreground">
                Le paiement va directement à {proto.shopName}. Vos articles sont réservés 15{NB}minutes pendant le paiement.
              </p>
              <p className="px-1 text-xs text-muted-foreground">
                En confirmant, vous acceptez les <a href="#/boutique/conditions" className="underline underline-offset-2">conditions de vente</a> de {proto.shopName}. Un accusé de réception vous est envoyé par SMS.
              </p>
              <p className="flex items-start gap-2 px-1 text-xs text-muted-foreground">
                <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="mt-px size-3.5 shrink-0" />
                Personne, ni la boutique ni Butiki, ne vous demandera votre code secret Wave ni le code reçu par SMS.
              </p>
            </div>
          </div>
        )}
      </div>
      {proto.cart.length > 0 && d && (
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-border/60 bg-background/85 px-4 pt-3 pb-[calc(0.75rem+env(safe-area-inset-bottom))] backdrop-blur-xl md:hidden">
          <div className="mb-2 flex items-baseline justify-between text-sm">
            <span className="text-muted-foreground">Total</span>
            <span className="text-base font-semibold tabular">{formatFCFA(total)}</span>
          </div>
          {action}
        </div>
      )}
    </StoreFrame>
  )
}

export { Steps }
