import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Customer = components["schemas"]["CustomerResponse"]
export type CustomerPage = components["schemas"]["CustomerPage"]
export type CustomerDetail = components["schemas"]["CustomerDetail"]
export type CustomerAddress = components["schemas"]["CustomerAddressResponse"]
export type CustomerErasure = components["schemas"]["CustomerErasureResponse"]

export const PAGE_SIZE = 20

export function listCustomers(shopId: string, q: string, page: number) {
  return call(() =>
    withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/customers", {
        params: { path: { shopId }, query: { q: q || undefined, page, size: PAGE_SIZE } },
      }),
    ),
  )
}

const ids = (shopId: string, customerId: string) => ({ params: { path: { shopId, customerId } } })

export function getCustomer(shopId: string, customerId: string) {
  return call(() =>
    withRefresh(() => api.commerce.GET("/shops/{shopId}/customers/{customerId}", ids(shopId, customerId))),
  )
}

/** Remplace le nom et l'e-mail ; un champ absent est effacé. */
export function updateCustomer(shopId: string, customerId: string, body: { name?: string; email?: string }) {
  return call(() =>
    withRefresh(() => api.commerce.PUT("/shops/{shopId}/customers/{customerId}", { ...ids(shopId, customerId), body })),
  )
}

/** Le commerçant ne peut que retirer un consentement : l'API refuse `true`. */
export function revokeConsent(shopId: string, customerId: string, channel: "sms" | "email") {
  return call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/customers/{customerId}/marketing-consent/revoke", {
        ...ids(shopId, customerId),
        body: { [channel]: false },
      }),
    ),
  )
}

/** Données du client, relues en JSON (réservé au propriétaire). */
export function exportCustomer(shopId: string, customerId: string) {
  return call(() =>
    withRefresh(() => api.commerce.GET("/shops/{shopId}/customers/{customerId}/export", ids(shopId, customerId))),
  )
}

export function eraseCustomer(shopId: string, customerId: string) {
  return call(() =>
    withRefresh(() => api.commerce.POST("/shops/{shopId}/customers/{customerId}/erasure", ids(shopId, customerId))),
  )
}

/** Télécharge le contenu de l'export dans un fichier JSON. */
export function downloadJson(data: unknown, filename: string) {
  const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: "application/json" }))
  const link = document.createElement("a")
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

export type ErrorKey =
  | "errors.generic"
  | "errors.offline"
  | "errors.unavailable"
  | "errors.ownerOnly"
  | "errors.notFound"
  | "errors.emailTaken"
  | "errors.erased"
  | "errors.conflict"
  | "errors.ordersInProgress"
  | "errors.reauthentication"
  | "errors.invalid"

/** Clé du message pour un échec : hors connexion, serveur muet, ou refus métier connu. */
export function errorKey(error: unknown): ErrorKey {
  if (!(error instanceof AuthError)) return "errors.generic"
  const failure = error.failure
  if (failure.kind === "offline") return "errors.offline"
  if (failure.kind === "unavailable") return "errors.unavailable"
  switch (failure.code) {
    case "auth.forbidden":
      return "errors.ownerOnly"
    case "customer.not-found":
      return "errors.notFound"
    case "customer.email-taken":
      return "errors.emailTaken"
    case "customer.erased":
      return "errors.erased"
    case "customer.orders-in-progress":
      return "errors.ordersInProgress"
    case "auth.reauthentication-required":
      return "errors.reauthentication"
    case "customer.conflict":
      return "errors.conflict"
    case "customer.invalid":
      return "errors.invalid"
    default:
      return "errors.generic"
  }
}

export const needsReauthentication = (error: unknown) => errorKey(error) === "errors.reauthentication"

/** Champs refusés par customer.invalid. */
export function invalidFields(error: unknown) {
  return error instanceof AuthError && error.failure.kind === "problem" ? (error.failure.fields ?? []) : []
}

/** Nom affiché : le nom, sinon le téléphone, sinon l'e-mail. */
export const displayName = (c: Customer) => c.name ?? c.phone ?? c.email

export const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
export const NAME_MAX = 120
export const EMAIL_MAX = 254
