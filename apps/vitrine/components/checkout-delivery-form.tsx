"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { useRouter } from "next/navigation"
import { useEffect, useState, type FormEvent } from "react"
import { savedAddresses } from "../app/boutique/[slug]/(shop)/commande/actions"
import { buyerSignedIn } from "../lib/buyer-witness"
import {
  chosenPickupPoint,
  loadDraft,
  storeDraft,
  phoneHint,
  validateDraft,
  type BuyerAddress,
  type CheckoutDraft,
  type DraftErrors,
  type Reception,
} from "../lib/checkout"
import { fill, type BuyerLabels, type CheckoutLabels } from "../lib/labels"
import type { DeliveryOptions } from "../lib/storefront"
import { useCart } from "./cart-provider"
import { CheckoutSteps } from "./checkout-steps"
import { OrderSummary } from "./order-summary"

const field =
  "h-11 w-full rounded-[var(--shop-radius)] border border-input bg-card px-3 text-base outline-none focus-visible:border-[var(--shop-color)] focus-visible:ring-2 focus-visible:ring-[var(--shop-color)]/30 aria-[invalid=true]:border-destructive"

const addressFields = ({ area, district, landmark }: BuyerAddress) => ({ area, district, landmark: landmark ?? "" })

/** Écran Livraison : coordonnées, mode de réception, commune en liste, quartier et repère. */
export function CheckoutDeliveryForm({
  slug,
  labels,
  buyer,
  delivery,
}: {
  slug: string
  labels: CheckoutLabels
  buyer: BuyerLabels["checkout"]
  delivery: Pick<DeliveryOptions, "pickup" | "zones" | "pickupPoints">
}) {
  const { lines, priced, ready } = useCart()
  if (!ready) return null
  if (lines.length === 0) return <EmptyCart labels={labels} />
  return <Form slug={slug} labels={labels} buyer={buyer} delivery={delivery} priced={priced} />
}

