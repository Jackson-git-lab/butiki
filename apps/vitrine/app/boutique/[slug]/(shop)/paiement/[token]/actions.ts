"use server"

import { PAYMENT_TOKEN, trustedPaymentUrl, type PaymentResult, type PaymentState } from "../../../../../../lib/payment"

const API_URL = process.env.API_URL ?? "http://localhost:8080"

/** État du paiement d'une commande, lu chez Paiements. Jamais en cache : le lien est un secret. */
export async function readPayment(token: string): Promise<PaymentResult> {
  return call(token, "", "GET")
}

/** Nouvel essai après un échec ; un essai déjà ouvert est rendu tel quel. */
export async function retryPayment(token: string): Promise<PaymentResult> {
  return call(token, "/attempts", "POST")
}

async function call(token: string, path: string, method: "GET" | "POST"): Promise<PaymentResult> {
  if (!PAYMENT_TOKEN.test(token)) return { ok: true, payment: null }
  try {
    const response = await fetch(`${API_URL}/payments/public/${token}${path}`, {
      method,
      headers: { Accept: "application/json" },
      cache: "no-store",
    })
    if (response.ok) return { ok: true, payment: checked((await response.json()) as PaymentState) }
    if (response.status === 404) return { ok: true, payment: null }
    if (response.status === 409) return { ok: false, reason: "not-retryable" }
    if (response.status === 429) return { ok: false, reason: "busy" }
  } catch {
    // Passerelle injoignable : la page réessaiera.
  }
  return { ok: false, reason: "error" }
}

/** Le navigateur ne reçoit que l'adresse d'une page de paiement dont l'hôte est connu. */
function checked(payment: PaymentState): PaymentState {
  const { redirectUrl, ...rest } = payment
  if (!redirectUrl) return rest
  const url = trustedPaymentUrl(redirectUrl, process.env.JEKO_SIMULATOR === "true")
  return url ? { ...rest, redirectUrl: url } : { ...rest, untrusted: true }
}
