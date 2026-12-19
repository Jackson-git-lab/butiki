import { createApiClient } from "@butiki/api-client"

/** Adresse de l'API ; en dev, /api passe par le proxy de Vite jusqu'à la passerelle. */
export const API_URL: string = import.meta.env.VITE_API_URL ?? "/api"

/** Site public (conditions d'utilisation, confidentialité). */
export const SITE_URL: string = import.meta.env.VITE_SITE_URL ?? "http://localhost:3002"

/**
 * Hors connexion, une écriture n'est jamais envoyée ni mise en attente : elle échoue comme une coupure réseau,
 * que les écrans savent déjà afficher. Les lectures partent normalement (le service worker sert les copies).
 */
export function guardedFetch(request: Request, fetchImpl: typeof fetch = globalThis.fetch): Promise<Response> {
  const read = request.method === "GET" || request.method === "HEAD"
  if (!read && typeof navigator !== "undefined" && navigator.onLine === false) {
    return Promise.reject(new TypeError("Hors connexion : écriture refusée"))
  }
  return fetchImpl(request)
}

// fetch est relu à chaque appel : les tests peuvent le remplacer.
export const api = createApiClient(API_URL, { fetch: (request) => guardedFetch(request, globalThis.fetch) })
