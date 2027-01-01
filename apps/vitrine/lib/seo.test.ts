// @vitest-environment node
import { describe, expect, it } from "vitest"
import {
  breadcrumbJsonLd,
  isIndexable,
  pageMetadata,
  productJsonLd,
  productMetadata,
  robotsTxt,
  shopJsonLd,
  shopOrigin,
  sitemapXml,
} from "./seo"
import type { PublicShop } from "./storefront"

const shop: PublicShop = {
  slug: "chez-awa",
  name: "Chez Awa",
  country: "GM",
  currency: "GMD",
  locale: "en",
  status: "PUBLISHED",
  published: true,
  theme: {
    tagline: "Wax et accessoires",
    logoUrl: "https://img.test/logo.png",
    bannerUrl: "https://img.test/banner.jpg",
    contact: { phone: "+220 123 4567", address: "Serrekunda", hours: "Mo-Sa 09:00-18:00" },
  },
}
const product = {
  id: "5b8b2a68-0d52-4b3b-a1a4-111111111111",
  name: "Robe en wax",
  description: "Coton imprimé",
  priceAmount: 15050,
  inStock: true,
  images: [{ mediaId: "m1", url: "https://img.test/robe.webp" }],
}

describe("adresse de la boutique", () => {
  it("est un sous-domaine du domaine des boutiques, en http seulement en local", () => {
    expect(shopOrigin("chez-awa", "butiki.ci")).toBe("https://chez-awa.butiki.ci")
    expect(shopOrigin("chez-awa", "localhost")).toBe("http://chez-awa.localhost")
  })

  it("est le domaine principal de la boutique quand il est servi", () => {
    const own = { ...shop, primaryHost: "www.chez-awa.com" }
    expect(pageMetadata(own, "/produits").alternates?.canonical).toBe("https://www.chez-awa.com/produits")
    expect(robotsTxt(own)).toContain("Sitemap: https://www.chez-awa.com/sitemap.xml")
  })

  it("ne référence que les boutiques en ligne", () => {
    expect(isIndexable(shop)).toBe(true)
    expect(isIndexable({ ...shop, status: "DRAFT", published: false })).toBe(false)
    expect(isIndexable({ ...shop, status: "SUSPENDED", published: false })).toBe(false)
    expect(isIndexable({ ...shop, status: "SUSPENDED", published: true })).toBe(false)
    expect(isIndexable({ ...shop, status: "CLOSED", published: true })).toBe(false)
    expect(isIndexable(null)).toBe(false)
  })
})

describe("métadonnées", () => {
  it("donnent titre, description, canonical, langue, Open Graph et Twitter avec l'image de la boutique", () => {
    const meta = pageMetadata(shop, "/produits")
    expect(meta.title).toBe("Chez Awa")
    expect(meta.description).toBe("Wax et accessoires")
    expect(meta.alternates?.canonical).toBe("https://chez-awa.butiki.ci/produits")
    expect(meta.alternates?.languages).toMatchObject({ en: "https://chez-awa.butiki.ci/produits" })
    expect(meta.openGraph).toMatchObject({
      siteName: "Chez Awa",
      locale: "en",
      images: ["https://img.test/banner.jpg"],
    })
    expect(meta.twitter).toMatchObject({ card: "summary_large_image" })
    expect(meta.robots).toBeUndefined()
  })

  it("passent en noindex pour une boutique hors ligne ou une page demandée ainsi", () => {
    expect(pageMetadata({ ...shop, published: false, status: "DRAFT" }, "").robots).toEqual({
      index: false,
      follow: false,
    })
    expect(pageMetadata(shop, "/produits", { noindex: true }).robots).toEqual({ index: false, follow: false })
  })

  it("utilisent la photo du produit pour la carte de partage", () => {
    const meta = productMetadata(shop, product)
    expect(meta.title).toBe("Robe en wax · Chez Awa")
    expect(meta.openGraph).toMatchObject({ images: ["https://img.test/robe.webp"] })
    expect(meta.alternates?.canonical).toBe(`https://chez-awa.butiki.ci/produits/${product.id}`)
  })

  it("retombent sur le logo quand la boutique n'a pas de bannière", () => {
    const meta = pageMetadata({ ...shop, theme: { logoUrl: "https://img.test/logo.png" } }, "")
    expect(meta.openGraph).toMatchObject({ images: ["https://img.test/logo.png"] })
  })
})

describe("données structurées", () => {
  it("décrivent la boutique", () => {
    expect(shopJsonLd(shop)).toMatchObject({
      "@type": "Store",
      name: "Chez Awa",
      url: "https://chez-awa.butiki.ci",
      logo: "https://img.test/logo.png",
      telephone: "+220 123 4567",
    })
  })

  it("donnent au produit son offre : prix dans l'unité de la devise, devise et disponibilité", () => {
    const data = productJsonLd(shop, { product })
    expect(data).toMatchObject({ "@type": "Product", name: "Robe en wax", image: ["https://img.test/robe.webp"] })
    expect(data.offers).toMatchObject({
      "@type": "Offer",
      price: 150.5,
      priceCurrency: "GMD",
      availability: "https://schema.org/InStock",
    })
    expect(productJsonLd(shop, { product: { ...product, inStock: false } }).offers.availability).toBe(
      "https://schema.org/OutOfStock",
    )
  })

  it("construisent le fil d'Ariane avec des positions successives", () => {
    const list = breadcrumbJsonLd(shop, [{ name: "Produits", path: "/produits" }])
    expect(list.itemListElement.map((i) => [i.position, i.item])).toEqual([
      [1, "https://chez-awa.butiki.ci"],
      [2, "https://chez-awa.butiki.ci/produits"],
    ])
  })
})

describe("robots.txt", () => {
  it("ferme les pages privées et annonce le plan du site d'une boutique en ligne", () => {
    const text = robotsTxt(shop)
    for (const path of ["/panier", "/commande", "/paiement", "/suivi"]) expect(text).toContain(`Disallow: ${path}`)
    expect(text).toContain("Sitemap: https://chez-awa.butiki.ci/sitemap.xml")
  })

  it("interdit tout pour un brouillon ou une boutique suspendue", () => {
    expect(robotsTxt({ ...shop, status: "DRAFT", published: false })).toBe("User-agent: *\nDisallow: /\n")
    expect(robotsTxt({ ...shop, status: "SUSPENDED", published: false })).not.toContain("Sitemap")
  })
})

describe("sitemap.xml", () => {
  it("liste l'accueil, les pages et les produits donnés, sans page privée", () => {
    const xml = sitemapXml(shop, [{ id: product.id }])
    expect(xml).toContain("<loc>https://chez-awa.butiki.ci</loc>")
    expect(xml).toContain(`<loc>https://chez-awa.butiki.ci/produits/${product.id}</loc>`)
    for (const path of ["panier", "commande", "suivi", "paiement"]) expect(xml).not.toContain(`/${path}`)
  })

  it("n'annonce « à propos » que si la boutique a un texte", () => {
    expect(sitemapXml(shop, [])).not.toContain("/a-propos")
    expect(sitemapXml({ ...shop, theme: { about: "Notre histoire" } }, [])).toContain("/a-propos")
  })
})
