import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Closure = components["schemas"]["ClosureResponse"]

const forShop = (shopId: string) => ({ params: { path: { shopId } } })

/** Ferme la boutique ; l'API demande une authentification récente et le nom exact de la boutique. */
export function closeShop(shopId: string, name: string) {
  return call(() =>
    withRefresh(() => api.commerce.POST("/shops/{shopId}/closure", { ...forShop(shopId), body: { name } })),
  )
}

/** Où en est la fermeture d'une boutique fermée. */
export function getClosure(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/closure", forShop(shopId))))
}