function Form({
  slug,
  labels,
  buyer,
  delivery,
  priced,
}: {
  slug: string
  labels: CheckoutLabels
  buyer: BuyerLabels["checkout"]
  delivery: Pick<DeliveryOptions, "pickup" | "zones" | "pickupPoints">
  priced: ReturnType<typeof useCart>["priced"]
}) {
  const router = useRouter()
  const { country, currency } = useCart()
  const t = labels.delivery
  const zones = delivery.zones ?? []
  const canDeliver = zones.length > 0
  const [draft, setDraft] = useState<CheckoutDraft>(() => {
    const saved = loadDraft(slug)
    // Un mode qui n'est plus proposé ne reste pas choisi.
    const method: Reception =
      saved.method === "PICKUP" ? (delivery.pickup ? "PICKUP" : "HOME") : canDeliver ? "HOME" : "PICKUP"
    return { ...saved, method }
  })
  const [tried, setTried] = useState(false)
  const points = delivery.pickupPoints ?? []
  const point = chosenPickupPoint(draft, points)
  const errors: DraftErrors = validateDraft(draft, country, points)
  const shown = tried ? errors : {}
  const set = (patch: Partial<CheckoutDraft>) => setDraft((current) => ({ ...current, ...patch }))
  const noMode = !canDeliver && !delivery.pickup
  const [addresses, setAddresses] = useState<BuyerAddress[]>([])

  // Compte acheteur connecté : ses adresses des communes encore livrées ; la dernière remplit un formulaire vide.
  useEffect(() => {
    if (!buyerSignedIn()) return
    let active = true
    savedAddresses(slug).then(
      (found) => {
        if (!active) return
        const served = found.filter((a) => delivery.zones?.some((z) => z.areas?.includes(a.area)))
        setAddresses(served)
        const last = served[0]
        if (!last) return
        setDraft((current) =>
          current.area || current.district || current.landmark ? current : { ...current, ...addressFields(last) },
        )
      },
      // Réseau coupé : la saisie reste possible à la main.
      () => {},
    )
    return () => {
      active = false
    }
  }, [slug, delivery.zones])

  function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    const first = (["name", "phone", "pickupPoint", "area", "district"] as const).find((key) => errors[key])
    if (first) {
      document.getElementById(`co-${first}`)?.focus()
      return
    }
    // Le point affiché est envoyé même s'il est seul : remplacé entre-temps, la commande est refusée.
    storeDraft(slug, { ...draft, pickupPointId: point?.id })
    router.push("/commande/paiement")
  }

  const zone = zones.find((candidate) => candidate.areas?.includes(draft.area))
  const phoneMessage = shown.phone === "mobile" ? t.phoneMobile : fill(t.phoneFormat, phoneHint(country))
  return (
    <form noValidate onSubmit={submit} className="mx-auto flex w-full max-w-5xl flex-col gap-6">
      <div className="flex flex-col gap-4">
        <a href="/panier" className="text-sm text-muted-foreground underline underline-offset-4">
          {labels.backToCart}
        </a>
        <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t.title}</h1>
        <CheckoutSteps current={1} labels={labels} />
      </div>
      <div className="grid gap-6 md:grid-cols-[minmax(0,1fr)_22rem] md:items-start">
        <div className="flex flex-col gap-5">
          <section aria-labelledby="co-you" className="flex flex-col gap-4 rounded-[var(--shop-radius)] bg-card p-5">
            <h2 id="co-you" className="font-semibold">
              {t.you}
            </h2>
            <p className="-mt-2 text-sm text-muted-foreground">{t.guest}</p>
            <div className="flex flex-col gap-1.5">
              <label htmlFor="co-name" className="text-sm font-medium">
                {t.name}
              </label>
              <input
                id="co-name"
                autoComplete="name"
                maxLength={80}
                value={draft.name}
                onChange={(e) => set({ name: e.target.value })}
                aria-invalid={shown.name || undefined}
                aria-describedby={shown.name ? "co-name-error" : undefined}
                className={field}
              />
              {shown.name && (
                <p id="co-name-error" className="text-sm text-destructive">
                  {t.nameError}
                </p>
              )}
            </div>
            <div className="flex flex-col gap-1.5">
              <label htmlFor="co-phone" className="text-sm font-medium">
                {t.phone}
              </label>
              <input
                id="co-phone"
                type="tel"
                inputMode="tel"
                autoComplete="tel"
                value={draft.phone}
                onChange={(e) => set({ phone: e.target.value })}
                aria-invalid={shown.phone ? true : undefined}
                aria-describedby="co-phone-note"
                className={field}
              />
              <p id="co-phone-note" className={`text-sm ${shown.phone ? "text-destructive" : "text-muted-foreground"}`}>
                {shown.phone ? phoneMessage : t.phoneHelp}
              </p>
            </div>
          </section>

          <section aria-labelledby="co-mode" className="flex flex-col gap-4 rounded-[var(--shop-radius)] bg-card p-5">
            <h2 id="co-mode" className="font-semibold">
              {t.mode}
            </h2>
            {noMode ? (
              <p role="alert" className="text-sm text-destructive">
                {t.noMode}
              </p>
            ) : (
              <div role="radiogroup" aria-labelledby="co-mode" className="flex flex-col gap-2">
                {canDeliver && (
                  <Mode
                    checked={draft.method === "HOME"}
                    onSelect={() => set({ method: "HOME" })}
                    title={t.home}
                    hint={zone ? `${zone.name}, ${zone.delay}` : t.homeHint}
                    price={zone ? formatMoney(zone.feeAmount ?? 0, currency) : undefined}
                  />
                )}
                {delivery.pickup && (
                  <Mode
                    checked={draft.method === "PICKUP"}
                    onSelect={() => set({ method: "PICKUP" })}
                    title={t.pickup}
                    price={t.pickupFree}
                  />
                )}
              </div>
            )}
            {draft.method === "PICKUP" && points.length > 0 && (
              <fieldset
                id="co-pickupPoint"
                tabIndex={-1}
                aria-describedby={shown.pickupPoint ? "co-pickupPoint-error" : undefined}
                className="flex flex-col gap-2"
              >
                <legend className="mb-2 text-sm font-medium">{t.pickupPoint}</legend>
                {points.map((candidate) => (
                  <Mode
                    key={candidate.id}
                    name="co-point"
                    checked={candidate.id === point?.id}
                    onSelect={() => set({ pickupPointId: candidate.id })}
                    title={candidate.name}
                    hint={[candidate.address, candidate.area, candidate.hours, candidate.phone]
                      .filter(Boolean)
                      .join(" · ")}
                  />
                ))}
                {shown.pickupPoint && (
                  <p id="co-pickupPoint-error" className="text-sm text-destructive">
                    {t.pickupPointError}
                  </p>
                )}
              </fieldset>
            )}
            {draft.method === "HOME" && canDeliver && (
              <div className="flex flex-col gap-4">
                {addresses.length > 0 && (
                  <div role="group" aria-labelledby="co-saved" className="flex flex-col gap-2">
                    <p id="co-saved" className="text-sm font-medium">
                      {buyer.addresses}
                    </p>
                    {addresses.map((address) => {
                      const chosen =
                        draft.area === address.area &&
                        draft.district === address.district &&
                        draft.landmark === (address.landmark ?? "")
                      return (
                        <button
                          key={`${address.area}|${address.district}|${address.landmark}`}
                          type="button"
                          aria-pressed={chosen}
                          onClick={() => set(addressFields(address))}
                          className={`min-h-11 rounded-[var(--shop-radius)] px-4 py-2 text-left text-sm ${
                            chosen
                              ? "shadow-[inset_0_0_0_2px_var(--shop-color)]"
                              : "shadow-[inset_0_0_0_1px_var(--border)]"
                          }`}
                        >
                          {[address.district, address.area, address.landmark].filter(Boolean).join(", ")}
                        </button>
                      )
                    })}
                  </div>
                )}
                <div className="grid gap-4 sm:grid-cols-2">
                  <div className="flex flex-col gap-1.5">
                    <label htmlFor="co-area" className="text-sm font-medium">
                      {t.area}
                    </label>
                    <select
                      id="co-area"
                      value={draft.area}
                      onChange={(e) => set({ area: e.target.value })}
                      aria-invalid={shown.area || undefined}
                      aria-describedby="co-area-note"
                      className={field}
                    >
                      <option value="">{t.areaChoose}</option>
                      {zones.map((candidate) => (
                        <optgroup
                          key={candidate.id}
                          label={`${candidate.name}, ${formatMoney(candidate.feeAmount ?? 0, currency)}`}
                        >
                          {candidate.areas?.map((area) => (
                            <option key={area} value={area}>
                              {area}
                            </option>
                          ))}
                        </optgroup>
                      ))}
                    </select>
                    <p
                      id="co-area-note"
                      className={`text-sm ${shown.area ? "text-destructive" : "text-muted-foreground"}`}
                    >
                      {shown.area ? t.areaError : t.areaHelp}
                    </p>
                  </div>
                  <div className="flex flex-col gap-1.5">
                    <label htmlFor="co-district" className="text-sm font-medium">
                      {t.district}
                    </label>
                    <input
                      id="co-district"
                      maxLength={80}
                      value={draft.district}
                      onChange={(e) => set({ district: e.target.value })}
                      placeholder={t.districtPlaceholder}
                      aria-invalid={shown.district || undefined}
                      aria-describedby={shown.district ? "co-district-error" : undefined}
                      className={field}
                    />
                    {shown.district && (
                      <p id="co-district-error" className="text-sm text-destructive">
                        {t.districtError}
                      </p>
                    )}
                  </div>
                </div>
                <div className="flex flex-col gap-1.5">
                  <label htmlFor="co-landmark" className="text-sm font-medium">
                    {t.landmark}
                  </label>
                  <textarea
                    id="co-landmark"
                    rows={2}
                    maxLength={200}
                    value={draft.landmark}
                    onChange={(e) => set({ landmark: e.target.value })}
                    placeholder={t.landmarkPlaceholder}
                    className={`${field} h-auto py-2`}
                  />
                  <p className="text-sm text-muted-foreground">{t.landmarkHelp}</p>
                </div>
              </div>
            )}
          </section>
        </div>

        <div className="flex flex-col gap-4 md:sticky md:top-8">
          <OrderSummary
            labels={labels}
            lines={priced?.lines ?? []}
            subtotal={priced?.totalAmount ?? 0}
            // Le retrait est gratuit ; les frais d'une livraison, eux, sont calculés par Commerce à l'étape suivante.
            shipping={{ kind: draft.method === "PICKUP" && delivery.pickup ? "pickup" : "pending" }}
            total={priced?.totalAmount ?? 0}
            currency={currency}
          >
            <button
              type="submit"
              disabled={noMode}
              className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white disabled:opacity-50"
            >
              {t.continue}
            </button>
          </OrderSummary>
        </div>
      </div>
    </form>
  )
}

