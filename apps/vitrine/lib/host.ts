/** Sous-domaines qui ne sont pas des boutiques. */
const RESERVED = new Set(["www", "api", "app", "admin", "pro", "static", "img", "cdn"])

/** Domaine des boutiques : maboutique.butiki.ci en production, maboutique.localhost en développement. */
export const ROOT_DOMAIN = process.env.NEXT_PUBLIC_ROOT_DOMAIN ?? "butiki.ci"

/** Adresse d'une boutique sur la plateforme : son sous-domaine (http en développement local). */
export function shopOrigin(slug: string, root: string = ROOT_DOMAIN): string {
  const local = root === "localhost" || root.endsWith(".localhost")
  return `${local ? "http" : "https"}://${slug}.${root}`
}

/** Nom d'hôte sans port ni point final, en minuscules ; `null` sans en-tête `Host`. */
export function hostName(host: string | null): string | null {
  return host ? host.toLowerCase().replace(/:\d+$/, "").replace(/\.$/, "") : null
}

/**
 * Hôte de la plateforme ou de la machine (site principal, sous-domaine réservé, adresse IP, nom interne) : servi tel
 * quel. Tout autre nom doit être le domaine personnalisé d'une boutique.
 */
export function isPlatformHost(host: string | null, root: string = ROOT_DOMAIN): boolean {
  const name = hostName(host)
  if (!name) return true
  const platform = root.toLowerCase()
  if (name === platform || name.endsWith(`.${platform}`)) return true
  // Adresse IPv4 ou IPv6, nom à un seul niveau (réseau Docker) ou réservé aux réseaux privés.
  return (
    /^\d+(\.\d+){3}$/.test(name) ||
    name.startsWith("[") ||
    !name.includes(".") ||
    /\.(localhost|local|internal)$/.test(name)
  )
}

/**
 * Adresse de la boutique d'après le nom d'hôte, ou `null` (site principal, sous-domaine réservé, autre domaine).
 * Le port est ignoré ; un seul niveau de sous-domaine est accepté.
 */
export function shopSlugFromHost(host: string | null, root: string = ROOT_DOMAIN): string | null {
  const name = hostName(host)
  if (!name) return null
  const suffix = `.${root.toLowerCase()}`
  if (!name.endsWith(suffix)) return null
  const sub = name.slice(0, -suffix.length)
  if (!/^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/.test(sub) || RESERVED.has(sub)) return null
  return sub
}
