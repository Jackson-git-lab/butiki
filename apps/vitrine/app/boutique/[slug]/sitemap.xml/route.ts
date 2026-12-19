import { isIndexable, SITEMAP_LIMIT, sitemapXml } from "../../../../lib/seo"
import { loadProducts, loadShop, type PublicProduct } from "../../../../lib/storefront"

/** Rendu à la demande ; le cache est celui des requêtes vers l'API (60 s, tag de la boutique). Voir robots.txt. */
export const dynamic = "force-dynamic"

/** Plus de pages que cela n'a pas de sens pour une boutique : garde-fou contre une boucle infinie. */
const MAX_PAGES = 500

/** sitemap.xml de la boutique du sous-domaine : produits en vente seulement ; 404 hors ligne. */
export async function GET(_request: Request, { params }: { params: Promise<{ slug: string }> }) {
  const slug = (await params).slug
  const shop = await loadShop(slug)
  if (!shop || !isIndexable(shop)) return new Response("Not found", { status: 404 })

  const products: PublicProduct[] = []
  for (let page = 0; page < MAX_PAGES && products.length < SITEMAP_LIMIT; page++) {
    const result = await loadProducts(slug, { page })
    products.push(...(result.items ?? []))
    if (page + 1 >= (result.totalPages ?? 0)) break
  }
  return new Response(sitemapXml(shop, products), {
    headers: { "Content-Type": "application/xml; charset=utf-8" },
  })
}
