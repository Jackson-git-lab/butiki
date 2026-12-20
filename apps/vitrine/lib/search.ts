import { majorAmount } from "@butiki/ui/lib/utils"

/** Longueur maximale d'une recherche : la même limite que l'API. */
export const MAX_QUERY = 100

export const SORTS = ["relevance", "newest", "price_asc", "price_desc"] as const
export type Sort = (typeof SORTS)[number]

/** Ce que l'adresse de la page de résultats demande ; les montants sont dans l'unité de la devise (15000 FCFA). */
export interface SearchFilters {
  q?: string
  category?: string
  /** Unité de la devise, pas unité mineure : c'est ce que le client tape. */
  min?: number
  max?: number
  inStock?: boolean
  sort?: Sort
  /** « Taille:M » */
  options: string[]
  cursor?: string
}

type Raw = Record<string, string | string[] | undefined>

const first = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value)

const amount = (value: string | undefined) => {
  if (!value || !/^\d{1,12}([.,]\d{1,3})?$/.test(value.trim())) return undefined
  return Number(value.trim().replace(",", "."))
}

/** Lit l'adresse de la page, sans rien croire : une valeur inconnue est ignorée. */
export function parseFilters(raw: Raw): SearchFilters {
  const sort = first(raw.tri)
  const options = ([] as string[])
    .concat(raw.option ?? [])
    .filter((o) => /^[^:]{1,30}:.{1,30}$/.test(o))
    .slice(0, 12)
  return {
    q: first(raw.q)?.trim().slice(0, MAX_QUERY) || undefined,
    category: first(raw.categorie) || undefined,
    min: amount(first(raw.min)),
    max: amount(first(raw.max)),
    inStock: first(raw.stock) === "1" || undefined,
    sort: SORTS.find((s) => s === sort),
    options,
    cursor: first(raw.curseur)?.slice(0, 200) || undefined,
  }
}

/** Montant tapé (unité de la devise) → unité mineure attendue par l'API : 1 GMD → 100 bututs, 1 FCFA → 1. */
export function toMinor(value: number, currency: string) {
  return Math.round(value / majorAmount(1, currency))
}

/** Paramètres de l'API de recherche, pour une boutique dans cette devise. */
export function apiParams(filters: SearchFilters, currency: string, limit = 24) {
  const params = new URLSearchParams({ limit: String(limit) })
  if (filters.q) params.set("q", filters.q)
  if (filters.category) params.set("category", filters.category)
  if (filters.min != null) params.set("minPrice", String(toMinor(filters.min, currency)))
  if (filters.max != null) params.set("maxPrice", String(toMinor(filters.max, currency)))
  if (filters.inStock) params.set("inStock", "true")
  if (filters.sort) params.set("sort", filters.sort)
  for (const option of filters.options) params.append("option", option)
  if (filters.cursor) params.set("cursor", filters.cursor)
  return params
}

/** Adresse de la page de résultats avec ces filtres (`changes` écrase, `undefined` retire). */
export function pageLink(filters: SearchFilters, changes: Partial<SearchFilters> = {}) {
  const f = { ...filters, ...changes }
  const params = new URLSearchParams()
  if (f.q) params.set("q", f.q)
  if (f.category) params.set("categorie", f.category)
  if (f.min != null) params.set("min", String(f.min))
  if (f.max != null) params.set("max", String(f.max))
  if (f.inStock) params.set("stock", "1")
  if (f.sort) params.set("tri", f.sort)
  for (const option of f.options) params.append("option", option)
  if (f.cursor) params.set("curseur", f.cursor)
  const text = params.toString()
  return text ? `/produits?${text}` : "/produits"
}

/** Filtres autres que la recherche et le tri : sert à ouvrir le panneau de filtres quand il y en a. */
export function hasFilters(filters: SearchFilters) {
  return Boolean(
    filters.category || filters.min != null || filters.max != null || filters.inStock || filters.options.length,
  )
}
