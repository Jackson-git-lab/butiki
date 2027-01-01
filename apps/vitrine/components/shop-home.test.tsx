import { messages } from "@butiki/i18n"
import { render, screen } from "@testing-library/react"
import { NextIntlClientProvider } from "next-intl"
import { describe, expect, it } from "vitest"
import type { PublicProduct, PublicShop } from "../lib/storefront"
import { CartProvider } from "./cart-provider"
import { ShopFrame } from "./shop-frame"
import { ShopHome } from "./shop-home"

const shop: PublicShop = {
  id: "s1",
  slug: "chez-awa",
  name: "Chez Awa",
  template: "FASHION",
  published: true,
  sellerName: "Awa Koné",
  theme: {
    primaryColor: "#0f766e",
    tagline: "Pagnes faits main",
    contact: { phone: "+225 07 12 34 56 78", address: "Cocody" },
  },
}

const products: PublicProduct[] = [
  {
    id: "p1",
    name: "Robe en wax",
    priceAmount: 15000,
    compareAtAmount: 18000,
    inStock: true,
    lowStock: true,
    images: [{ mediaId: "m1", url: "https://img.test/1600.webp", srcset: "https://img.test/320.webp 320w" }],
  },
  { id: "p2", name: "Sac cabas", priceAmount: 9000, inStock: false, images: [] },
]

function renderShop(override: Partial<PublicShop> = {}) {
  const current = { ...shop, ...override }
  render(
    <NextIntlClientProvider locale="fr" messages={messages.fr}>
      <CartProvider
        slug="chez-awa"
        locale="fr"
        country="CI"
        currency="XOF"
        labels={{ cart: messages.fr.vitrine.cart, product: messages.fr.vitrine.product }}
      >
        <ShopFrame shop={current}>
          <ShopHome shop={current} products={products} />
        </ShopFrame>
      </CartProvider>
    </NextIntlClientProvider>,
  )
}

it("affiche la boutique avec son thème, ses produits et ses coordonnées", () => {
  const { container } = { container: document.body }
  renderShop()

  expect(screen.getByRole("heading", { level: 1, name: "Chez Awa" })).toBeInTheDocument()
  expect(screen.getAllByText("Pagnes faits main").length).toBeGreaterThan(0)
  expect(screen.getByRole("link", { name: "Robe en wax" })).toHaveAttribute("href", "/produits/p1")
  expect(screen.getByText("Bientôt épuisé")).toBeInTheDocument()
  expect(screen.getByText("Épuisé")).toBeInTheDocument()
  expect(screen.getByText("Promo")).toBeInTheDocument()
  expect(screen.getByRole("link", { name: "+225 07 12 34 56 78" })).toHaveAttribute("href", "tel:+2250712345678")
  expect(screen.getByText(/Awa Koné\. Boutique créée avec Butiki\./)).toBeInTheDocument()
  expect(container.querySelector("img[srcset]")).toHaveAttribute("sizes", "(min-width: 1024px) 25vw, 50vw")
  expect((container.querySelector("[style]") as HTMLElement).style.getPropertyValue("--shop-color")).toBe("#0f766e")
})

describe("modèles de boutique", () => {
  const theme = { ...shop.theme, about: "Atelier à Cocody", bannerUrl: "https://img.test/banniere.webp" }

  it("Élégance présente la collection et l'histoire de la boutique", () => {
    renderShop({ theme })

    expect(document.querySelector("[data-template='FASHION']")).toBeInTheDocument()
    expect(screen.getByRole("heading", { level: 2, name: "Nouvelle collection" })).toBeInTheDocument()
    expect(screen.getByRole("heading", { level: 2, name: "Notre histoire" })).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "En savoir plus" })).toHaveAttribute("href", "/a-propos")
    expect(screen.queryByRole("heading", { name: "Promotions" })).not.toBeInTheDocument()
  })

  it("Galerie ajoute les promotions, sans charger leurs photos en avance", () => {
    renderShop({ template: "GENERAL", theme })

    expect(screen.getByRole("heading", { level: 2, name: "Promotions" })).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Nous contacter" })).toHaveAttribute("href", "/contact")
    const photos = [...document.querySelectorAll("img[srcset]")]
    expect(photos.map((img) => img.getAttribute("loading"))).toEqual(["eager", "lazy"])
  })

  it("Marché garde son accueil court", () => {
    renderShop({ template: "GROCERY", theme })

    expect(screen.queryByRole("heading", { name: "Notre histoire" })).not.toBeInTheDocument()
    expect(screen.queryByRole("heading", { name: "Promotions" })).not.toBeInTheDocument()
  })
})

describe("badge du vendeur", () => {
  it("n'apparaît que si l'identité est vérifiée", () => {
    renderShop()
    expect(screen.queryByText("Identité du vendeur vérifiée")).not.toBeInTheDocument()
  })

  it("figure dans le pied de page d'un vendeur vérifié", () => {
    renderShop({ identityVerified: true })
    expect(screen.getByRole("contentinfo")).toHaveTextContent("Identité du vendeur vérifiée")
  })
})
