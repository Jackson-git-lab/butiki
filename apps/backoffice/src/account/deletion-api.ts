import type { IdentityComponents } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Deletion = IdentityComponents["schemas"]["AccountDeletion"]

export const deletionState = () => call(() => withRefresh(() => api.identity.GET("/me/deletion")))

export const requestDeletion = () => call(() => withRefresh(() => api.identity.POST("/me/deletion")))

/** La réponse est vide. */
export async function cancelDeletion() {
  await call(async () => {
    const { response, error } = await withRefresh(() => api.identity.DELETE("/me/deletion"))
    return { response, error, data: true }
  })
}

/** Annulation par le lien reçu, sans connexion. La réponse est vide. */
export async function cancelDeletionByLink(token: string) {
  await call(async () => {
    const { response, error } = await api.identity.POST("/auth/deletion/cancel", { body: { token } })
    return { response, error, data: true }
  })
}

export type DeletionError = "generic" | "offline" | "unavailable" | "signedOut" | "platformRole" | "started"

export const codeOf = (error: unknown) =>
  error instanceof AuthError && error.failure.kind === "problem" ? error.failure.code : null

export function deletionError(error: unknown): DeletionError {
  if (!(error instanceof AuthError)) return "generic"
  if (error.failure.kind !== "problem") return error.failure.kind
  switch (error.failure.code) {
    case "auth.required":
      return "signedOut"
    case "privacy.platform-role":
      return "platformRole"
    case "privacy.deletion-started":
      return "started"
    default:
      return "generic"
  }
}
