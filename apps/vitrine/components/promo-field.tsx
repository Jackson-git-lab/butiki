"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { useId, useState } from "react"
import { cleanPromoCode } from "../lib/cart"
import { fill } from "../lib/labels"
import { promoReasonText } from "../lib/promo"
import { useCart } from "./cart-provider"

/**
 * Champ « Code promo » du panier. Le code est gardé avec le panier ; Commerce dit s'il s'applique et de combien :
 * rien n'est calculé ici, seul le motif du refus est traduit.
 */
export function PromoField() {
  const { labels, currency, priced, promoCode, promoTooMany, offline, setPromoCode } = useCart()
  const t = labels.cart.promo
  const inputId = useId()
  const messageId = useId()
  const [value, setValue] = useState(promoCode ?? "")
  const [pending, setPending] = useState(false)

  const problem = promoCode ? priced?.promoProblem : undefined
  const message = promoTooMany
    ? t.tooMany
    : promoCode && offline
      ? t.failed
      : problem
        ? promoReasonText(t, problem.reason, problem.minOrderAmount, (amount) => formatMoney(amount, currency))
        : ""
  const applied = promoCode && !message ? priced?.discount?.code : undefined

  async function apply(event: React.FormEvent) {
    event.preventDefault()
    const code = cleanPromoCode(value)
    if (!code) return
    setValue(code)
    setPending(true)
    try {
      await setPromoCode(code)
    } finally {
      setPending(false)
    }
  }

  async function remove() {
    setValue("")
    await setPromoCode(undefined)
  }

  const button =
    "inline-flex h-11 min-w-11 items-center justify-center rounded-[var(--shop-radius)] px-4 text-sm font-semibold shadow-[inset_0_0_0_1px_var(--border)] disabled:opacity-50"
  return (
    <form onSubmit={apply} className="flex flex-col gap-2" noValidate>
      <label htmlFor={inputId} className="text-sm font-medium">
        {t.label}
      </label>
      <div className="flex gap-2">
        <input
          id={inputId}
          type="text"
          value={value}
          onChange={(event) => setValue(event.target.value)}
          maxLength={64}
          autoCapitalize="characters"
          autoComplete="off"
          spellCheck={false}
          aria-invalid={message ? true : undefined}
          aria-describedby={messageId}
          className="h-11 min-w-0 flex-1 rounded-[var(--shop-radius)] bg-background px-3 uppercase shadow-[inset_0_0_0_1px_var(--border)] placeholder:normal-case"
        />
        <button type="submit" disabled={pending || !cleanPromoCode(value)} className={button}>
          {pending ? t.applying : t.apply}
        </button>
      </div>
      {promoCode && (
        <button type="button" onClick={remove} className={`${button} self-start`}>
          {t.remove}
        </button>
      )}
      <p id={messageId} role="alert" className="text-sm text-destructive empty:hidden">
        {message}
      </p>
      <p aria-live="polite" className="text-sm empty:hidden">
        {applied && fill(t.applied, { code: applied })}
      </p>
    </form>
  )
}
