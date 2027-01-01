import type { CommerceComponents as components } from "@butiki/api-client"
import { API_URL, visitorFetch } from "./visitor"

export type PublicShop = components["schemas"]["PublicShopResponse"]
export type PublicProduct = components["schemas"]["PublicProduct"]
export type PublicProductPage = components["schemas"]["PublicProductPage"]
export type PublicProductDetail = components["schemas"]["PublicProductDetail"]
export type Category = components["schemas"]["CategoryResponse"]
export type DeliveryOptions = components["schemas"]["DeliveryResponse"]
export type ShopAds = components["schemas"]["PublicAdsResponse"]
export type PublicAd = components["schemas"]["PublicAd"]

/** Pages régénérées au plus tard toutes les 60 s, ou dès que Commerce signale un changement (tag). */
export const REVALIDATE_SECONDS = 60
export const shopTag = (slug: string) => `shop:${slug}`

async function get<T>(path: string, slug: string): Promise<T | null> {
  const response = await fetch(`${API_URL}${path}`, {
    headers: { Accept: "application/json" },
    next: { revalidate: REVALIDATE_SECONDS, tags: [shopTag(slug)] },
  })
  if (response.status === 404) return null
  if (!response.ok) throw new Error(`API ${response.status} sur ${path}`)
  return (await response.json()) as T
}

/** La boutique de cette adresse, ou `null` si elle n'existe pas. */
export function loadShop(slug: string) {
  return get<PublicShop>(base(slug), slug)
}

const base = (slug: string) => `/public/shops/${encodeURIComponent(slug)}`

export interface ProductQuery {
  q?: string
  categoryId?: string
  page?: number
  /** Seulement les produits au prix barré. */
  promo?: boolean
}

/** Produits en vente (recherche plein texte avec `q`) ; liste vide si la boutique n'est pas en ligne. */
export async function loadProducts(slug: string, query: ProductQuery = {}): Promise<PublicProductPage> {
  const params = new URLSearchParams({ page: String(query.page ?? 0) })
  if (query.q) params.set("q", query.q)
  if (query.categoryId) params.set("categoryId", query.categoryId)
  if (query.promo) params.set("promo", "true")
  const result = await get<PublicProductPage>(`${base(slug)}/products?${params}`, slug)
  return result ?? { items: [], page: 0, size: 0, totalItems: 0, totalPages: 0 }
}

/** Fiche d'un produit en vente, ou `null` (absent, brouillon, archivé). */
export function loadProduct(slug: string, productId: string) {
  if (!/^[0-9a-f-]{36}$/i.test(productId)) return Promise.resolve(null)
  return get<PublicProductDetail>(`${base(slug)}/products/${productId}`, slug)
}

export async function loadCategories(slug: string): Promise<Category[]> {
  return (await get<Category[]>(`${base(slug)}/categories`, slug)) ?? []
}

/** Publicités affichées par la boutique ; rien si elle n'est pas en ligne. */
export async function loadAds(slug: string): Promise<ShopAds> {
  const ads = await get<ShopAds>(`${base(slug)}/ads`, slug)
  return ads ?? { slides: [], tiles: [], ticker: [] }
}

/** Livraison, retrait et moyens de paiement proposés par la boutique, ou `null` si elle n'est pas en ligne. */
export function loadDelivery(slug: string) {
  return get<DeliveryOptions>(`${base(slug)}/delivery`, slug)
}

export type TrackedOrder = components["schemas"]["TrackingView"]

/** Jeton d'un lien de suivi : 32 octets en base64url. Un autre format n'est même pas envoyé à l'API. */
/** Jeton remis à la commande (43 caractères) ou code court reçu par message (12). */
export const TRACKING_TOKEN = /^([A-Za-z0-9_-]{43}|[A-Za-z0-9]{12})$/

export type TrackingResult = { kind: "found"; order: TrackedOrder } | { kind: "missing" } | { kind: "busy" }

/**
 * Suivi d'une commande par son jeton. Jamais en cache : le lien est un secret et le statut change. `missing` couvre
 * le jeton malformé comme l'inconnu (l'API ne les distingue pas non plus) ; `busy` : trop de jetons inconnus venus
 * de la même adresse.
 */
export async function loadTracking(token: string): Promise<TrackingResult> {
  if (!TRACKING_TOKEN.test(token)) return { kind: "missing" }
  const response = await visitorFetch(`/public/tracking/${token}`)
  if (response.status === 404) return { kind: "missing" }
  if (response.status === 429) return { kind: "busy" }
  if (!response.ok) throw new Error("API " + response.status + " sur le suivi d'une commande")
  return { kind: "found", order: (await response.json()) as TrackedOrder }
}
