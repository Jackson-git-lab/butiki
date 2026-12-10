/** Sous-domaines qui ne sont pas des boutiques. */
const RESERVED = new Set(["www", "api", "app", "admin", "pro", "static", "img", "cdn"])

/** Domaine des boutiques : maboutique.butiki.ci en production, maboutique.localhost en développement. */
export const ROOT_DOMAIN = process.env.NEXT_PUBLIC_ROOT_DOMAIN ?? "butiki.ci"

/**
 * Adresse de la boutique d'après le nom d'hôte, ou `null` (site principal, sous-domaine réservé, autre domaine).
 * Le port est ignoré ; un seul niveau de sous-domaine est accepté.
 */
export function shopSlugFromHost(host: string | null, root: string = ROOT_DOMAIN): string | null {
  if (!host) return null
  const name = host.toLowerCase().replace(/:\d+$/, "").replace(/\.$/, "")
  const suffix = `.${root.toLowerCase()}`
  if (!name.endsWith(suffix)) return null
  const sub = name.slice(0, -suffix.length)
  if (!/^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/.test(sub) || RESERVED.has(sub)) return null
  return sub
}
