import { majorAmount } from "@butiki/ui/lib/utils"
import type { Metadata } from "next"
import { ROOT_DOMAIN } from "./host"
import { shopMarket } from "./market"
import type { PublicProduct, PublicProductDetail, PublicShop } from "./storefront"

/** Chemins qui ne doivent jamais être explorés : panier, commande, paiement, suivi (le jeton est un secret). */
export const PRIVATE_PATHS = ["/panier", "/commande", "/paiement", "/suivi", "/s/"] as const

/** Au plus 50 000 adresses par plan de site (limite du protocole). */
export const SITEMAP_LIMIT = 50_000

/** Adresse publique de la boutique : un sous-domaine du domaine des boutiques (http en développement local). */
export function shopOrigin(slug: string, root: string = ROOT_DOMAIN): string {
  const local = root === "localhost" || root.endsWith(".localhost")
  return `${local ? "http" : "https"}://${slug}.${root}`
}

/** Une boutique est référencée seulement quand elle est en ligne : ni brouillon, ni suspendue, ni fermée. */
export const isIndexable = (shop: Pick<PublicShop, "published" | "status"> | null | undefined) =>
  !!shop && shop.published === true && shop.status !== "SUSPENDED" && shop.status !== "CLOSED"

const clip = (text: string | undefined, max: number) => {
  const flat = text?.replace(/\s+/g, " ").trim()
  if (!flat) return undefined
  return flat.length <= max ? flat : `${flat.slice(0, max - 1).trimEnd()}…`
}

/** Canonical et langue : une boutique n'a qu'une langue, annoncée avec `x-default` pour les moteurs. */
function alternates(shop: PublicShop, path: string): Metadata["alternates"] {
  const url = `${shopOrigin(shop.slug ?? "")}${path}`
  const lang = shop.locale ?? "fr"
  return { canonical: url, languages: { [lang]: url, "x-default": url } }
}

function social(shop: PublicShop, path: string, title: string, description: string | undefined, image?: string) {
  const images = image ? [image] : undefined
  const url = `${shopOrigin(shop.slug ?? "")}${path}`
  return {
    openGraph: {
      type: "website" as const,
      siteName: shop.name,
      locale: shop.locale,
      title,
      description,
      url,
      images,
    },
    twitter: { card: images ? ("summary_large_image" as const) : ("summary" as const), title, description, images },
  }
}

const shopImage = (shop: PublicShop) => shop.theme?.bannerUrl ?? shop.theme?.logoUrl

/** Métadonnées d'une page de la boutique (accueil, produits, à propos, contact). */
export function pageMetadata(
  shop: PublicShop,
  path: string,
  options: { title?: string; description?: string; noindex?: boolean } = {},
): Metadata {
  const title = options.title ?? shop.name ?? ""
  const description = clip(options.description ?? shop.theme?.tagline ?? shop.theme?.about, 160)
  return {
    metadataBase: new URL(shopOrigin(shop.slug ?? "")),
    title,
    description,
    alternates: alternates(shop, path),
    ...social(shop, path, title, description, shopImage(shop)),
    robots: isIndexable(shop) && !options.noindex ? undefined : { index: false, follow: false },
  }
}

/** Métadonnées de la fiche produit : photo du produit pour les cartes de partage, sinon celle de la boutique. */
export function productMetadata(shop: PublicShop, product: PublicProduct): Metadata {
  const path = `/produits/${product.id}`
  const title = `${product.name} · ${shop.name ?? ""}`
  const description = clip(product.description, 160) ?? shop.theme?.tagline
  return {
    metadataBase: new URL(shopOrigin(shop.slug ?? "")),
    title,
    description,
    alternates: alternates(shop, path),
    ...social(shop, path, product.name ?? title, description, product.images?.[0]?.url ?? shopImage(shop)),
    robots: isIndexable(shop) ? undefined : { index: false, follow: false },
  }
}

/** Organisation / boutique : nom, logo, adresse, téléphone, horaires. */
export function shopJsonLd(shop: PublicShop) {
  const contact = shop.theme?.contact
  return {
    "@context": "https://schema.org",
    "@type": "Store",
    "@id": `${shopOrigin(shop.slug ?? "")}/#store`,
    name: shop.name,
    url: shopOrigin(shop.slug ?? ""),
    description: clip(shop.theme?.tagline ?? shop.theme?.about, 300),
    logo: shop.theme?.logoUrl,
    image: shopImage(shop),
    telephone: contact?.phone,
    openingHours: contact?.hours,
    address: contact?.address
      ? { "@type": "PostalAddress", streetAddress: contact.address, addressCountry: shop.country }
      : undefined,
    currenciesAccepted: shop.currency,
  }
}

/** Produit avec son offre. Le montant est dans l'unité de la devise (schema.org), pas en unités mineures. */
export function productJsonLd(shop: PublicShop, detail: PublicProductDetail) {
  const product = detail.product!
  const { currency } = shopMarket(shop)
  const url = `${shopOrigin(shop.slug ?? "")}/produits/${product.id}`
  return {
    "@context": "https://schema.org",
    "@type": "Product",
    "@id": `${url}#product`,
    name: product.name,
    description: product.description,
    image: (product.images ?? []).map((i) => i.url),
    url,
    brand: { "@type": "Brand", name: shop.name },
    offers: {
      "@type": "Offer",
      url,
      price: majorAmount(product.priceAmount ?? 0, currency),
      priceCurrency: currency,
      availability: product.inStock ? "https://schema.org/InStock" : "https://schema.org/OutOfStock",
      seller: { "@type": "Organization", name: shop.name },
    },
  }
}

/** Fil d'Ariane : accueil, produits, fiche. */
export function breadcrumbJsonLd(shop: PublicShop, trail: { name: string; path: string }[]) {
  const origin = shopOrigin(shop.slug ?? "")
  return {
    "@context": "https://schema.org",
    "@type": "BreadcrumbList",
    itemListElement: [{ name: shop.name ?? "", path: "" }, ...trail].map((step, index) => ({
      "@type": "ListItem",
      position: index + 1,
      name: step.name,
      item: `${origin}${step.path}`,
    })),
  }
}

/** robots.txt d'une boutique : tout est ouvert sauf les pages privées ; rien du tout hors ligne. */
export function robotsTxt(shop: Pick<PublicShop, "slug" | "published" | "status">): string {
  if (!isIndexable(shop)) return "User-agent: *\nDisallow: /\n"
  const lines = ["User-agent: *", "Allow: /", ...PRIVATE_PATHS.map((p) => `Disallow: ${p}`)]
  return `${lines.join("\n")}\n\nSitemap: ${shopOrigin(shop.slug ?? "")}/sitemap.xml\n`
}

const escapeXml = (text: string) =>
  text
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;")

/** sitemap.xml : accueil, produits, pages d'information et fiches des produits en vente (jamais les autres). */
export function sitemapXml(shop: Pick<PublicShop, "slug" | "theme">, products: Pick<PublicProduct, "id">[]): string {
  const origin = shopOrigin(shop.slug ?? "")
  const paths = ["", "/produits", "/contact"]
  if (shop.theme?.about) paths.push("/a-propos")
  paths.push(...products.filter((p) => p.id).map((p) => `/produits/${p.id}`))
  const urls = paths
    .slice(0, SITEMAP_LIMIT)
    .map((p) => `  <url><loc>${escapeXml(origin + p)}</loc></url>`)
    .join("\n")
  return `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${urls}\n</urlset>\n`
}
