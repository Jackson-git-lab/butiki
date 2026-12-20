import { messages } from "@butiki/i18n"
import { render, screen, within } from "@testing-library/react"
import { NextIntlClientProvider } from "next-intl"
import { expect, it } from "vitest"
import { parseFilters } from "../lib/search"
import type { SearchFacets, SearchPage } from "../lib/search-api"
import type { PublicProduct, PublicShop } from "../lib/storefront"
import { SearchResults } from "./search-results"

const shop: PublicShop = {
  id: "s1",
  slug: "chez-awa",
  name: "Chez Awa",
  template: "GENERAL",
  published: true,
  country: "CI",
  currency: "XOF",
}
const categories = [
  { id: "c1", name: "Vêtements" },
  { id: "c2", name: "Sacs" },
]
const facets: SearchFacets = { minPrice: 1500, maxPrice: 30000, options: { Taille: ["L", "M"] } }
const product = (id: string, name: string): PublicProduct => ({
  id,
  name,
  priceAmount: 15000,
  inStock: true,
  images: [],
})

function renderResults(query: Record<string, string | string[]>, page: Partial<SearchPage> = {}, f = facets) {
  const filters = parseFilters(query)
  render(
    <NextIntlClientProvider locale="fr" messages={messages.fr}>
      <SearchResults
        shop={shop}
        filters={filters}
        facets={f}
        categories={categories}
        page={{
          items: [{ product: product("p1", "Robe en wax") }, { product: product("p2", "Robe de soirée") }],
          nextCursor: null,
          totalItems: 2,
          sort: "relevance",
          ...page,
        }}
      />
    </NextIntlClientProvider>,
  )
}

it("affiche les résultats et leur nombre", () => {
  renderResults({ q: "robe" })

  expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Résultats pour « robe »")
  expect(screen.getByText("2 produits")).toBeInTheDocument()
  expect(screen.getByRole("link", { name: "Robe en wax" })).toHaveAttribute("href", "/produits/p1")
})

it("propose des filtres dans un formulaire GET, repliés tant qu'aucun n'est actif", () => {
  renderResults({ q: "robe" })

  const form = screen.getByRole("button", { name: "Appliquer" }).closest("form")!
  expect(form).toHaveAttribute("method", "get")
  expect(form).toHaveAttribute("action", "/produits")
  expect(form.querySelector("details")).not.toHaveAttribute("open")
  expect(form.querySelector("input[type=hidden][name=q]")).toHaveValue("robe")
  expect(screen.getByRole("combobox", { name: "Catégorie" })).toHaveValue("")
  expect(screen.getByRole("checkbox", { name: "Seulement les produits disponibles" })).not.toBeChecked()
  const sort = screen.getByRole("combobox", { name: "Trier par" })
  expect(sort).toHaveValue("relevance")
  expect(
    within(sort)
      .getAllByRole("option")
      .map((o) => o.textContent),
  ).toEqual(["Pertinence", "Nouveautés", "Prix croissant", "Prix décroissant"])
})

it("reprend les filtres de l'adresse et ouvre le panneau", () => {
  renderResults({ categorie: "c2", min: "1000", max: "20000", stock: "1", tri: "price_asc", option: "Taille:M" })

  expect(screen.getByRole("button", { name: "Appliquer" }).closest("form")!.querySelector("details")).toHaveAttribute(
    "open",
  )
  expect(screen.getByRole("combobox", { name: "Catégorie" })).toHaveValue("c2")
  expect(screen.getByRole("textbox", { name: "Prix minimum" })).toHaveValue("1000")
  expect(screen.getByRole("textbox", { name: "Prix maximum" })).toHaveValue("20000")
  expect(screen.getByRole("checkbox", { name: "Seulement les produits disponibles" })).toBeChecked()
  expect(screen.getByRole("checkbox", { name: "M" })).toBeChecked()
  expect(screen.getByRole("checkbox", { name: "L" })).not.toBeChecked()
  expect(screen.getByRole("checkbox", { name: "M" })).toHaveAttribute("value", "Taille:M")
  expect(screen.getByRole("combobox", { name: "Trier par" })).toHaveValue("price_asc")
  expect(screen.getByRole("link", { name: "Réinitialiser" })).toHaveAttribute("href", "/produits")
})

it("sans texte cherché, ne propose pas le tri par pertinence", () => {
  renderResults({})

  expect(screen.queryByRole("option", { name: "Pertinence" })).not.toBeInTheDocument()
  expect(screen.getByRole("combobox", { name: "Trier par" })).toHaveValue("newest")
})

it("pagine par curseur, avec un lien pour revenir au début", () => {
  renderResults({ q: "robe", curseur: "c0" }, { nextCursor: "c1", totalItems: null })

  expect(screen.getByRole("link", { name: "Voir la suite" })).toHaveAttribute("href", "/produits?q=robe&curseur=c1")
  expect(screen.getByRole("link", { name: "Retour au début" })).toHaveAttribute("href", "/produits?q=robe")
  expect(screen.queryByText(/produits$/)).not.toBeInTheDocument()
})

it("n'affiche pas de pagination sur une page unique", () => {
  renderResults({ q: "robe" })

  expect(screen.queryByRole("navigation", { name: "Pages" })).not.toBeInTheDocument()
})

it("explique l'absence de résultat pour une recherche", () => {
  renderResults({ q: "chaussure" }, { items: [], totalItems: 0 })

  expect(screen.getByText(/Aucun produit ne correspond à « chaussure »/)).toBeInTheDocument()
  expect(screen.getByRole("link", { name: "Tous les produits" })).toHaveAttribute("href", "/produits")
})

it("explique l'absence de résultat pour des filtres seuls", () => {
  renderResults({ stock: "1" }, { items: [], totalItems: 0 })

  expect(screen.getByText("Aucun produit ne correspond à ces filtres. Essayez d’en retirer.")).toBeInTheDocument()
})

it("annonce une boutique encore vide", () => {
  renderResults({}, { items: [], totalItems: 0 }, { options: {} })

  expect(screen.getByText("Les premiers produits arrivent bientôt.")).toBeInTheDocument()
})

it("n'ajoute pas de filtres d'options sans variantes", () => {
  renderResults({}, {}, { minPrice: 100, maxPrice: 200, options: {} })

  expect(screen.queryByRole("group", { name: "Taille" })).not.toBeInTheDocument()
})
