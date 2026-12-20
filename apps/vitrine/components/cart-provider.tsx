"use client"

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  useSyncExternalStore,
  type ReactNode,
} from "react"
import { saveCart, validateCart, type CartResult } from "../app/boutique/[slug]/(shop)/panier/actions"
import type { Labels } from "../lib/labels"
import type { Market } from "../lib/market"
import { itemCount, loadSaved, storeSaved, type CartLine, type PricedCart, type SavedCart } from "../lib/cart"

interface CartContextValue extends Market {
  labels: Labels
  locale: string
  /** Identifiant du panier côté Commerce ; absent tant que le navigateur n'a pas été lu. */
  cartId?: string
  lines: CartLine[]
  priced?: PricedCart
  count: number
  /** Le dernier envoi à Commerce a échoué (hors connexion) : les prix affichés sont peut-être anciens. */
  offline: boolean
  /** La promesse se termine quand Commerce a reçu le panier (ou que l'envoi a échoué). */
  update: (change: (lines: CartLine[]) => CartLine[]) => Promise<void>
  validate: () => Promise<CartResult>
  /** Code promo gardé avec le panier ; Commerce dit s'il s'applique (`priced.discount` ou `priced.promoProblem`). */
  promoCode?: string
  /** Trop de codes essayés : Commerce refuse d'en examiner d'autres pour le moment. */
  promoTooMany: boolean
  /** Garde (ou, sans code, retire) le code promo et recalcule le panier. */
  setPromoCode: (code: string | undefined) => Promise<void>
  /** Vide le panier du navigateur : Commerce a déjà vidé le sien en enregistrant la commande. */
  clear: () => void
  /** Le navigateur est lu : avant, le rendu serveur et le premier rendu client sont identiques (vides). */
  ready: boolean
}

const noSubscription = () => () => {}

const CartContext = createContext<CartContextValue | null>(null)

export function useCart() {
  const value = useContext(CartContext)
  if (!value) throw new Error("useCart hors de CartProvider")
  return value
}

/**
 * Panier de la boutique : gardé dans le navigateur (il survit à une coupure de réseau), envoyé à Commerce à
 * chaque changement, qui renvoie prix et stock à jour.
 */
export function CartProvider({
  slug,
  locale,
  labels,
  country,
  currency,
  children,
}: Market & {
  slug: string
  locale: string
  labels: Labels
  children: ReactNode
}) {
  // Le panier est dans le navigateur : rien à afficher au rendu serveur, lu une fois l'hydratation faite.
  const mounted = useSyncExternalStore(
    noSubscription,
    () => true,
    () => false,
  )
  const stored = useMemo(() => (mounted ? loadSaved(slug) : null), [mounted, slug])
  const [changed, setSaved] = useState<SavedCart | null>(null)
  const saved = changed ?? stored
  const [offline, setOffline] = useState(false)
  const [promoTooMany, setPromoTooMany] = useState(false)
  const sending = useRef(0)
  const current = useRef<SavedCart | null>(null)
  const keep = useCallback(
    (cart: SavedCart) => {
      current.current = cart
      setSaved(cart)
      storeSaved(slug, cart)
    },
    [slug],
  )

  const send = useCallback(
    async (cart: SavedCart) => {
      const ticket = ++sending.current
      try {
        const result = cart.promoCode
          ? await saveCart(slug, cart.cartId, cart.lines, cart.promoCode)
          : await saveCart(slug, cart.cartId, cart.lines)
        // Une réponse plus ancienne que le dernier changement est ignorée.
        if (ticket !== sending.current) return
        setOffline(!result.cart)
        setPromoTooMany(!!result.promoTooMany)
        if (result.cart) keep({ ...cart, priced: result.cart })
      } catch {
        if (ticket === sending.current) setOffline(true)
      }
    },
    [keep, slug],
  )

  useEffect(() => {
    if (!stored) return
    current.current ??= stored
    // Prix et stock ont pu changer depuis la dernière visite : recalcul après le premier affichage.
    const refresh = () => {
      const cart = current.current ?? stored
      if (cart.lines.length > 0) void send(cart)
    }
    const timer = window.setTimeout(refresh, 0)
    window.addEventListener("online", refresh)
    return () => {
      window.clearTimeout(timer)
      window.removeEventListener("online", refresh)
    }
  }, [stored, send])

  const update = useCallback(
    (change: (lines: CartLine[]) => CartLine[]) => {
      const base = current.current ?? loadSaved(slug)
      const next = { ...base, lines: change(base.lines) }
      keep(next)
      return send(next)
    },
    [keep, slug, send],
  )

  const validate = useCallback(async () => {
    const cart = current.current ?? loadSaved(slug)
    const result = cart.promoCode
      ? await validateCart(slug, cart.cartId, cart.promoCode)
      : await validateCart(slug, cart.cartId)
    setPromoTooMany(!!result.promoTooMany)
    if (result.cart) keep({ ...cart, priced: result.cart })
    return result
  }, [keep, slug])

  const setPromoCode = useCallback(
    (code: string | undefined) => {
      const base = current.current ?? loadSaved(slug)
      const next: SavedCart = { cartId: base.cartId, lines: base.lines, priced: base.priced }
      if (code) next.promoCode = code
      if (!code) setPromoTooMany(false)
      keep(next)
      return send(next)
    },
    [keep, slug, send],
  )

  const clear = useCallback(() => {
    const base = current.current ?? loadSaved(slug)
    sending.current++
    keep({ cartId: base.cartId, lines: [] })
  }, [keep, slug])

  const value = useMemo<CartContextValue>(
    () => ({
      labels,
      locale,
      country,
      currency,
      cartId: saved?.cartId,
      ready: mounted,
      lines: saved?.lines ?? [],
      priced: saved?.priced,
      count: itemCount(saved?.lines ?? []),
      offline,
      update,
      validate,
      promoCode: saved?.promoCode,
      promoTooMany,
      setPromoCode,
      clear,
    }),
    [labels, locale, country, currency, saved, mounted, offline, promoTooMany, update, validate, setPromoCode, clear],
  )
  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}
