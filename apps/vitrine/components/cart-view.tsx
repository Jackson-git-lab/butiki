"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { fill, plural } from "../lib/labels"
import { useState } from "react"
import { acceptPrice, setQuantity, type PricedLine } from "../lib/cart"
import { useCart } from "./cart-provider"
import { PromoField } from "./promo-field"

/**
 * Panier : quantités, retrait, total recalculé par Commerce. « Valider » revérifie prix et stock ; chaque ligne
 * à corriger dit quoi faire.
 */
export function CartView({ whatsapp }: { whatsapp?: string }) {
  const { lines, priced, offline, update, validate, labels, currency } = useCart()
  const t = (key: Exclude<keyof typeof labels.cart, "promo">, values: Record<string, string | number> = {}) =>
    fill(labels.cart[key], values)
  const [state, setState] = useState<"idle" | "checking" | "ready" | "blocked" | "error">("idle")

  if (lines.length === 0) {
    return (
      <div className="flex flex-col items-start gap-4 py-10">
        <p className="text-lg">{t("empty")}</p>
        <a href="/produits" className="underline underline-offset-4">
          {t("continue")}
        </a>
      </div>
    )
  }

  const shown = priced?.lines ?? []
  const change = (line: PricedLine, quantity: number) => {
    setState("idle")
    update((current) => setQuantity(current, line.productId!, line.variantId, quantity))
  }

  async function check() {
    setState("checking")
    try {
      const result = await validate()
      setState(result.ok ? "ready" : result.cart ? "blocked" : "error")
    } catch {
      setState("error")
    }
  }

  // Commerce rend le total après remise ; sans remise, c'est le total des articles.
  const total = priced?.payableAmount ?? priced?.totalAmount ?? 0
  const discount = priced?.discount && priced.discountAmount ? priced : undefined
  const blockedOrder = offline || shown.some((l) => l.status !== "OK")
  const summary = shown
    .map((l) => `${l.quantity} × ${l.name}${l.variantLabel ? ` (${l.variantLabel})` : ""}`)
    .join("\n")

  return (
    <div className="grid grid-cols-1 gap-10 lg:grid-cols-[minmax(0,1fr)_22rem]">
      <ul className="divide-y divide-border/70">
        {shown.map((line) => (
          <li key={`${line.productId}:${line.variantId ?? ""}`} className="flex gap-4 py-5">
            <div className="size-20 shrink-0 overflow-hidden rounded-[var(--shop-radius)] bg-[#f3f2ef]">
              {line.imageUrl && <img src={line.imageUrl} alt="" className="size-full object-cover" />}
            </div>
            <div className="flex flex-1 flex-col gap-2">
              <div className="flex justify-between gap-3">
                <div>
                  <p className="font-medium">{line.name ?? t("unknownProduct")}</p>
                  {line.variantLabel && <p className="text-sm text-muted-foreground">{line.variantLabel}</p>}
                </div>
                <p className="font-medium tabular-nums">{formatMoney(line.totalAmount ?? 0, currency)}</p>
              </div>
              <LineProblem
                line={line}
                onQuantity={(q) => change(line, q)}
                onAccept={() => {
                  setState("idle")
                  update((current) => acceptPrice(current, line.productId!, line.variantId, line.unitPriceAmount ?? 0))
                }}
              />
              {line.status !== "UNAVAILABLE" && (
                <div className="flex items-center gap-3">
                  <div className="inline-flex items-center rounded-full shadow-[inset_0_0_0_1px_var(--border)]">
                    <button
                      type="button"
                      onClick={() => change(line, (line.quantity ?? 1) - 1)}
                      aria-label={t("decrease", { name: line.name ?? "" })}
                      className="grid size-10 place-items-center"
                    >
                      −
                    </button>
                    <span className="w-8 text-center tabular-nums" aria-live="polite">
                      {line.quantity}
                    </span>
                    <button
                      type="button"
                      onClick={() => change(line, (line.quantity ?? 0) + 1)}
                      aria-label={t("increase", { name: line.name ?? "" })}
                      className="grid size-10 place-items-center"
                    >
                      +
                    </button>
                  </div>
                  <button
                    type="button"
                    onClick={() => change(line, 0)}
                    className="text-sm text-muted-foreground underline underline-offset-4"
                  >
                    {t("remove")}
                  </button>
                </div>
              )}
            </div>
          </li>
        ))}
      </ul>

      <aside className="flex h-fit flex-col gap-4 rounded-[var(--shop-radius)] bg-card p-6 lg:sticky lg:top-8">
        <PromoField />
        {discount && (
          <dl className="flex flex-col gap-2 border-t border-border/70 pt-4 text-sm">
            <div className="flex justify-between">
              <dt className="text-muted-foreground">{labels.cart.promo.subtotal}</dt>
              <dd className="tabular-nums">{formatMoney(discount.totalAmount ?? 0, currency)}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-muted-foreground">
                {fill(labels.cart.promo.discount, { code: discount.discount?.code ?? "" })}
              </dt>
              <dd className="tabular-nums">{`−${formatMoney(discount.discountAmount ?? 0, currency)}`}</dd>
            </div>
          </dl>
        )}
        <div className="flex items-baseline justify-between text-lg">
          <span>{t("total")}</span>
          <span className="font-semibold tabular-nums">{formatMoney(total, currency)}</span>
        </div>
        {offline && <p className="text-sm text-muted-foreground">{t("offline")}</p>}
        <a
          href="/commande"
          aria-disabled={blockedOrder}
          tabIndex={blockedOrder ? -1 : undefined}
          className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white aria-disabled:pointer-events-none aria-disabled:opacity-50"
        >
          {t("order")}
        </a>
        <button
          type="button"
          onClick={check}
          disabled={state === "checking" || offline}
          className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] px-6 font-semibold shadow-[inset_0_0_0_1px_var(--border)] disabled:opacity-50"
        >
          {state === "checking" ? t("checking") : t("validate")}
        </button>
        <p role="status" className="text-sm">
          {state === "blocked" && t("blocked")}
          {state === "error" && t("error")}
          {state === "ready" && t("ready")}
        </p>
        {state === "ready" && whatsapp && (
          <a
            href={`https://wa.me/${whatsapp}?text=${encodeURIComponent(t("whatsappMessage", { summary, total: formatMoney(total, currency) }))}`}
            target="_blank"
            rel="noreferrer"
            className="inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] px-6 font-semibold shadow-[inset_0_0_0_1px_var(--border)]"
          >
            {t("orderWhatsapp")}
          </a>
        )}
      </aside>
    </div>
  )
}

