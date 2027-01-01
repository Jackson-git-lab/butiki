"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { useRouter } from "next/navigation"
import { useCallback, useEffect, useState } from "react"
import { placeOrder, quoteCart, type PlaceOrderResult } from "../app/boutique/[slug]/(shop)/commande/actions"
import type { PricedCart } from "../lib/cart"
import type { DeliveryOptions } from "../lib/storefront"
import {
  checkPhone,
  chosenPickupPoint,
  clean,
  displayPhone,
  finishOrder,
  idempotencyKey,
  loadDraft,
  renewIdempotencyKey,
  SMS_CONSENT_VERSION,
  storeDraft,
  validateDraft,
  type CheckoutDraft,
} from "../lib/checkout"
import { fill, type CheckoutLabels } from "../lib/labels"
import { promoReasonText } from "../lib/promo"
import { requestOpening, type PaymentMethod } from "../lib/payment"
import { useCart } from "./cart-provider"
import { CheckoutSteps } from "./checkout-steps"
import { EmptyCart } from "./checkout-delivery-form"
import { OrderSummary } from "./order-summary"

type Problem = Exclude<Extract<PlaceOrderResult, { ok: false }>["reason"], "promo-rejected"> | "offline"

/** Écran Paiement : récapitulatif calculé par Commerce, moyens proposés par la boutique, confirmation. */
export function CheckoutPayment({
  slug,
  shopName,
  labels,
  paymentMethods,
  pickupPoints = [],
}: {
  slug: string
  shopName: string
  labels: CheckoutLabels
  paymentMethods: string[]
  pickupPoints?: DeliveryOptions["pickupPoints"]
}) {
  const { ready, lines, cartId, clear } = useCart()
  if (!ready) return null
  if (lines.length === 0 || !cartId) return <EmptyCart labels={labels} />
  return (
    <Payment
      slug={slug}
      shopName={shopName}
      labels={labels}
      paymentMethods={paymentMethods}
      pickupPoints={pickupPoints}
      cartId={cartId}
      clear={clear}
    />
  )
}

