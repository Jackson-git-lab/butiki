import { formatMoney } from "@butiki/ui/lib/utils"
import type { PricedLine } from "../lib/cart"
import type { CheckoutLabels } from "../lib/labels"

export type Shipping = { kind: "pending" } | { kind: "pickup" } | { kind: "fee"; amount: number }

/** Récapitulatif de la commande : articles, livraison, total (tous calculés par Commerce). */
export function OrderSummary({
  labels,
  lines,
  subtotal,
  shipping,
  paymentFee,
  discount,
  total,
  currency,
  children,
}: {
  labels: CheckoutLabels
  lines: PricedLine[]
  subtotal: number
  shipping: Shipping
  /** Frais du paiement en ligne ; absents ou nuls, la ligne n'est pas affichée. */
  paymentFee?: number
  /** Remise du code promo, telle que Commerce l'a calculée ; absente sans remise. */
  discount?: { code: string; amount: number }
  total: number
  currency: string
  children?: React.ReactNode
}) {
  const t = labels.summary
  return (
    <section aria-label={t.title} className="flex flex-col gap-4 rounded-[var(--shop-radius)] bg-card p-5">
      <ul className="flex flex-col gap-3">
        {lines.map((line) => (
          <li key={`${line.productId}:${line.variantId ?? ""}`} className="flex items-center gap-3 text-sm">
            <span className="relative shrink-0">
              <span className="block size-12 overflow-hidden rounded-lg bg-[#f3f2ef]">
                {line.imageUrl && (
                  <img src={line.imageUrl} alt="" width={48} height={48} className="size-full object-cover" />
                )}
              </span>
              <span className="absolute -top-1.5 -right-1.5 grid h-5 min-w-5 place-items-center rounded-full bg-foreground px-1 text-[11px] font-semibold text-background tabular-nums">
                <span className="sr-only">{`${t.quantity}\u00a0: `}</span>
                {line.quantity}
              </span>
            </span>
            <span className="min-w-0 flex-1">
              <span className="block truncate font-medium">{line.name}</span>
              {line.variantLabel && <span className="block truncate text-muted-foreground">{line.variantLabel}</span>}
            </span>
            <span className="tabular-nums">{formatMoney(line.totalAmount ?? 0, currency)}</span>
          </li>
        ))}
      </ul>
      <dl className="flex flex-col gap-2 border-t border-border/70 pt-3 text-sm">
        <div className="flex justify-between">
          <dt className="text-muted-foreground">{t.items}</dt>
          <dd className="tabular-nums">{formatMoney(subtotal, currency)}</dd>
        </div>
        {!!discount?.amount && (
          <div className="flex justify-between">
            <dt className="text-muted-foreground">{t.discount.replace("{code}", discount.code)}</dt>
            <dd className="tabular-nums">{`−${formatMoney(discount.amount, currency)}`}</dd>
          </div>
        )}
        <div className="flex justify-between">
          <dt className="text-muted-foreground">{t.shipping}</dt>
          <dd className="tabular-nums">
            {shipping.kind === "pending"
              ? t.shippingPending
              : shipping.kind === "pickup"
                ? t.pickupFree
                : shipping.amount === 0
                  ? t.shippingFree
                  : formatMoney(shipping.amount, currency)}
          </dd>
        </div>
        {!!paymentFee && (
          <div className="flex justify-between">
            <dt className="text-muted-foreground">{t.paymentFee}</dt>
            <dd className="tabular-nums">{formatMoney(paymentFee, currency)}</dd>
          </div>
        )}
        <div className="flex items-baseline justify-between border-t border-border/70 pt-3">
          <dt className="font-medium">{t.total}</dt>
          <dd className="text-xl font-semibold tabular-nums">{formatMoney(total, currency)}</dd>
        </div>
      </dl>
      {children}
    </section>
  )
}
