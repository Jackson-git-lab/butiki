import type { PaymentsComponents } from "@butiki/api-client"

export type PaymentMethod = "WAVE" | "CASH_ON_DELIVERY"

export type PaymentState = PaymentsComponents["schemas"]["PaymentStatusResponse"] & {
  /** La page de paiement annoncée n'est pas celle d'un domaine connu : elle n'est pas transmise. */
  untrusted?: boolean
}

export type PaymentResult =
  /** `payment` absent : lien inconnu, ou demande pas encore enregistrée. */
  { ok: true; payment: PaymentState | null } | { ok: false; reason: "busy" | "not-retryable" | "error" }

export type PaymentScreenName =
  "opening" | "waiting" | "success" | "failed" | "timeout" | "unavailable" | "mismatch" | "missing"

/** Jeton d'un lien de paiement : deux fois 16 octets en base64url, séparés par un point. */
export const PAYMENT_TOKEN = /^[A-Za-z0-9_-]{22}\.[A-Za-z0-9_-]{22}$/

/** Temps laissé à la demande pour être enregistrée et ouverte chez le prestataire. */
export const OPENING_MILLIS = 10_000

/** Hôtes vers lesquels le navigateur peut être envoyé, sous-domaines compris (comme dans Paiements). */
const PAYMENT_HOSTS = ["jeko.africa", "wave.com"]

/** L'adresse, si c'est une page de paiement attendue. Avec le faux prestataire, `localhost` est accepté. */
export function trustedPaymentUrl(url: string, simulator = false): string | null {
  let parsed: URL
  try {
    parsed = new URL(url)
  } catch {
    return null
  }
  if (parsed.username || parsed.password) return null
  const host = parsed.hostname
  if (simulator && host === "localhost" && (parsed.protocol === "http:" || parsed.protocol === "https:")) {
    return parsed.href
  }
  const known = PAYMENT_HOSTS.some((allowed) => host === allowed || host.endsWith(`.${allowed}`))
  return parsed.protocol === "https:" && known ? parsed.href : null
}

/**
 * L'écran à montrer d'après ce que dit Paiements, jamais d'après l'adresse de retour.
 *
 * @param elapsed temps depuis le début de la lecture de ce paiement, en millisecondes
 * @param ordered cette commande a été passée depuis ce navigateur
 */
export function paymentScreen(payment: PaymentState | null, elapsed: number, ordered: boolean): PaymentScreenName {
  const starting = elapsed < OPENING_MILLIS
  if (!payment) return starting ? "opening" : ordered ? "unavailable" : "missing"
  switch (payment.status) {
    case "CREATED":
      return starting ? "opening" : "unavailable"
    case "REQUESTED":
      if (payment.untrusted) return "unavailable"
      // Sans lien, le délai de paiement est passé.
      return payment.redirectUrl ? "waiting" : "timeout"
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

/** Délai avant la lecture suivante, ou `null` si le résultat ne changera plus (ou plus assez vite pour attendre). */
export function nextPollDelay(payment: PaymentState | null, elapsed: number, ordered: boolean): number | null {
  switch (paymentScreen(payment, elapsed, ordered)) {
    case "opening":
      return 1_000
    case "waiting":
      return elapsed < 60_000 ? 3_000 : 5_000
    case "unavailable":
      if (payment?.status === "REQUEST_FAILED") return null
      return elapsed < 120_000 ? 5_000 : 15_000
    case "timeout":
      // Un paiement validé au dernier moment peut encore arriver.
      return payment?.status !== "ABANDONED" && elapsed < 20 * 60_000 ? 15_000 : null
    default:
      return null
  }
}

/** « 14:05 » : minutes et secondes restantes, jamais négatives. */
export function countdown(milliseconds: number) {
  const seconds = Math.max(0, Math.ceil(milliseconds / 1000))
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`
}

const openKey = "butiki.paiement.ouvrir"

/** La prochaine page de ce paiement doit ouvrir Wave d'elle-même (juste après la commande ou un nouvel essai). */
export function requestOpening(token: string) {
  try {
    window.sessionStorage.setItem(openKey, token)
  } catch {
    // Sans stockage, le client ouvre Wave par le bouton.
  }
}

export function openingRequested(token: string) {
  try {
    return window.sessionStorage.getItem(openKey) === token
  } catch {
    return false
  }
}

/** Une seule ouverture automatique : au retour de Wave, la page attend sans y renvoyer. */
export function forgetOpening() {
  try {
    window.sessionStorage.removeItem(openKey)
  } catch {
    // Rien à oublier.
  }
}
