import createClient, { type ClientOptions } from "openapi-fetch"
import { csrfMiddleware } from "./csrf"
import type { components as CommerceComponents, paths as CommercePaths } from "./schema/commerce"
import type { components as IdentityComponents, paths as IdentityPaths } from "./schema/identity"
import type { components as PaymentsComponents, paths as PaymentsPaths } from "./schema/payments"

export type { CommerceComponents, CommercePaths, IdentityComponents, IdentityPaths, PaymentsComponents, PaymentsPaths }
export { CSRF_COOKIE, CSRF_HEADER, csrfMiddleware } from "./csrf"

/**
 * Clients typés de l'API, un par service. Tous passent par la passerelle (`baseUrl`).
 *
 * Les jetons de connexion sont dans des cookies HttpOnly : `credentials: "include"` les envoie,
 * le code JavaScript n'y a jamais accès. Les requêtes qui modifient portent en plus le jeton CSRF.
 */
export function createApiClient(baseUrl: string, options: Omit<ClientOptions, "baseUrl"> = {}) {
  const shared: ClientOptions = { baseUrl, credentials: "include", ...options }
  const csrf = csrfMiddleware(baseUrl, options.fetch)
  const clients = {
    identity: createClient<IdentityPaths>(shared),
    commerce: createClient<CommercePaths>(shared),
    payments: createClient<PaymentsPaths>(shared),
  }
  for (const client of Object.values(clients)) {
    client.use(csrf)
  }
  return clients
}

export type ApiClient = ReturnType<typeof createApiClient>
