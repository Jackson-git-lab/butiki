import { formatMoney } from "@butiki/ui/lib/utils"
import { useTranslations } from "next-intl"
import { hasFilters, pageLink, SORTS, type SearchFilters } from "../lib/search"
import type { SearchFacets, SearchPage } from "../lib/search-api"
import type { Category, PublicShop } from "../lib/storefront"
import { shopMarket } from "../lib/market"
import type { Template } from "./product-card"
import { ProductGrid } from "./product-grid"

const SORT_LABEL = {
  relevance: "sortRelevance",
  newest: "sortNewest",
  price_asc: "sortPriceAsc",
  price_desc: "sortPriceDesc",
} as const

const field =
  "h-11 w-full rounded-lg border border-input bg-card px-3 text-base outline-none focus-visible:border-[var(--shop-color)] focus-visible:ring-2 focus-visible:ring-[var(--shop-color)]/30 md:text-sm"

/**
 * Page de résultats de la recherche avancée : filtres (catégorie, prix, disponibilité, options), tris et pagination
 * par curseur. Tout est du HTML : le formulaire envoie ses valeurs dans l'adresse (GET), sans JavaScript. Sur
 * mobile les filtres sont repliés (sauf s'il y en a d'actifs) ; le bouton de pagination est un lien.
 */
export function SearchResults({
  shop,
  filters,
  page,
  facets,
  categories,
}: {
  shop: PublicShop
  filters: SearchFilters
  page: SearchPage
  facets: SearchFacets | null
  categories: Category[]
}) {
  const t = useTranslations("vitrine.shop")
  const s = useTranslations("vitrine.search")
  const { currency } = shopMarket(shop)
  const items = (page.items ?? []).map((hit) => hit.product).filter((p) => p != null)
  const category = categories.find((c) => c.id === filters.category)
  const sort = filters.sort ?? (filters.q ? "relevance" : "newest")
  const options = Object.entries(facets?.options ?? {})
  const filtered = hasFilters(filters)
  const bounds =
    facets?.minPrice != null && facets.maxPrice != null
      ? `${formatMoney(facets.minPrice, currency)} – ${formatMoney(facets.maxPrice, currency)}`
      : undefined

  return (
    <div className="mx-auto flex w-full max-w-7xl flex-col gap-8 px-5 pt-8 md:px-10">
      <header className="flex flex-col gap-2">
        <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">
          {filters.q ? t("resultsFor", { query: filters.q }) : (category?.name ?? t("allProducts"))}
        </h1>
        {page.totalItems != null && (
          <p className="text-sm text-muted-foreground tabular-nums">{t("count", { count: page.totalItems })}</p>
        )}
      </header>

      <form action="/produits" method="get" className="flex flex-col gap-4">
        {filters.q && <input type="hidden" name="q" value={filters.q} />}
        <div className="flex flex-wrap items-end gap-3">
          <details open={filtered} className="group min-w-0 flex-1 basis-full md:basis-auto">
            <summary className="inline-flex h-11 cursor-pointer list-none items-center rounded-full px-5 text-sm font-medium shadow-[inset_0_0_0_1px_var(--border)] [&::-webkit-details-marker]:hidden">
              {s("filters")}
            </summary>
            <div className="mt-4 grid gap-5 rounded-2xl border border-border bg-card p-4 sm:grid-cols-2 lg:grid-cols-4">
              {categories.length > 0 && (
                <label className="flex flex-col gap-1.5 text-sm font-medium">
                  {s("category")}
                  <select name="categorie" defaultValue={filters.category ?? ""} className={field}>
                    <option value="">{s("allCategories")}</option>
                    {categories.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name}
                      </option>
                    ))}
                  </select>
                </label>
              )}
              <fieldset className="flex flex-col gap-1.5">
                <legend className="mb-1.5 text-sm font-medium">
                  {s("price")}
                  {bounds && <span className="ml-2 font-normal text-muted-foreground">{bounds}</span>}
                </legend>
                <div className="flex gap-2">
                  <input
                    name="min"
                    inputMode="decimal"
                    aria-label={s("minPrice")}
                    placeholder={s("minPrice")}
                    defaultValue={filters.min}
                    className={field}
                  />
                  <input
                    name="max"
                    inputMode="decimal"
                    aria-label={s("maxPrice")}
                    placeholder={s("maxPrice")}
                    defaultValue={filters.max}
                    className={field}
                  />
                </div>
              </fieldset>
              <label className="flex min-h-11 items-center gap-3 text-sm font-medium">
                <input
                  type="checkbox"
                  name="stock"
                  value="1"
                  defaultChecked={filters.inStock}
                  className="size-5 accent-[var(--shop-color)]"
                />
                {s("inStock")}
              </label>
              {options.map(([name, values]) => (
                <fieldset key={name} className="flex flex-col gap-1.5 sm:col-span-2 lg:col-span-4">
                  <legend className="mb-1.5 text-sm font-medium">{name}</legend>
                  <div className="flex flex-wrap gap-2">
                    {values.map((value) => (
                      <label
                        key={value}
                        className="inline-flex min-h-11 items-center gap-2 rounded-full px-4 text-sm shadow-[inset_0_0_0_1px_var(--border)] has-[:checked]:bg-foreground has-[:checked]:text-background"
                      >
                        <input
                          type="checkbox"
                          name="option"
                          value={`${name}:${value}`}
                          defaultChecked={filters.options.includes(`${name}:${value}`)}
                          className="sr-only"
                        />
                        {value}
                      </label>
                    ))}
                  </div>
                </fieldset>
              ))}
            </div>
          </details>
          <label className="flex min-w-40 flex-col gap-1.5 text-sm font-medium">
            {s("sort")}
            <select name="tri" defaultValue={sort} className={field}>
              {SORTS.filter((o) => o !== "relevance" || filters.q).map((o) => (
                <option key={o} value={o}>
                  {s(SORT_LABEL[o])}
                </option>
              ))}
            </select>
          </label>
          <button
            type="submit"
            className="h-11 rounded-full bg-[var(--shop-color)] px-6 text-sm font-semibold text-white focus-visible:ring-2 focus-visible:ring-[var(--shop-color)]/40 focus-visible:outline-none"
          >
            {s("apply")}
          </button>
          {(filtered || filters.sort) && (
            <a
              href={pageLink({ options: [], q: filters.q })}
              className="inline-flex h-11 items-center text-sm underline underline-offset-4"
            >
              {s("reset")}
            </a>
          )}
        </div>
      </form>

      {items.length === 0 ? (
        <div className="flex flex-col items-start gap-3 py-10">
          <p className="text-lg">
            {filters.q ? t("noResults", { query: filters.q }) : filtered ? s("emptyFiltered") : t("empty")}
          </p>
          {(filtered || filters.q) && (
            <a href="/produits" className="underline underline-offset-4">
              {t("allProducts")}
            </a>
          )}
        </div>
      ) : (
        <ProductGrid products={items} template={(shop.template ?? "GENERAL") as Template} currency={currency} />
      )}

      {(page.nextCursor || filters.cursor) && (
        <nav aria-label={t("pagination")} className="flex items-center justify-center gap-6 text-sm">
          {filters.cursor && (
            <a href={pageLink(filters, { cursor: undefined })} className="underline underline-offset-4">
              {s("firstPage")}
            </a>
          )}
          {page.nextCursor && (
            <a
              href={pageLink(filters, { cursor: page.nextCursor })}
              rel="next"
              className="underline underline-offset-4"
            >
              {s("more")}
            </a>
          )}
        </nav>
      )}
    </div>
  )
}
