import { api } from "../api"
import { AuthError, call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

/**
 * Chaque service rend sa part des données de la personne connectée ; le fichier est assemblé ici, rien n'est gardé
 * sur les serveurs. S'il manque une part, pas de fichier : un export incomplet passerait pour complet. La part du
 * compte vient en premier, c'est elle qui prévient le titulaire.
 */
export async function collectMyData() {
  const account = await call(() => withRefresh(() => api.identity.GET("/me/export")))
  const commerce = await call(() => withRefresh(() => api.commerce.GET("/orders/mine/export")))
  const payments = await call(() => withRefresh(() => api.payments.GET("/payments/mine/export")))
  return { exportedAt: account.exportedAt, account, commerce, payments }
}

export type ExportFailure =
  | { key: "generic" | "offline" | "unavailable" | "signedOut" }
  | { key: "reauthentication" }
  | { key: "limit"; hours: number }

export function exportFailure(error: unknown): ExportFailure {
  if (!(error instanceof AuthError)) return { key: "generic" }
  const failure = error.failure
  if (failure.kind === "offline") return { key: "offline" }
  if (failure.kind === "unavailable") return { key: "unavailable" }
  switch (failure.code) {
    case "auth.reauthentication-required":
    case "mfa.required":
      return { key: "reauthentication" }
    case "auth.required":
      return { key: "signedOut" }
    case "privacy.export-limit":
      return { key: "limit", hours: Math.max(1, Math.ceil((failure.retryAfterSeconds ?? 0) / 3600)) }
    default:
      return { key: "generic" }
  }
}
