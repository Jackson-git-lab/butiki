/**
 * Boutique d'un domaine personnalisé, pour le proxy. Le cache est en mémoire et borné : l'en-tête `Host` est choisi
 * par le client. L'API en panne, la dernière réponse connue continue de servir.
 */
export interface DomainShop {
  slug: string
  /** Absent : l'offre ne comprend plus de domaine, les visiteurs sont renvoyés vers le sous-domaine. */
  primaryHost?: string
}

export type DomainResolution = { kind: "shop"; shop: DomainShop } | { kind: "unknown" } | { kind: "unavailable" }

export const MAX_ENTRIES = 1000
export const FOUND_TTL_MS = 60_000
export const MISSING_TTL_MS = 30_000
const TIMEOUT_MS = 1000

/** Nom public écrit comme le DNS l'écrit (punycode) : le reste n'est même pas demandé à l'API. */
const HOST = /^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z][a-z0-9-]*$/

const API_URL = process.env.API_URL ?? "http://localhost:8080"

export function createDomainResolver(
  fetcher: typeof fetch = (input, init) => fetch(input, init),
  now: () => number = Date.now,
) {
  const cache = new Map<string, { shop: DomainShop | null; until: number }>()
  const answer = (shop: DomainShop | null): DomainResolution => (shop ? { kind: "shop", shop } : { kind: "unknown" })

  return async function resolve(host: string): Promise<DomainResolution> {
    if (!HOST.test(host)) return { kind: "unknown" }
    const known = cache.get(host)
    if (known && known.until > now()) return answer(known.shop)
    try {
      const response = await fetcher(`${API_URL}/public/domains/${host}`, {
        headers: { Accept: "application/json" },
        cache: "no-store",
        signal: AbortSignal.timeout(TIMEOUT_MS),
      })
      if (!response.ok && response.status !== 404) throw new Error(`API ${response.status}`)
      const shop = response.ok ? ((await response.json()) as DomainShop) : null
      // Réinséré en fin de liste : la plus ancienne entrée sort la première.
      cache.delete(host)
      cache.set(host, { shop, until: now() + (shop ? FOUND_TTL_MS : MISSING_TTL_MS) })
      if (cache.size > MAX_ENTRIES) cache.delete(cache.keys().next().value!)
      return answer(shop)
    } catch {
      return known ? answer(known.shop) : { kind: "unavailable" }
    }
  }
}

export const resolveDomain = createDomainResolver()
