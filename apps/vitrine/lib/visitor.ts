import { headers } from "next/headers"

/** Passerelle de l'API, appelée côté serveur uniquement (le navigateur ne la voit pas). */
export const API_URL = process.env.API_URL ?? "http://localhost:8080"

/**
 * Adresse du visiteur transmise à l'API : ses limites de débit sont par adresse de visiteur, pas par adresse de la
 * vitrine. En production, Caddy écrase `X-Forwarded-For` avec l'adresse qu'il constate. Si une liste arrive malgré
 * tout, seule sa dernière entrée, ajoutée par le proxy le plus proche, est retenue : le début peut être inventé par
 * le visiteur.
 */
export function visitorHeaders(forwardedFor: string | null): Record<string, string> {
  const ip = forwardedFor?.split(",").at(-1)?.trim()
  return ip ? { "X-Forwarded-For": ip } : {}
}

/**
 * Appel à l'API au nom du visiteur de la requête en cours, jamais gardé en cache. Il rend la page dynamique : les
 * lectures de catalogue mises en cache (`lib/storefront.ts`) ne passent pas par ici.
 */
export async function visitorFetch(path: string, init: Omit<RequestInit, "headers" | "cache"> = {}, extra = {}) {
  const forwardedFor = (await headers()).get("x-forwarded-for")
  return fetch(`${API_URL}${path}`, {
    ...init,
    headers: { Accept: "application/json", ...extra, ...visitorHeaders(forwardedFor) },
    cache: "no-store",
  })
}
