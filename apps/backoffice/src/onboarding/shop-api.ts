import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call, type Result } from "../auth/auth-api"

export type CreateShop = components["schemas"]["CreateShopRequest"]
export type ShopCategory = NonNullable<CreateShop["category"]>
export type ShopTemplate = NonNullable<CreateShop["template"]>
export type SlugAvailability = components["schemas"]["SlugAvailability"]

/**
 * Le jeton d'accès vit 15 minutes : l'assistant peut durer plus longtemps. Sur un 401, on renouvelle la session
 * une fois puis on rejoue l'appel.
 */
export async function withRefresh<T>(run: () => Promise<Result<T>>): Promise<Result<T>> {
  const first = await run()
  if (first.response.status !== 401) return first
  const { response } = await api.identity.POST("/auth/refresh")
  return response.ok ? run() : first
}

/** Le compte connecté, ou `null` sans session. */
export async function currentAccount() {
  const { data, response } = await withRefresh(() => api.identity.GET("/me"))
  if (response.status === 401) return null
  if (!response.ok || !data) throw new Error(`GET /me : ${response.status}`)
  return data
}

export function sendPhoneCode(phone: string) {
  return call(() => withRefresh(() => api.identity.POST("/me/phone", { body: { phone } })))
}

export function verifyPhone(phone: string, code: string) {
  return call(async () => {
    const result = await withRefresh(() => api.identity.POST("/me/phone/verify", { body: { phone, code } }))
    // 204 : pas de corps, mais c'est un succès.
    return result.response.ok ? { ...result, data: {} } : result
  })
}

export function slugAvailability(slug: string, signal?: AbortSignal) {
  return call(() => api.commerce.GET("/shops/slug-available", { params: { query: { slug } }, signal }))
}

/**
 * Crée la boutique, puis fait passer la session dessus : le nouveau jeton porte le rôle de propriétaire et l'identifiant
 * de la boutique.
 */
export async function createShop(body: CreateShop) {
  const shop = await call(() => withRefresh(() => api.commerce.POST("/shops", { body })))
  // Passe sur la nouvelle boutique, même pour qui travaillait déjà dans une autre.
  await api.identity.POST("/auth/shop", { body: { shopId: shop.id! } })
  return shop
}
