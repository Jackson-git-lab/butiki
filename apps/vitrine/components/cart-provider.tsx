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
import { saveCart, validateCart, type CartResult } from "../app/boutique/[slug]/panier/actions"
import { itemCount, loadSaved, storeSaved, type CartLine, type PricedCart, type SavedCart } from "../lib/cart"

interface CartContextValue {
  lines: CartLine[]
  priced?: PricedCart
  count: number
  /** Le dernier envoi à Commerce a échoué (hors connexion) : les prix affichés sont peut-être anciens. */
  offline: boolean
  update: (change: (lines: CartLine[]) => CartLine[]) => void
  validate: () => Promise<CartResult>
}

const noSubscription = () => () => {}

/** Hors d'une boutique en ligne (aperçu, tests) : panier vide, sans effet. */
const EMPTY: CartContextValue = {
  lines: [],
  count: 0,
  offline: false,
  update: () => {},
  validate: async () => ({ ok: false }),
}

const CartContext = createContext<CartContextValue>(EMPTY)

export function useCart() {
  return useContext(CartContext)
}

/**
 * Panier de la boutique : gardé dans le navigateur (il survit à une coupure de réseau), envoyé à Commerce à
 * chaque changement, qui renvoie prix et stock à jour.
 */
export function CartProvider({ slug, children }: { slug: string; children: ReactNode }) {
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
        const result = await saveCart(slug, cart.cartId, cart.lines)
        // Une réponse plus ancienne que le dernier changement est ignorée.
        if (ticket !== sending.current) return
        setOffline(!result.cart)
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
      void send(next)
    },
    [keep, slug, send],
  )

  const validate = useCallback(async () => {
    const cart = current.current ?? loadSaved(slug)
    const result = await validateCart(slug, cart.cartId)
    if (result.cart) keep({ ...cart, priced: result.cart })
    return result
  }, [keep, slug])

  const value = useMemo<CartContextValue>(
    () => ({
      lines: saved?.lines ?? [],
      priced: saved?.priced,
      count: itemCount(saved?.lines ?? []),
      offline,
      update,
      validate,
    }),
    [saved, offline, update, validate],
  )
  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}
