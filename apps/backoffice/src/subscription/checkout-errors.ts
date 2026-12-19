import { AuthError } from "../auth/auth-api"

export type CheckoutErrorKey =
  | "generic"
  | "offline"
  | "unavailable"
  | "ownerOnly"
  | "amountChanged"
  | "paymentUnavailable"
  | "notDue"
  | "closed"
  | "invalid"

const BY_CODE: Record<string, CheckoutErrorKey> = {
  "auth.forbidden": "ownerOnly",
  "subscription.amount-changed": "amountChanged",
  "subscription.payment-unavailable": "paymentUnavailable",
  "subscription.not-due": "notDue",
  "subscription.closed": "closed",
  "subscription.checkout-invalid": "invalid",
}

/** Message d'un paiement refusé : le code stable de l'API est traduit, jamais son texte. */
export function checkoutErrorKey(error: unknown): CheckoutErrorKey {
  if (!(error instanceof AuthError)) return "generic"
  const failure = error.failure
  if (failure.kind === "offline") return "offline"
  if (failure.kind === "unavailable") return "unavailable"
  return BY_CODE[failure.code] ?? "generic"
}
