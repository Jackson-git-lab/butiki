import type { CommerceComponents as components } from "@butiki/api-client"
import { setCountryCode } from "@butiki/ui/lib/countries"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Shop = components["schemas"]["ShopResponse"]
export type SellerLegalInfo = components["schemas"]["SellerLegalInfo"]

const forShop = (shopId: string) => ({ params: { path: { shopId } } })

/** La boutique du jeton, ou `null` si le compte n'en a pas encore. */
export async function currentShop(): Promise<Shop | null> {
  const me = await call(() => withRefresh(() => api.identity.GET("/me")))
  if (!me.shopId) return null
  const shop = await call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}", forShop(me.shopId!))))
  // Indicatif, devise et décimales de tout le back-office dérivent du pays de la boutique.
  if (shop.country) setCountryCode(shop.country)
  return shop
}

/** Informations légales enregistrées, ou `null` tant qu'elles n'ont pas été saisies (204). */
export async function legalInfo(shopId: string): Promise<SellerLegalInfo | null> {
  const result = await withRefresh(() => api.commerce.GET("/shops/{shopId}/legal", forShop(shopId)))
  if (result.response.status === 204) return null
  return call(async () => result)
}

export function saveLegalInfo(shopId: string, body: SellerLegalInfo) {
  return call(() => withRefresh(() => api.commerce.PUT("/shops/{shopId}/legal", { ...forShop(shopId), body })))
}

export function publish(shopId: string) {
  return call(() => withRefresh(() => api.commerce.POST("/shops/{shopId}/publish", forShop(shopId))))
}

export function unpublish(shopId: string) {
  return call(() => withRefresh(() => api.commerce.POST("/shops/{shopId}/unpublish", forShop(shopId))))
}
