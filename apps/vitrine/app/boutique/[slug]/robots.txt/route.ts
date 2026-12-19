import { robotsTxt } from "../../../../lib/seo"
import { loadShop } from "../../../../lib/storefront"

/**
 * Rendu à la demande, jamais à la construction (il n'y a pas de boutique à ce moment-là). Le cache reste celui du
 * catalogue : les requêtes vers l'API sont gardées 60 s et invalidées par le tag de la boutique (voir lib/storefront.ts).
 */
export const dynamic = "force-dynamic"

/** robots.txt de la boutique du sous-domaine : fermé tant qu'elle n'est pas en ligne. */
export async function GET(_request: Request, { params }: { params: Promise<{ slug: string }> }) {
  const shop = await loadShop((await params).slug)
  if (!shop) return new Response("Not found", { status: 404 })
  return new Response(robotsTxt(shop), { headers: { "Content-Type": "text/plain; charset=utf-8" } })
}
