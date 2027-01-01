import { notFound } from "next/navigation"
import { ShopHome } from "../../../../components/shop-home"
import { JsonLd } from "../../../../components/json-ld"
import { pageMetadata, shopJsonLd } from "../../../../lib/seo"
import { loadAds, loadProducts, loadShop } from "../../../../lib/storefront"

/**
 * Accueil de la boutique, rendu côté serveur puis gardé en cache (ISR) : régénéré au plus tard toutes les
 * 60 secondes (comme REVALIDATE_SECONDS des requêtes), ou tout de suite quand Commerce signale un changement.
 */
export const revalidate = 60

/** Aucune boutique n'est construite d'avance : chaque page est générée à la première visite, puis gardée. */
export function generateStaticParams() {
  return []
}

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }) {
  const shop = await loadShop((await params).slug)
  return shop ? pageMetadata(shop, "") : {}
}

export default async function ShopHomePage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params
  const [shop, products, ads] = await Promise.all([loadShop(slug), loadProducts(slug), loadAds(slug)])
  if (!shop) notFound()
  if (!shop.published) return null
  const flash = ads.flashSaleEndsAt ? await loadProducts(slug, { promo: true }) : null
  return (
    <>
      <JsonLd data={shopJsonLd(shop)} />
      <ShopHome shop={shop} products={products.items ?? []} ads={ads} flashProducts={flash?.items ?? []} />
    </>
  )
}
