"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { displayPhone, loadReceipt } from "../lib/checkout"
import { fill, type CheckoutLabels } from "../lib/labels"
import { CheckoutSteps } from "./checkout-steps"
import { useMounted } from "./use-mounted"
import { OrderSummary } from "./order-summary"

/** Accusé de réception : numéro, récapitulatif, montant à régler, lu dans la réponse gardée par le navigateur. */
export function OrderConfirmation({
  slug,
  country,
  labels,
}: {
  slug: string
  country: string
  labels: CheckoutLabels
}) {
  const mounted = useMounted()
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
      <section className="flex flex-col gap-1 rounded-[var(--shop-radius)] bg-card p-5 text-sm">
        <h2 className="text-base font-semibold">
          {home ? fill(t.deliveryHome, { area: delivery.area ?? "", district: delivery.district ?? "" }) : t.pickup}
        </h2>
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
      <a href="/produits" className="self-start underline underline-offset-4">
        {t.backToShop}
      </a>
    </div>
  )
}