function Payment({
  slug,
  shopName,
  labels,
  paymentMethods,
  pickupPoints,
  cartId,
  clear,
}: {
  slug: string
  shopName: string
  labels: CheckoutLabels
  paymentMethods: string[]
  pickupPoints: DeliveryOptions["pickupPoints"]
  cartId: string
  clear: () => void
}) {
  const router = useRouter()
  const { country, currency, labels: shopLabels, promoCode } = useCart()
  const t = labels.payment
  const [draft, setDraft] = useState<CheckoutDraft>(() => loadDraft(slug))
  const complete = Object.keys(validateDraft(draft, country, pickupPoints)).length === 0
  const point = draft.method === "PICKUP" ? chosenPickupPoint(draft, pickupPoints) : undefined
  const pointId = point?.id
  const [quote, setQuote] = useState<PricedCart | null>(null)
  const [problem, setProblem] = useState<Problem | null>(null)
  const [changedTotal, setChangedTotal] = useState<number | null>(null)
  const [sending, setSending] = useState(false)
  // Code refusé à la commande : la remise est retirée du calcul, le motif reste affiché.
  const [rejected, setRejected] = useState<string | null>(null)
  const [promoTooMany, setPromoTooMany] = useState(false)
  const promo = rejected === null ? promoCode : undefined

  const refresh = useCallback(async () => {
    const choice = { method: draft.method, area: draft.area, pickupPointId: pointId }
    const result = promo ? await quoteCart(slug, cartId, choice, promo) : await quoteCart(slug, cartId, choice)
    if (result.ok) {
      setQuote(result.cart)
      setPromoTooMany(!!result.promoTooMany)
      setProblem(null)
    } else {
      setProblem(result.reason === "error" ? "failed" : result.reason)
    }
  }, [slug, cartId, draft.method, draft.area, pointId, promo])

  useEffect(() => {
    if (!complete) return
    // Le total vient de Commerce : lu une fois les choix de livraison connus.
    const timer = window.setTimeout(() => void refresh(), 0)
    return () => window.clearTimeout(timer)
  }, [complete, refresh])

  if (!complete) {
    return (
      <div className="flex flex-col items-start gap-4 py-10">
        <p className="text-lg">{t.needDelivery}</p>
        <a href="/commande" className="underline underline-offset-4">
          {t.fillDelivery}
        </a>
      </div>
    )
  }

  const phone = checkPhone(draft.phone, country).phone ?? draft.phone
  const delivery = quote?.delivery
  // Une fois le panier validé, Commerce dit quels moyens conviennent à ce total (Wave a des montants limites).
  const options = quote?.paymentOptions
  const offered: string[] = options?.map((option) => option.method) ?? paymentMethods
  const methods = (["WAVE", "CASH_ON_DELIVERY"] as const).filter((method) => offered.includes(method))
  const chosen: PaymentMethod | undefined =
    draft.payment && methods.includes(draft.payment) ? draft.payment : methods[0]
  const option = options?.find((candidate) => candidate.method === chosen)
  const payable = option?.payableAmount ?? quote?.payableAmount ?? 0
  const waveFee = options?.find((candidate) => candidate.method === "WAVE")?.feeAmount
  // Pour Wave, le total montré doit être celui que Commerce a calculé avec les frais.
  const canOrder = !!chosen && (chosen !== "WAVE" || !!option) && quote?.ready === true && !sending

  function choose(method: PaymentMethod) {
    const next = { ...draft, payment: method }
    setDraft(next)
    storeDraft(slug, next)
    setProblem(null)
  }

  async function confirm() {
    if (!quote || !chosen || !canOrder) return
    if (!navigator.onLine) {
      setProblem("offline")
      return
    }
    setSending(true)
    setProblem(null)
    setChangedTotal(null)
    try {
      const result = await placeOrder({
        slug,
        cartId,
        idempotencyKey: idempotencyKey(slug),
        lines: (quote.lines ?? []).map((line) => ({
          productId: line.productId,
          variantId: line.variantId,
          quantity: line.quantity,
          seenPriceAmount: line.unitPriceAmount,
        })),
        customer: { name: clean(draft.name), phone },
        delivery:
          draft.method === "HOME"
            ? {
                method: "HOME",
                area: clean(draft.area),
                district: clean(draft.district),
                landmark: clean(draft.landmark),
              }
            : { method: "PICKUP", pickupPointId: pointId },
        paymentMethod: chosen,
        expectedPayableAmount: payable,
        smsMarketingConsent: draft.smsMarketingConsent,
        ...(draft.smsMarketingConsent ? { smsConsentVersion: SMS_CONSENT_VERSION } : {}),
        // Seul un code que Commerce a accepté au dernier calcul est envoyé.
        promoCode: quote.discount?.code,
      })
      if (result.ok) {
        finishOrder(slug, result.order)
        clear()
        const token = result.order.nextAction === "PAY" ? result.order.paymentToken : undefined
        if (token) requestOpening(token)
        router.push(token ? `/paiement/${token}` : "/commande/confirmation")
        return
      }
      if (result.reason === "promo-rejected") {
        // Commande refusée en bloc : la saisie du client est intacte, le panier est relu sans le code.
        renewIdempotencyKey(slug)
        setRejected(
          promoReasonText(shopLabels.cart.promo, result.promoReason, result.minOrderAmount, (amount) =>
            formatMoney(amount, currency),
          ),
        )
        if (result.cart) setQuote(result.cart)
        setSending(false)
        return
      }
      if (result.reason === "key-reused") renewIdempotencyKey(slug)
      if (result.reason === "total-changed") {
        setChangedTotal(result.payableAmount)
        await refresh()
      }
      // Les moyens proposés sont relus : celui qui vient d'être refusé disparaît.
      if (result.reason === "method-unavailable") await refresh()
      setProblem(result.reason)
    } catch {
      setProblem("failed")
    }
    setSending(false)
  }

  const errors = labels.errors
  const message: Record<Problem, string> = {
    "cart-changed": errors.cartChanged,
    "total-changed": fill(errors.totalChanged, { total: formatMoney(changedTotal ?? payable, currency) }),
    invalid: errors.invalid,
    "unknown-area": errors.unknownArea,
    "pickup-unavailable": errors.pickupUnavailable,
    "pickup-point-required": errors.pickupPointRequired,
    "pickup-point-unavailable": errors.pickupPointUnavailable,
    "method-unavailable": errors.methodUnavailable,
    "key-reused": errors.failed,
    "too-many": errors.tooMany,
    "shop-unavailable": errors.shopUnavailable,
    failed: errors.failed,
    offline: t.offline,
  }

  return (
    <div className="mx-auto flex w-full max-w-5xl flex-col gap-6">
      <div className="flex flex-col gap-4">
        <a href="/commande" className="text-sm text-muted-foreground underline underline-offset-4">
          {labels.backToDelivery}
        </a>
        <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t.title}</h1>
        <CheckoutSteps current={2} labels={labels} />
      </div>
      <div className="grid gap-6 md:grid-cols-[minmax(0,1fr)_22rem] md:items-start">
        <div className="flex flex-col gap-5">
          <section
            aria-labelledby="pay-delivery"
            className="flex items-start justify-between gap-4 rounded-[var(--shop-radius)] bg-card p-5"
          >
            <div className="flex min-w-0 flex-col gap-1 text-sm">
              <h2 id="pay-delivery" className="text-base font-semibold">
                {draft.method === "HOME" ? t.delivery : t.pickup}
              </h2>
              <p>
                {clean(draft.name)}, {displayPhone(phone, country)}
              </p>
              {point && (
                <p className="text-muted-foreground">
                  {point.name}, {point.address}
                </p>
              )}
              {draft.method === "HOME" && (
                <p className="text-muted-foreground">
                  {clean(draft.district)}, {clean(draft.area)}
                  {clean(draft.landmark) && <>. {clean(draft.landmark)}</>}
                </p>
              )}
            </div>
            <a href="/commande" className="shrink-0 text-sm font-medium underline underline-offset-4">
              {t.edit}
            </a>
          </section>

          <section
            aria-labelledby="pay-method"
            className="flex flex-col gap-4 rounded-[var(--shop-radius)] bg-card p-5"
          >
            <h2 id="pay-method" className="font-semibold">
              {t.method}
            </h2>
            {methods.length === 0 ? (
              <p className="rounded-[var(--shop-radius)] bg-muted px-4 py-3 text-sm text-muted-foreground">{t.none}</p>
            ) : (
              <>
                <div role="radiogroup" aria-labelledby="pay-method" className="flex flex-col gap-2">
                  {methods.map((method) => (
                    <label
                      key={method}
                      className={`flex min-h-16 cursor-pointer items-center gap-3 rounded-[var(--shop-radius)] px-4 py-3 ${
                        method === chosen
                          ? "shadow-[inset_0_0_0_2px_var(--shop-color)]"
                          : "shadow-[inset_0_0_0_1px_var(--border)]"
                      }`}
                    >
                      <input
                        type="radio"
                        name="pay-method"
                        checked={method === chosen}
                        onChange={() => choose(method)}
                        className="accent-[var(--shop-color)]"
                      />
                      <span className="flex min-w-0 flex-1 flex-col">
                        <span className="font-medium">{method === "WAVE" ? t.wave : t.cod}</span>
                        <span className="text-sm text-muted-foreground">
                          {method === "WAVE" ? t.waveHint : t.codHint}
                        </span>
                      </span>
                      {method === "WAVE" && !!waveFee && (
                        <span className="text-sm font-medium tabular-nums">
                          {fill(t.waveFee, { fee: formatMoney(waveFee, currency) })}
                        </span>
                      )}
                    </label>
                  ))}
                </div>
                {quote && (
                  <p className="text-sm text-muted-foreground">
                    {fill(chosen === "WAVE" ? t.waveTotal : t.codTotal, { total: formatMoney(payable, currency) })}
                  </p>
                )}
              </>
            )}
          </section>

          {/* Offres par SMS : décochée par défaut, distincte des conditions de vente, jamais exigée pour commander. */}
          <label
            htmlFor="sms-optin"
            className="flex min-h-11 cursor-pointer items-start gap-3 rounded-[var(--shop-radius)] bg-card p-5 has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-[var(--shop-color)]"
          >
            <input
              id="sms-optin"
              type="checkbox"
              checked={draft.smsMarketingConsent}
              aria-describedby="sms-optin-hint"
              onChange={(e) => {
                const next = { ...draft, smsMarketingConsent: e.target.checked }
                setDraft(next)
                storeDraft(slug, next)
              }}
              className="size-6 shrink-0 accent-[var(--shop-color)]"
            />
            <span className="flex min-w-0 flex-col gap-0.5">
              <span className="text-sm font-medium">{fill(t.smsConsent, { shop: shopName })}</span>
              <span id="sms-optin-hint" className="text-xs text-muted-foreground">
                {t.smsConsentHint}
              </span>
            </span>
          </label>
        </div>

        <div className="flex flex-col gap-3 md:sticky md:top-8">
          <OrderSummary
            labels={labels}
            lines={quote?.lines ?? []}
            subtotal={quote?.totalAmount ?? 0}
            shipping={
              !delivery
                ? { kind: "pending" }
                : delivery.method === "PICKUP"
                  ? { kind: "pickup" }
                  : { kind: "fee", amount: delivery.feeAmount ?? 0 }
            }
            paymentFee={option?.feeAmount}
            discount={quote?.discount && { code: quote.discount.code, amount: quote.discountAmount ?? 0 }}
            total={payable}
            currency={currency}
          >
            <button
              type="button"
              onClick={confirm}
              disabled={!canOrder}
              className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white disabled:opacity-50"
            >
              {sending
                ? t.confirming
                : !quote && methods.length > 0
                  ? t.checking
                  : chosen === "WAVE"
                    ? fill(t.confirmWave, { total: formatMoney(payable, currency) })
                    : t.confirm}
            </button>
            <p role="alert" className="text-sm text-destructive empty:hidden">
              {problem
                ? message[problem]
                : rejected !== null && fill(shopLabels.cart.promo.rejectedAtOrder, { reason: rejected })}
            </p>
            <p role="status" className="text-sm text-muted-foreground empty:hidden">
              {promoTooMany
                ? shopLabels.cart.promo.tooMany
                : rejected === null && quote?.promoProblem
                  ? promoReasonText(
                      shopLabels.cart.promo,
                      quote.promoProblem.reason,
                      quote.promoProblem.minOrderAmount,
                      (amount) => formatMoney(amount, currency),
                    )
                  : ""}
            </p>
            {(problem === "pickup-point-required" || problem === "pickup-point-unavailable") && (
              <a href="/commande" className="self-start text-sm font-semibold underline underline-offset-4">
                {errors.choosePickupPoint}
              </a>
            )}
            {(problem === "cart-changed" || problem === "total-changed") && (
              <a href="/panier" className="self-start text-sm font-semibold underline underline-offset-4">
                {errors.seeCart}
              </a>
            )}
          </OrderSummary>
          <p className="px-1 text-xs text-muted-foreground">
            {t.termsBefore}
            <a href="/a-propos" className="underline underline-offset-2">
              {t.termsLink}
            </a>
            {fill(t.termsAfter, { shop: shopName })}
          </p>
        </div>
      </div>
    </div>
  )
}
