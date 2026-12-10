import type { CommerceComponents as components } from "@butiki/api-client"

export type PublicShop = components["schemas"]["PublicShopResponse"]
export type PublicProduct = components["schemas"]["PublicProduct"]
export type PublicProductPage = components["schemas"]["PublicProductPage"]

/** Passerelle de l'API, appelée côté serveur uniquement (le navigateur ne la voit pas). */
const API_URL = process.env.API_URL ?? "http://localhost:8080"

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
  return get<PublicShop>(`/public/shops/${encodeURIComponent(slug)}`, slug)
}

/** Produits en vente ; liste vide si la boutique n'est pas en ligne. */
export async function loadProducts(slug: string, page = 0): Promise<PublicProductPage> {
  const result = await get<PublicProductPage>(`/public/shops/${encodeURIComponent(slug)}/products?page=${page}`, slug)
  return result ?? { items: [], page: 0, size: 0, totalItems: 0, totalPages: 0 }
}
