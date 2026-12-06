import createClient, { type ClientOptions } from "openapi-fetch"
import type { paths as CommercePaths } from "./schema/commerce"
import type { paths as IdentityPaths } from "./schema/identity"
import type { paths as PaymentsPaths } from "./schema/payments"

export type { CommercePaths, IdentityPaths, PaymentsPaths }

/**
 * Clients typés de l'API, un par service. Tous passent par la passerelle (`baseUrl`).
 *
 * Les jetons de connexion sont dans des cookies HttpOnly : `credentials: "include"` les envoie,
 * le code JavaScript n'y a jamais accès.
 */
export function createApiClient(baseUrl: string, options: Omit<ClientOptions, "baseUrl"> = {}) {
  const shared: ClientOptions = { baseUrl, credentials: "include", ...options }
  return {
    identity: createClient<IdentityPaths>(shared),
    commerce: createClient<CommercePaths>(shared),
    payments: createClient<PaymentsPaths>(shared),
  }
}

export type ApiClient = ReturnType<typeof createApiClient>
