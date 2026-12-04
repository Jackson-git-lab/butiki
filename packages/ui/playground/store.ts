/*
 * État du prototype partagé entre les écrans (essai, offre, publication, paiements).
 * Rien n'est envoyé à un serveur : tout revient à zéro au rechargement de la page.
 */
import { useSyncExternalStore } from "react"
import { applyCountry, DEMO_SLIDES, DEMO_TICKER, DEMO_TILES, promosExample, shopExample, teamExample, zonesExample, type AdSlide, type AdTile, type DeliveryZone, type PromoCode, type TeamMember, type TemplateId } from "./data"

export type PlanId = "essentiel" | "pro" | "business"
/** Connexion d'un compte marchand du commerçant (Butiki ne détient jamais l'argent). */
export type Connection = { connected: boolean; label: string | null }

/** Une ligne du panier d'un client de la boutique. */
export interface CartLine {
  key: string
  productId: string
  options: Record<string, string>
  qty: number
}

export interface Delivery {
  name: string
  phone: string
  mode: "livraison" | "retrait"
  city: string
  area: string
  landmark: string
}

export type PayMethod = "wave" | "carte" | "livraison"

/** Commande passée dans la boutique d'exemple (rien n'est envoyé). */
export interface PlacedOrder {
  id: string
  lines: CartLine[]
  delivery: Delivery
  method: PayMethod
  subtotal: number
  shipping: number
  discount: number
  promo: string | null
  total: number
  /** Heure de début de la réservation des articles (15 min pour payer). */
  reservedAt: number
}

/** Compte du commerçant : Google gère l'authentification, ou un code reçu par e-mail ou SMS. */
export interface Session {
  provider: "google" | "email" | "telephone"
  name: string
  email: string | null
  phone?: string
  /** Numéro vérifié par SMS : obligatoire pour ouvrir une boutique (un numéro = un seul essai). */
  phoneVerified: boolean
}

/** Vérification d'identité du commerçant, demandée avant d'encaisser en ligne. */
export type KycState = "aucune" | "examen" | "verifiee" | "refusee"

/** Informations que la loi oblige le vendeur à afficher (loi ivoirienne n° 2013-546, art. 5 et 6). */
export interface SellerLegal {
  /** Nom du commerçant ou raison sociale. */
  name: string
  address: string
  email: string
  phone: string
  /** Facultatifs : seulement pour une entreprise immatriculée ou assujettie à la TVA. */
  rccm: string
  ncc: string
  capital: string
  /** Les prix affichés incluent les taxes. */
  taxesIncluded: boolean
}

export interface ProtoState {
  /** Langue de la boutique côté client (par défaut, celle du pays). */
  storeLang: "fr" | "en" | null
  /** Langue de l'espace commerçant (par défaut, celle du pays). */
  adminLang: "fr" | "en" | null
  /** Notifications déjà lues par le commerçant. */
  notifRead: string[]
  /** Informations légales du vendeur ; null tant qu'elles ne sont pas remplies. */
  legal: SellerLegal | null
  /** Acceptation des conditions d'utilisation (signature électronique simple, art. 36) : version et date. */
  termsAccepted: { version: string; at: string; via: string } | null
  /** Commerçant connecté. */
  session: Session | null
  /** Validation en deux étapes : par application d'authentification, par SMS, ou désactivée. */
  twoStep: "app" | "sms" | null
  kyc: KycState
  /** Numéros de clients bloqués par le commerçant (plus de paiement à la livraison). */
  blocked: string[]
  /** Pays de la boutique (code ISO) : indicatif, numéros, devise, villes. */
  country: string
  shopName: string
  /** Couleur des boutons de la boutique, choisie à la création. */
  shopColor: string
  plan: PlanId | null
  published: boolean
  wave: Connection
  card: Connection
  cod: boolean
  /** Simulation : Wave ne répond plus, il est masqué de la boutique. */
  waveDown: boolean
  cart: CartLine[]
  /** Le mini-panier latéral est ouvert. */
  cartOpen: boolean
  delivery: Delivery | null
  order: PlacedOrder | null
  /* Réglages du commerçant */
  zones: DeliveryZone[]
  pickup: boolean
  freeFrom: number
  /** Le commerçant a vérifié et enregistré ses zones de livraison (étape du guide de démarrage). */
  deliverySet: boolean
  promos: PromoCode[]
  team: TeamMember[]
  template: TemplateId
  /** Publicités de l'accueil : carrousel, emplacements, bandeau défilant. */
  ads: { slides: AdSlide[]; tiles: AdTile[]; ticker: string[]; edited: boolean }
  /** Vente flash : fin du compte à rebours (horodatage) ; null = pas de vente flash. */
  flashEndsAt: number | null
  tagline: string
  /* Côté client de la boutique */
  /** Code promo saisi dans le panier. */
  promo: string | null
  /** Client connecté à son compte (facultatif : on peut commander en invité). */
  account: { name: string; phone: string } | null
  /** Produits mis en favori par le client (sur son téléphone). */
  favorites: string[]
  /** Produits vus récemment, du plus récent au plus ancien. */
  viewed: string[]
}

