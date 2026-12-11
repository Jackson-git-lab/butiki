"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { useState } from "react"
import { addLine } from "../lib/cart"
import type { PublicProductDetail } from "../lib/storefront"
import { useCart } from "./cart-provider"

/** Choix des options (les valeurs épuisées sont barrées), quantité, ajout au panier. */
export function AddToCart({ detail }: { detail: PublicProductDetail }) {
  const { update, labels, currency } = useCart()
  const t = (key: keyof typeof labels.product) => labels.product[key]
  const product = detail.product!
  const options = Object.entries(product.options ?? {})
  const variants = detail.variants ?? []
  const [chosen, setChosen] = useState<Record<string, string>>({})
  const [quantity, setQuantity] = useState(1)
  const [added, setAdded] = useState(false)

  const variant =
    options.length === 0
      ? undefined
      : variants.find((v) => options.every(([name]) => v.options?.[name] === chosen[name]))
  const complete = options.length === 0 || variant != null
  const inStock = options.length === 0 ? product.inStock : (variant?.inStock ?? true)
  const price = variant?.priceAmount ?? product.priceAmount ?? 0

  function add() {
    update((lines) =>
      addLine(lines, { productId: product.id!, variantId: variant?.id, quantity, seenPriceAmount: price }),
    )
    setAdded(true)
  }

  return (
    <div className="flex flex-col gap-6">
      {options.map(([name, values]) => (
        <fieldset key={name} className="flex flex-col gap-2">
          <legend className="mb-2 text-sm font-semibold">{name}</legend>
          <div className="flex flex-wrap gap-2">
            {values.map((value) => {
              const available = variants.some((v) => v.options?.[name] === value && v.inStock)
              const selected = chosen[name] === value
              return (
                <button
                  key={value}
                  type="button"
                  aria-pressed={selected}
                  onClick={() => {
                    setChosen((c) => ({ ...c, [name]: value }))
                    setAdded(false)
                  }}
                  className={[
                    "inline-flex h-11 min-w-11 items-center justify-center rounded-[var(--shop-radius)] px-4 text-sm",
                    selected
                      ? "font-semibold shadow-[inset_0_0_0_2px_var(--shop-color)]"
                      : "shadow-[inset_0_0_0_1px_var(--border)]",
                    available ? "" : "text-muted-foreground line-through",
                  ].join(" ")}
                >
                  {value}
                  {!available && <span className="sr-only">{t("valueSoldOut")}</span>}
                </button>
              )
            })}
          </div>
        </fieldset>
      ))}

      {variant && variant.priceAmount !== product.priceAmount && (
        <p className="text-lg font-semibold tabular-nums">{formatMoney(price, currency)}</p>
      )}

      <div className="flex items-stretch gap-3">
        <label className="sr-only" htmlFor="quantity">
          {t("quantity")}
        </label>
        <select
          id="quantity"
          value={quantity}
          onChange={(e) => setQuantity(Number(e.target.value))}
          className="h-12 rounded-[var(--shop-radius)] border border-input bg-card px-3 text-base tabular-nums"
        >
          {Array.from({ length: 10 }, (_, i) => i + 1).map((n) => (
            <option key={n} value={n}>
              {n}
            </option>
          ))}
        </select>
        <button
          type="button"
          onClick={add}
          disabled={!complete || !inStock}
          className="inline-flex h-12 flex-1 items-center justify-center rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white disabled:opacity-50"
        >
          {!complete ? t("chooseOptions") : inStock ? t("addToCart") : t("soldOut")}
        </button>
      </div>
      <p role="status" className="text-sm">
        {added && (
          <>
            {t("added")}{" "}
            <a href="/panier" className="font-semibold underline underline-offset-4">
              {t("seeCart")}
            </a>
          </>
        )}
      </p>
    </div>
  )
}
