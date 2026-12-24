import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

/** Nombre de clients qui ont accepté les offres par SMS. */
export async function countSmsSubscribers(shopId: string) {
  const result = await call(() =>
    withRefresh(() => api.commerce.GET("/shops/{shopId}/sms-subscribers", { params: { path: { shopId } } })),
  )
  return result.count
}
