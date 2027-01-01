import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"
import { getPaymentAccount } from "../payments/payments-api"

export type Verification = components["schemas"]["VerificationResponse"]
export type DisplayedState = Verification["state"] | "REFUSED"

/** Un refus de Jèko n'est connu que du compte de paiement : la boutique, elle, voit seulement « en cours ». */
export async function loadVerification(shopId: string) {
  const verification = await call(() =>
    withRefresh(() => api.commerce.GET("/shops/{shopId}/verification", { params: { path: { shopId } } })),
  )
  let state: DisplayedState = verification.state
  if (state === "PENDING" || state === "NOT_VERIFIED") {
    // Le détail manque si Paiements ne répond pas : l'état de la boutique suffit alors.
    const account = await getPaymentAccount(shopId).catch(() => null)
    if (account?.status === "KYC_FAILED") state = "REFUSED"
  }
  return { state, badge: verification.identityVerified }
}