let state: ProtoState = {
  storeLang: null,
  adminLang: null,
  notifRead: [],
  legal: null,
  termsAccepted: { version: "projet du 3 décembre 2026", at: "20 nov. 2026 à 10\u00a0h\u00a014", via: "compte Google vérifié" },
  session: { provider: "google", name: "Commerçant exemple", email: "commercant.exemple@gmail.com", phone: shopExample.phone, phoneVerified: true },
  twoStep: null,
  kyc: "aucune",
  blocked: [],
  country: "CI",
  shopName: "Boutique exemple",
  shopColor: "#3a2fa8",
  plan: null,
  published: false,
  wave: { connected: false, label: null },
  card: { connected: false, label: null },
  cod: false,
  waveDown: false,
  cart: [],
  cartOpen: false,
  delivery: null,
  order: null,
  zones: zonesExample,
  pickup: true,
  deliverySet: false,
  freeFrom: shopExample.freeShippingFrom,
  promos: promosExample,
  team: teamExample,
  template: "mode",
  ads: { slides: DEMO_SLIDES.mode, tiles: DEMO_TILES, ticker: DEMO_TICKER, edited: false },
  flashEndsAt: Date.now() + (2 * 24 + 14) * 3600 * 1000,
  tagline: shopExample.tagline,
  promo: null,
  account: null,
  favorites: [],
  viewed: [],
}
const listeners = new Set<() => void>()

export function setProto(patch: Partial<ProtoState>) {
  // Changer de pays change aussi les zones de livraison d'exemple et vide le panier.
  if (patch.country && patch.country !== state.country) {
    applyCountry(patch.country)
    patch = { zones: zonesExample, team: teamExample, cart: [], delivery: null, order: null, promo: null, storeLang: null, adminLang: null, ...patch }
  }
  // Changer de modèle remplace les bannières d'exemple, tant que le commerçant ne les a pas modifiées.
  if (patch.template && patch.template !== state.template && !state.ads.edited && !patch.ads) {
    patch = { ...patch, ads: { ...state.ads, slides: DEMO_SLIDES[patch.template] } }
  }
  state = { ...state, ...patch }
  listeners.forEach((l) => l())
}

export function useProto(): ProtoState {
  return useSyncExternalStore(
    (l) => {
      listeners.add(l)
      return () => listeners.delete(l)
    },
    () => state,
  )
}

export function getProto(): ProtoState {
  return state
}

/* ------------------------------- Panier ------------------------------- */

export const lineKey = (productId: string, options: Record<string, string>) =>
  [productId, ...Object.entries(options).map(([k, v]) => `${k}=${v}`)].join("|")

export function addToCart(productId: string, options: Record<string, string>, qty: number, max: number) {
  const key = lineKey(productId, options)
  const cart = [...state.cart]
  const i = cart.findIndex((l) => l.key === key)
  if (i >= 0) cart[i] = { ...cart[i]!, qty: Math.min(max, cart[i]!.qty + qty) }
  else cart.push({ key, productId, options, qty: Math.min(max, qty) })
  setProto({ cart, cartOpen: true })
}

export function setLineQty(key: string, qty: number) {
  setProto({ cart: qty <= 0 ? state.cart.filter((l) => l.key !== key) : state.cart.map((l) => (l.key === key ? { ...l, qty } : l)) })
}

export const cartCount = (cart: CartLine[]) => cart.reduce((n, l) => n + l.qty, 0)

export function toggleFavorite(id: string) {
  setProto({ favorites: state.favorites.includes(id) ? state.favorites.filter((x) => x !== id) : [id, ...state.favorites] })
}

export function markViewed(id: string) {
  if (state.viewed[0] === id) return
  setProto({ viewed: [id, ...state.viewed.filter((x) => x !== id)].slice(0, 12) })
}

// Raccourci pour les tests automatisés du prototype (jamais dans le produit).
if ((import.meta as unknown as { env?: { DEV?: boolean } }).env?.DEV) (window as unknown as { __butiki: unknown }).__butiki = { setProto }
