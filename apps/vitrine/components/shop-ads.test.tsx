import { messages } from "@butiki/i18n"
import { render, screen, within } from "@testing-library/react"
import { NextIntlClientProvider } from "next-intl"
import type { ReactNode } from "react"
import { describe, expect, it } from "vitest"
import type { PublicAd } from "../lib/storefront"
import { AdCarousel, adHref, AdTiles, FlashSale, Ticker } from "./shop-ads"

const show = (node: ReactNode) =>
  render(
    <NextIntlClientProvider locale="fr" messages={messages.fr}>
      {node}
    </NextIntlClientProvider>,
  )

const ad = (id: string, extra: Partial<PublicAd> = {}): PublicAd => ({
  id,
  imageUrl: "https://img.test/1600.webp",
  srcset: "https://img.test/320.webp 320w",
  title: `Offre ${id}`,
  tone: "DARK",
  targetType: "COLLECTION",
  ...extra,
})

describe("publicités de la vitrine", () => {
  it("ne mène qu'à des pages de la boutique", () => {
    expect(adHref({ targetType: "COLLECTION" })).toBe("/produits")
    expect(adHref({ targetType: "SALES" })).toBe("/produits?promo=1")
    expect(adHref({ targetType: "CATEGORY", targetId: "c1" })).toBe("/produits?categorie=c1")
    expect(adHref({ targetType: "PRODUCT", targetId: "p1" })).toBe("/produits/p1")
    expect(adHref({ targetType: "PRODUCT", targetId: "javascript:alert(1)" })).toBe("/produits/javascript%3Aalert(1)")
    expect(adHref({ targetType: "PRODUCT" })).toBe("/produits")
  })

  it("présente les bannières, la première en priorité, avec un lien vers chacune", () => {
    const { container } = show(
      <AdCarousel slides={[ad("1", { cta: "Voir", endsOn: "2027-01-31", terms: "Selon stock" }), ad("2")]} />,
    )

    expect(screen.getByRole("link", { name: /^Voir ?\(Offre 1\)$/ })).toHaveAttribute("href", "/produits")
    expect(screen.getByText("Jusqu’au 31 janvier")).toBeInTheDocument()
    expect(screen.getByText("Selon stock")).toBeInTheDocument()
    expect(screen.getByRole("link", { name: "Bannière 2 sur 2" })).toHaveAttribute("href", "#banniere-2")
    const images = [...container.querySelectorAll("img")]
    expect(images.map((i) => i.getAttribute("loading"))).toEqual(["eager", "lazy"])
    expect(images[0]).toHaveAttribute("fetchpriority", "high")
    expect(screen.getByRole("list", { name: "Offres de la boutique" })).toHaveAttribute("tabindex", "0")
  })

  it("montre les emplacements et le bandeau, et rien sans contenu", () => {
    show(
      <>
        <AdTiles tiles={[ad("3", { targetType: "SALES", tone: "LIGHT" })]} />
        <Ticker messages={["Ouvert le dimanche"]} />
      </>,
    )

    expect(screen.getByRole("link", { name: "Offre 3" })).toHaveAttribute("href", "/produits?promo=1")
    const ticker = screen.getByRole("region", { name: "Annonces de la boutique" })
    expect(within(ticker).getByText("Ouvert le dimanche")).toBeInTheDocument()
  })

  it("n'affiche ni bandeau, ni emplacement, ni vente flash vides", () => {
    const { container } = show(
      <>
        <AdTiles tiles={[]} />
        <Ticker messages={[]} />
        <FlashSale ads={{}} products={[]} shop={{}} currency="XOF" />
      </>,
    )

    expect(container).toBeEmptyDOMElement()
  })
})
