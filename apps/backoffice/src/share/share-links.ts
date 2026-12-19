/** Domaine des boutiques : le même que celui de la vitrine (maboutique.butiki.ci). */
export const ROOT_DOMAIN: string = import.meta.env.VITE_ROOT_DOMAIN ?? "butiki.ci"

/** Adresse publique d'une boutique (http seulement en développement local). */
export function shopUrl(slug: string, root: string = ROOT_DOMAIN): string {
  const local = root === "localhost" || root.endsWith(".localhost")
  return `${local ? "http" : "https"}://${slug}.${root}`
}

export const productUrl = (slug: string, productId: string, root?: string) =>
  `${shopUrl(slug, root)}/produits/${productId}`

/** Ajoute la source de la campagne : le commerçant voit d'où viennent ses visites. */
export function withCampaign(url: string, source: string): string {
  const result = new URL(url)
  result.searchParams.set("utm_source", source)
  return result.toString()
}

export type Channel = "whatsapp" | "facebook" | "sms"

/** Lien de partage d'un message et de son adresse, prêt pour un `<a href>`. Tout est encodé. */
export function shareLink(channel: Channel, text: string, url: string): string {
  const link = withCampaign(url, channel)
  switch (channel) {
    case "whatsapp":
      return `https://wa.me/?text=${encodeURIComponent(`${text} ${link}`)}`
    case "facebook":
      return `https://www.facebook.com/sharer/sharer.php?u=${encodeURIComponent(link)}&quote=${encodeURIComponent(text)}`
    case "sms":
      return `sms:?&body=${encodeURIComponent(`${text} ${link}`)}`
  }
}

/** Copie dans le presse-papiers ; `false` si le navigateur refuse (page non sécurisée, autorisation). */
export async function copyText(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text)
    return true
  } catch {
    return false
  }
}

/** Boîte de partage du système (mobile), quand elle existe. */
export const canNativeShare = () => typeof navigator !== "undefined" && typeof navigator.share === "function"
