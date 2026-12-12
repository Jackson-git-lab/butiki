import { createApiClient } from "@butiki/api-client"

/** Adresse de l'API ; en dev, /api passe par le proxy de Vite jusqu'à la passerelle. */
export const API_URL: string = import.meta.env.VITE_API_URL ?? "/api"

/** Site public (conditions d'utilisation, confidentialité). */
export const SITE_URL: string = import.meta.env.VITE_SITE_URL ?? "http://localhost:3002"

// fetch est relu à chaque appel : les tests peuvent le remplacer.
export const api = createApiClient(API_URL, { fetch: (request) => globalThis.fetch(request) })
