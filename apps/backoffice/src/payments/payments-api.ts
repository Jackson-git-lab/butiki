import type { PaymentsComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type PaymentAccount = components["schemas"]["PaymentAccountResponse"]
export type PaymentAccountRequest = components["schemas"]["PaymentAccountRequest"]
export type PaymentAccountOptions = components["schemas"]["PaymentAccountOptions"]

const forShop = (shopId: string) => ({ params: { path: { shopId } } })

export function getPaymentAccount(shopId: string) {
  return call(() => withRefresh(() => api.payments.GET("/shops/{shopId}/payment-account", forShop(shopId))))
}

export function getPaymentOptions(shopId: string) {
  return call(() => withRefresh(() => api.payments.GET("/shops/{shopId}/payment-account/options", forShop(shopId))))
}

export function openPaymentAccount(shopId: string, body: PaymentAccountRequest) {
  return call(() =>
    withRefresh(() => api.payments.POST("/shops/{shopId}/payment-account", { ...forShop(shopId), body })),
  )
}

/** Envoie au nouveau numéro le code exigé pour remplacer celui déjà enregistré. */
export function sendNumberCode(shopId: string, payoutNumber: string) {
  return call(async () => {
    const result = await withRefresh(() =>
      api.payments.POST("/shops/{shopId}/payment-account/number-code", {
        ...forShop(shopId),
        body: { payoutNumber },
      }),
    )
    // 204 : pas de corps, mais c'est un succès.
    return result.response.status === 204 ? { ...result, data: true } : result
  })
}

/** Demande un lien de vérification, ou reprend une inscription interrompue. */
export function requestVerification(shopId: string) {
  return call(() => withRefresh(() => api.payments.POST("/shops/{shopId}/payment-account/compliance", forShop(shopId))))
}
