import { AuthError } from "../auth/auth-api"

/** Date et heure dans la langue de l'interface. */
export function formatDate(iso: string, language: string) {
  return new Date(iso).toLocaleString(language, { dateStyle: "medium", timeStyle: "short" })
}

export type ErrorKey =
  | "errors.generic"
  | "errors.offline"
  | "errors.unavailable"
  | "errors.forbidden"
  | "errors.conflict"
  | "errors.change"
  | "refund.errors.generic"

/** Clé du message pour un échec : hors connexion, serveur muet, ou refus métier connu. */
export function failureKey(error: unknown, fallback: ErrorKey = "errors.generic"): ErrorKey {
  if (error instanceof AuthError) {
    const failure = error.failure
    if (failure.kind === "offline") return "errors.offline"
    if (failure.kind === "unavailable") return "errors.unavailable"
    if (failure.code === "order.transition-forbidden") return "errors.forbidden"
    if (failure.code === "order.conflict") return "errors.conflict"
  }
  return fallback
}

/** Vrai si le refus demande de relire la commande (statut changé entre-temps). */
export function isStale(error: unknown) {
  return (
    error instanceof AuthError &&
    error.failure.kind === "problem" &&
    (error.failure.code === "order.transition-forbidden" || error.failure.code === "order.conflict")
  )
}
