import type { CommerceComponents as components, PaymentsComponents } from "@butiki/api-client"
import { api, API_URL } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Subscription = components["schemas"]["SubscriptionResponse"]
export type Checkout = components["schemas"]["CheckoutResponse"]
export type RenewalPage = components["schemas"]["RenewalPage"]
export type PaymentState = PaymentsComponents["schemas"]["PaymentStatusResponse"]

const forShop = (shopId: string) => ({ params: { path: { shopId } } })

/** Abonnement de la boutique : lisible par le propriétaire et par les employés. */
export function getSubscription(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/subscription", forShop(shopId))))
}

/** Clic « Payer » (propriétaire) : le montant affiché est renvoyé pour que le serveur refuse s'il a changé. */
export function checkout(shopId: string, planCode: string, expectedGrossAmount: number) {
  return call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/subscription/checkout", {
        ...forShop(shopId),
        body: { planCode, expectedGrossAmount },
      }),
    ),
  )
}

/**
 * Réponse d'une route publique : le 404 est une réponse normale (lien faux, expiré ou période payée : identiques),
 * pas une panne.
 */
export type PublicResult<T> =
  | { kind: "ok"; data: T }
  | { kind: "not-found" }
  | { kind: "busy" }
  | { kind: "problem"; code: string }
  | { kind: "error" }

async function publicCall<T>(run: () => Promise<{ data?: T; error?: unknown; response: Response }>) {
  try {
    const { data, error, response } = await run()
    if (response.ok && data !== undefined) return { kind: "ok", data } as const
    if (response.status === 404) return { kind: "not-found" } as const
    if (response.status === 429) return { kind: "busy" } as const
    const code = (error as { code?: unknown } | undefined)?.code
    if (response.status < 500 && typeof code === "string") return { kind: "problem", code } as const
  } catch {
    // Pas de réseau : même écran que pour une panne.
  }
  return { kind: "error" } as const
}

export function renewalPage(token: string): Promise<PublicResult<RenewalPage>> {
  return publicCall(() => api.commerce.GET("/public/renewals/{token}", { params: { path: { token } } }))
}

export function renewalCheckout(token: string, expectedGrossAmount?: number): Promise<PublicResult<Checkout>> {
  return publicCall(() =>
    api.commerce.POST("/public/renewals/{token}/checkout", {
      params: { path: { token } },
      body: { expectedGrossAmount },
    }),
  )
}

/** État du paiement chez Paiements ; `null` tant que la demande n'est pas enregistrée (404). */
export async function readPayment(paymentToken: string): Promise<PublicResult<PaymentState>> {
  return publicCall(() => api.payments.GET("/payments/public/{paymentToken}", { params: { path: { paymentToken } } }))
}

/** Nouvel essai après un échec ; un essai déjà ouvert est rendu tel quel. */
export async function retryPayment(paymentToken: string): Promise<PublicResult<PaymentState>> {
  return publicCall(() =>
    api.payments.POST("/payments/public/{paymentToken}/attempts", { params: { path: { paymentToken } } }),
  )
}

export type InvoiceSummary = components["schemas"]["InvoiceSummary"]

/**
 * Factures de la boutique (propriétaire). `null` quand la route n'existe pas encore (404) :
 * l'écran montre alors une liste vide plutôt qu'une erreur.
 */
export async function listInvoices(shopId: string): Promise<InvoiceSummary[] | null> {
  const { data, response } = await withRefresh(() => api.commerce.GET("/shops/{shopId}/invoices", forShop(shopId)))
  if (response.status === 404) return null
  if (!response.ok || !data) throw new Error(`GET /invoices : ${response.status}`)
  return data
}

/**
 * Adresse de téléchargement : l'API répond par une redirection vers une URL signée qui force le téléchargement,
 * le navigateur envoie lui-même le cookie de session.
 */
export function invoicePdfUrl(shopId: string, invoiceId: string) {
  return `${API_URL}/shops/${shopId}/invoices/${invoiceId}/pdf`
}
