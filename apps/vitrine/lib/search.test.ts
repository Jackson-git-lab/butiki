import { expect, it } from "vitest"
import { apiParams, hasFilters, pageLink, parseFilters, toMinor } from "./search"

it("lit l'adresse sans rien croire", () => {
  const filters = parseFilters({
    q: "  robe wax ",
    categorie: "c1",
    min: "1 000",
    max: "20000",
    stock: "1",
    tri: "hasard",
    option: ["Taille:M", "sans-deux-points", "Couleur:Rouge"],
    curseur: "abc",
  })

  expect(filters).toEqual({
    q: "robe wax",
    category: "c1",
    min: undefined,
    max: 20000,
    inStock: true,
    sort: undefined,
    options: ["Taille:M", "Couleur:Rouge"],
    cursor: "abc",
  })
})

it("borne la longueur de la recherche", () => {
  expect(parseFilters({ q: "a".repeat(300) }).q).toHaveLength(100)
})

it("convertit les montants tapés en unités mineures de la devise, sans règle de pays", () => {
  expect(toMinor(15000, "XOF")).toBe(15000)
  expect(toMinor(1.5, "GMD")).toBe(150)
  expect(toMinor(2, "GNF")).toBe(2)
})

it("construit les paramètres de l'API", () => {
  const params = apiParams(
    {
      q: "robe",
      category: "c1",
      min: 1.5,
      max: 20,
      inStock: true,
      sort: "price_asc",
      options: ["Taille:M"],
      cursor: "x",
    },
    "GMD",
  )

  expect(params.toString()).toBe(
    "limit=24&q=robe&category=c1&minPrice=150&maxPrice=2000&inStock=true&sort=price_asc&option=Taille%3AM&cursor=x",
  )
})

it("fabrique des liens qui gardent les filtres et changent ce qu'on demande", () => {
  const filters = parseFilters({ q: "robe", min: "10", option: "Taille:M", curseur: "x" })

  expect(pageLink(filters, { cursor: "y" })).toBe("/produits?q=robe&min=10&option=Taille%3AM&curseur=y")
  expect(pageLink(filters, { cursor: undefined, min: undefined, options: [] })).toBe("/produits?q=robe")
  expect(pageLink({ options: [] })).toBe("/produits")
})

it("sait s'il y a des filtres actifs", () => {
  expect(hasFilters(parseFilters({ q: "robe", tri: "price_asc" }))).toBe(false)
  expect(hasFilters(parseFilters({ stock: "1" }))).toBe(true)
  expect(hasFilters(parseFilters({ max: "0" }))).toBe(true)
})
