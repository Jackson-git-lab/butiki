import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type ShopTheme = components["schemas"]["ShopTheme"]
export type AppearanceRequest = components["schemas"]["AppearanceRequest"]

export function saveAppearance(shopId: string, body: AppearanceRequest) {
  return call(() =>
    withRefresh(() => api.commerce.PUT("/shops/{shopId}/theme", { params: { path: { shopId } }, body })),
  )
}