function LineProblem({
  line,
  onQuantity,
  onAccept,
}: {
  line: PricedLine
  onQuantity: (quantity: number) => void
  onAccept: () => void
}) {
  const { labels, locale, currency } = useCart()
  const t = (key: Exclude<keyof typeof labels.cart, "promo">, values: Record<string, string | number> = {}) =>
    fill(labels.cart[key], values)
  const action = "self-start text-sm font-semibold underline underline-offset-4"
  switch (line.status) {
    case "UNAVAILABLE":
      return (
        <div className="flex flex-col gap-1 text-sm text-destructive">
          <p>{t("unavailable")}</p>
          <button type="button" onClick={() => onQuantity(0)} className={action}>
            {t("remove")}
          </button>
        </div>
      )
    case "INSUFFICIENT_STOCK":
      return (
        <div className="flex flex-col gap-1 text-sm text-destructive">
          <p>
            {line.available
              ? plural(locale, line.available, labels.cart.onlyLeftOne, labels.cart.onlyLeftOther)
              : t("soldOut")}
          </p>
          <button type="button" onClick={() => onQuantity(line.available ?? 0)} className={action}>
            {line.available ? t("adjust", { count: line.available }) : t("remove")}
          </button>
        </div>
      )
    case "PRICE_CHANGED":
      return (
        <div className="flex flex-col gap-1 text-sm text-warning">
          <p>
            {t("priceChanged", {
              before: formatMoney(line.previousPriceAmount ?? 0, currency),
              after: formatMoney(line.unitPriceAmount ?? 0, currency),
            })}
          </p>
          <button type="button" onClick={onAccept} className={action}>
            {t("acceptPrice")}
          </button>
        </div>
      )
    default:
      return null
  }
}