function Mode({
  name = "co-mode",
  checked,
  onSelect,
  title,
  hint,
  price,
}: {
  name?: string
  checked: boolean
  onSelect: () => void
  title: string
  hint?: string
  price?: string
}) {
  return (
    <label
      className={`flex min-h-14 cursor-pointer items-center gap-3 rounded-[var(--shop-radius)] px-4 py-3 ${
        checked ? "shadow-[inset_0_0_0_2px_var(--shop-color)]" : "shadow-[inset_0_0_0_1px_var(--border)]"
      }`}
    >
      <input type="radio" name={name} checked={checked} onChange={onSelect} className="accent-[var(--shop-color)]" />
      <span className="flex min-w-0 flex-1 flex-col">
        <span className="font-medium">{title}</span>
        {hint && <span className="text-sm text-muted-foreground">{hint}</span>}
      </span>
      {price && <span className="text-sm font-medium tabular-nums">{price}</span>}
    </label>
  )
}

export function EmptyCart({ labels }: { labels: CheckoutLabels }) {
  return (
    <div className="flex flex-col items-start gap-4 py-10">
      <h1 className="text-lg">{labels.emptyCart}</h1>
      <a href="/produits" className="underline underline-offset-4">
        {labels.seeProducts}
      </a>
    </div>
  )
}
