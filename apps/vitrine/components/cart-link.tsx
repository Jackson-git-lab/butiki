"use client"

import { plural } from "../lib/labels"
import { useCart } from "./cart-provider"

/** Lien vers le panier, avec le nombre d'articles. */
export function CartLink() {
  const { count, labels, locale } = useCart()
  return (
    <a
      href="/panier"
      className="relative inline-flex h-10 items-center gap-2 rounded-full px-3 text-sm font-medium hover:bg-muted"
      aria-label={plural(locale, count, labels.cart.linkOne, labels.cart.linkOther)}
    >
      <svg aria-hidden viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="1.8">
        <path d="M5 7h14l-1.2 10.2a2 2 0 0 1-2 1.8H8.2a2 2 0 0 1-2-1.8L5 7Z" />
        <path d="M9 7V6a3 3 0 0 1 6 0v1" />
      </svg>
      {count > 0 && (
        <span className="grid min-w-5 place-items-center rounded-full bg-[var(--shop-color)] px-1.5 text-xs font-semibold text-white tabular-nums">
          {count}
        </span>
      )}
    </a>
  )
}
