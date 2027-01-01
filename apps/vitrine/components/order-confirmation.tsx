"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { useState } from "react"
import { buyerSignedIn } from "../lib/buyer-witness"
import { displayPhone, loadReceipt } from "../lib/checkout"
import { fill, type BuyerLabels, type CheckoutLabels } from "../lib/labels"
import { CheckoutSteps } from "./checkout-steps"
import { useMounted } from "./use-mounted"
import { OrderSummary } from "./order-summary"

/** Accusé de réception : numéro, récapitulatif, montant à régler, lu dans la réponse gardée par le navigateur. */
export function OrderConfirmation({
  slug,
  country,
  labels,
  buyer,
}: {
  slug: string
  country: string
  labels: CheckoutLabels
  buyer: BuyerLabels["offer"]
}) {
  const mounted = useMounted()
  const [copied, setCopied] = useState(false)
  if (!mounted) return null
  const order = loadReceipt(slug)
  const t = labels.confirmation
  if (!order) {
    return (
      <div className="flex flex-col items-start gap-4 py-10">
        <p className="text-lg">{t.none}</p>
        <a href="/produits" className="underline underline-offset-4">
          {t.backToShop}
        </a>
      </div>
    )
  }
  // Le lien de suivi reste sur le domaine de la boutique : même origine que cette page, jamais une adresse fixe.
  const trackingUrl = order.trackingToken ? `${window.location.origin}/suivi/${order.trackingToken}` : null
  const copy = async () => {
    if (!trackingUrl) return
    try {
      await navigator.clipboard.writeText(trackingUrl)
      setCopied(true)
    } catch {
      // Presse-papiers refusé : le lien reste affiché, on peut le sélectionner.
    }
  }
  const delivery = order.delivery
  const home = delivery.method === "HOME"
  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-6">
      <div className="flex flex-col gap-4">
        <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">{t.title}</h1>
        <CheckoutSteps current={3} labels={labels} />
      </div>
      <section aria-live="polite" className="flex flex-col gap-2 rounded-[var(--shop-radius)] bg-card p-5">
        <p className="text-lg font-semibold">{fill(t.number, { number: order.number })}</p>
        <p>{fill(t.thanks, { name: order.customer.name })}</p>
        <p className="text-sm text-muted-foreground">
          {fill(t.sms, { phone: displayPhone(order.customer.phone, country) })}
        </p>
        <p className="text-sm font-medium">
          {fill(t.payOnReceipt, { total: formatMoney(order.totalAmount, order.currency) })}
        </p>
      </section>
      {trackingUrl && (
        <section className="flex flex-col gap-2 rounded-[var(--shop-radius)] bg-card p-5 text-sm">
          <h2 className="text-base font-semibold">{t.trackingTitle}</h2>
          <p className="text-muted-foreground">{t.trackingHelp}</p>
          <a href={trackingUrl} className="break-all underline underline-offset-4">
            {trackingUrl}
          </a>
          <div className="flex flex-wrap items-center gap-4">
            <a href={trackingUrl} className="font-medium underline underline-offset-4">
              {t.trackingOpen}
            </a>
            <button type="button" onClick={copy} className="font-medium underline underline-offset-4">
              {t.trackingCopy}
            </button>
            <span role="status" className="text-muted-foreground">
              {copied ? t.trackingCopied : ""}
            </span>
          </div>
        </section>
      )}
      <section className="flex flex-col gap-1 rounded-[var(--shop-radius)] bg-card p-5 text-sm">
        <h2 className="text-base font-semibold">
          {home
            ? fill(t.deliveryHome, { area: delivery.area ?? "", district: delivery.district ?? "" })
            : delivery.pickupName
              ? fill(t.pickupPoint, { name: delivery.pickupName })
              : t.pickup}
        </h2>
        {delivery.pickupAddress && <p className="text-muted-foreground">{delivery.pickupAddress}</p>}
        {home && delivery.delay && (
          <p className="text-muted-foreground">{fill(t.deliveryDelay, { delay: delivery.delay })}</p>
        )}
        {home && delivery.landmark && (
          <p className="text-muted-foreground">{fill(t.landmark, { landmark: delivery.landmark })}</p>
        )}
      </section>
      <OrderSummary
        labels={labels}
        lines={order.lines.map((line) => ({ ...line, imageUrl: undefined }))}
        subtotal={order.subtotalAmount}
        shipping={home ? { kind: "fee", amount: order.deliveryAmount } : { kind: "pickup" }}
        total={order.totalAmount}
        currency={order.currency}
      />
      {buyerSignedIn() ? (
        <a href="/compte" className="self-start font-medium underline underline-offset-4">
          {buyer.orders}
        </a>
      ) : (
        <section className="flex flex-col items-start gap-2 rounded-[var(--shop-radius)] bg-card p-5 text-sm">
          <h2 className="text-base font-semibold">{buyer.title}</h2>
          <p className="text-muted-foreground">{buyer.text}</p>
          <a href="/compte" className="inline-flex min-h-11 items-center font-medium underline underline-offset-4">
            {buyer.action}
          </a>
        </section>
      )}
      <a href="/produits" className="self-start underline underline-offset-4">
        {t.backToShop}
      </a>
    </div>
  )
}
