import type { CommerceComponents as components } from "@butiki/api-client"
import { apiParams, type SearchFilters } from "./search"

export type SearchPage = components["schemas"]["SearchPage"]
export type SearchFacets = components["schemas"]["SearchFacets"]
export type Suggestion = components["schemas"]["Suggestion"]

/** Passerelle de l'API, appelée côté serveur uniquement. */
const API_URL = process.env.API_URL ?? "http://localhost:8080"

const base = (slug: string) => `${API_URL}/public/shops/${encodeURIComponent(slug)}/products`

/**
 * `unavailable` : l'offre de la boutique n'inclut pas la recherche avancée (la page garde la recherche simple) ;
 * `busy` : trop de recherches depuis cette adresse.
 */
export type SearchResult =
  { kind: "ok"; page: SearchPage } | { kind: "unavailable" } | { kind: "busy"; retryAfter: number }

/**
 * Premier de la liste `X-Forwarded-For`, transmis à l'API : la limite de débit y est par adresse de visiteur, pas par
 * adresse de la vitrine. La passerelle ne le croit que derrière un proxy de confiance.
 */
export function visitorHeaders(forwardedFor: string | null): Record<string, string> {
  const ip = forwardedFor?.split(",")[0]?.trim()
  return ip ? { "X-Forwarded-For": ip } : {}
}

/** Résultats de la recherche avancée. Jamais gardés : les adresses sont infiniment variées, l'API met en cache. */
export async function loadSearch(
  slug: string,
  filters: SearchFilters,
  currency: string,
  forwardedFor: string | null,
): Promise<SearchResult> {
  const response = await fetch(`${base(slug)}/search?${apiParams(filters, currency)}`, {
    headers: { Accept: "application/json", ...visitorHeaders(forwardedFor) },
    cache: "no-store",
  })
  if (response.status === 403 || response.status === 404) return { kind: "unavailable" }
  if (response.status === 429) return { kind: "busy", retryAfter: Number(response.headers.get("Retry-After")) || 60 }
  if (response.status === 400) return { kind: "unavailable" }
  if (!response.ok) throw new Error(`API ${response.status} sur la recherche`)
  return { kind: "ok", page: (await response.json()) as SearchPage }
}

/** Fourchette de prix et options des variantes, pour construire les filtres ; vide si indisponible. */
export async function loadFacets(slug: string, forwardedFor: string | null): Promise<SearchFacets | null> {
  const response = await fetch(`${base(slug)}/facets`, {
    headers: { Accept: "application/json", ...visitorHeaders(forwardedFor) },
    cache: "no-store",
  })
  return response.ok ? ((await response.json()) as SearchFacets) : null
}

/** Suggestions pendant la saisie, relayées par la route de la vitrine. Le statut de l'API est gardé tel quel. */
export async function loadSuggestions(slug: string, q: string, forwardedFor: string | null) {
  return fetch(`${base(slug)}/suggest?q=${encodeURIComponent(q)}`, {
    headers: { Accept: "application/json", ...visitorHeaders(forwardedFor) },
    cache: "no-store",
  })
}
