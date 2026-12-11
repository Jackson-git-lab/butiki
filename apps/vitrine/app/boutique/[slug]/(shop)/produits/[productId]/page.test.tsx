import { messages } from "@butiki/i18n"
import { render, screen } from "@testing-library/react"
import { createTranslator } from "next-intl"
import { CartProvider } from "../../../../../../components/cart-provider"
import { expect, it, vi } from "vitest"

vi.mock("next-intl/server", () => ({
  getTranslations: async (namespace: string) =>
    createTranslator({ locale: "fr", messages: messages.fr, namespace: namespace as never }),
}))
vi.mock("next/navigation", () => ({
  notFound: () => {
    throw new Error("NEXT_NOT_FOUND")
  },
}))
const market = vi.hoisted(() => ({ country: "CI", currency: "XOF" }))
vi.mock("../../../../../../lib/storefront", () => ({
  loadShop: async () => ({
    ...market,
    slug: "chez-awa",
    name: "Chez Awa",
    published: true,
    theme: { contact: { phone: "+225 07 12 34 56 78" } },
  }),
  loadProduct: async (_slug: string, id: string) =>
    id === "p1"
      ? {
          product: {
            id: "p1",
            name: "Robe en wax",
            description: "Coton imprimé",
            priceAmount: 15000,
            inStock: true,
            lowStock: false,
            options: { Taille: ["M", "L"] },
            images: [],
          },
          attributes: { Matière: "Wax" },
          variants: [
            { id: "v1", options: { Taille: "M" }, priceAmount: 15000, inStock: true },
            { id: "v2", options: { Taille: "L" }, priceAmount: 17000, inStock: false },
          ],
        }
      : null,
}))

const { default: ProductPage } = await import("./page")
const params = (productId: string) => ({ params: Promise.resolve({ slug: "chez-awa", productId }) })

it("affiche la fiche : prix, options disponibles, caractéristiques et commande WhatsApp", async () => {
  render(
    <CartProvider
      slug="chez-awa"
      locale="fr"
      country="CI"
      currency="XOF"
      labels={{ cart: messages.fr.vitrine.cart, product: messages.fr.vitrine.product }}
    >
      {await ProductPage(params("p1"))}
    </CartProvider>,
  )

  expect(screen.getByRole("heading", { level: 1, name: "Robe en wax" })).toBeInTheDocument()
  expect(screen.getByText(/À partir de/)).toBeInTheDocument()
  expect(screen.getByText("(épuisé)", { exact: false })).toBeInTheDocument()
  expect(screen.getByText("Wax")).toBeInTheDocument()
  expect(screen.getByRole("link", { name: "Commander sur WhatsApp" }).getAttribute("href")).toMatch(
    /^https:\/\/wa\.me\/2250712345678\?text=/,
  )
})

it("renvoie une 404 pour un produit absent ou retiré de la vente", async () => {
  await expect(ProductPage(params("inconnu"))).rejects.toThrow("NEXT_NOT_FOUND")
})

it("donne le prix des données structurées dans l'unité et la devise de la boutique", async () => {
  Object.assign(market, { country: "GM", currency: "GMD" })
  const { container } = render(
    <CartProvider
      slug="chez-awa"
      locale="en"
      country="GM"
      currency="GMD"
      labels={{ cart: messages.en.vitrine.cart, product: messages.en.vitrine.product }}
    >
      {await ProductPage(params("p1"))}
    </CartProvider>,
  )

  const data = JSON.parse(container.querySelector('script[type="application/ld+json"]')!.textContent!)
  expect(data.offers).toMatchObject({ price: 150, priceCurrency: "GMD" })
  expect(container.textContent).toContain("150\u00a0GMD")
})
