import type { PaymentState } from "./subscription-api"

export type PaymentScreen = "opening" | "waiting" | "success" | "failed" | "timeout" | "unavailable" | "mismatch"

/** Temps laissé à la demande pour être enregistrée et ouverte chez le prestataire. */
export const OPENING_MILLIS = 10_000

/** Hôtes vers lesquels le navigateur peut être envoyé, sous-domaines compris (comme dans Paiements). */
const PAYMENT_HOSTS = ["jeko.africa", "wave.com"]

/** L'adresse, si c'est une page de paiement attendue : l'adresse reçue n'est jamais suivie sans ce contrôle. */
export function trustedPaymentUrl(url: string): string | null {
  let parsed: URL
  try {
    parsed = new URL(url)
  } catch {
    return null
  }
  if (parsed.username || parsed.password || parsed.protocol !== "https:") return null
  const host = parsed.hostname
  return PAYMENT_HOSTS.some((allowed) => host === allowed || host.endsWith(`.${allowed}`)) ? parsed.href : null
}

/**
 * L'écran à montrer d'après ce que dit Paiements, jamais d'après l'adresse de retour.
 *
 * @param elapsed temps depuis le début de la lecture de ce paiement, en millisecondes
 */
export function paymentScreen(payment: PaymentState | null, elapsed: number): PaymentScreen {
  const starting = elapsed < OPENING_MILLIS
  if (!payment) return starting ? "opening" : "unavailable"
  switch (payment.status) {
    case "CREATED":
      return starting ? "opening" : "unavailable"
    case "REQUESTED":
      if (!payment.redirectUrl) return "timeout"
      return trustedPaymentUrl(payment.redirectUrl) ? "waiting" : "unavailable"
    case "SUCCEEDED":
      return "success"
    case "FAILED":
      return "failed"
    case "REQUEST_FAILED":
      return "unavailable"
    case "AMOUNT_MISMATCH":
      return "mismatch"
    case "EXPIRED":
    case "ABANDONED":
      return "timeout"
  }
}

/** Délai avant la lecture suivante, ou `null` si le résultat ne changera plus. */
export function nextPollDelay(payment: PaymentState | null, elapsed: number): number | null {
  switch (paymentScreen(payment, elapsed)) {
    case "opening":
      return 1_000
    case "waiting":
      return elapsed < 60_000 ? 3_000 : 5_000
    case "unavailable":
      return payment?.status === "REQUEST_FAILED" ? null : elapsed < 120_000 ? 5_000 : 15_000
    case "timeout":
      // Un paiement validé au dernier moment peut encore arriver.
      return payment?.status !== "ABANDONED" && elapsed < 20 * 60_000 ? 15_000 : null
    default:
      return null
  }
}

/** Jeton de paiement : deux fois 16 octets en base64url, séparés par un point. */
export const PAYMENT_TOKEN = /^[A-Za-z0-9_-]{22}\.[A-Za-z0-9_-]{22}$/
