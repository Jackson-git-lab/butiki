import { cn } from "@butiki/ui/lib/utils"
import { getTranslations } from "next-intl/server"
import { headers } from "next/headers"
import { notFound } from "next/navigation"
import type { Template } from "../../../../../components/product-card"
import { ProductGrid } from "../../../../../components/product-grid"
import { SearchResults } from "../../../../../components/search-results"
import { shopMarket } from "../../../../../lib/market"
import { parseFilters } from "../../../../../lib/search"
import { loadFacets, loadSearch } from "../../../../../lib/search-api"
import { pageMetadata } from "../../../../../lib/seo"
import { loadCategories, loadProducts, loadShop } from "../../../../../lib/storefront"

type Props = {
  params: Promise<{ slug: string }>
  searchParams: Promise<Record<string, string | string[] | undefined>>
}

export async function generateMetadata({ params, searchParams }: Props) {
  const [{ slug }, query] = await Promise.all([params, searchParams])
  const q = typeof query.q === "string" ? query.q : undefined
  const page = typeof query.page === "string" ? query.page : undefined
  const [shop, t] = await Promise.all([loadShop(slug), getTranslations("vitrine.shop")])
  if (!shop) return {}
  // Les résultats de recherche et les pages suivantes ne sont pas référencés ; la catégorie renvoie à la liste complète par l'adresse canonique.
  return pageMetadata(shop, "/produits", {
    title: q ? t("resultsFor", { query: q }) : `${t(query.promo === "1" ? "sales" : "products")} · ${shop.name ?? ""}`,
    noindex: Boolean(q) || query.promo === "1" || Number.parseInt(page ?? "1", 10) > 1,
  })
}

/** Tous les produits en vente, par catégorie, ou les résultats d'une recherche (plein texte côté API). */
export default async function ProductsPage({ params, searchParams }: Props) {
  const [{ slug }, query] = await Promise.all([params, searchParams])
  const q = (typeof query.q === "string" ? query.q : undefined)?.trim().slice(0, 100) || undefined
  const page = Math.max(0, Number.parseInt(typeof query.page === "string" ? query.page : "1", 10) - 1 || 0)
  const promo = query.promo === "1"
  const [shop, categories, t] = await Promise.all([
    loadShop(slug),
    loadCategories(slug),
    getTranslations("vitrine.shop"),
  ])
  if (!shop?.published) notFound()
  // Offre avec recherche avancée : filtres, tris et curseur. Sinon (403), la recherche simple ci-dessous.
  const filters = parseFilters(query)
  const forwardedFor = (await headers()).get("x-forwarded-for")
  // Les promotions (liens des publicités) se lisent sans la recherche avancée.
  const advanced = promo ? null : await loadSearch(slug, filters, shopMarket(shop).currency, forwardedFor)
  if (advanced?.kind === "ok") {
    const facets = await loadFacets(slug, forwardedFor)
    return <SearchResults shop={shop} filters={filters} page={advanced.page} facets={facets} categories={categories} />
  }
  const category = promo ? undefined : categories.find((c) => c.id === query.categorie)
  const result = await loadProducts(slug, { q, categoryId: category?.id, page, promo })
  const items = result.items ?? []
  const totalPages = result.totalPages ?? 0
  const link = (changes: Record<string, string | undefined>) => {
    const next = new URLSearchParams()
    const merged = { q, categorie: category?.id, promo: promo ? "1" : undefined, ...changes }
    for (const [key, value] of Object.entries(merged)) if (value) next.set(key, value)
    const text = next.toString()
    return text ? `/produits?${text}` : "/produits"
  }

  return (
    <div className="mx-auto flex w-full max-w-7xl flex-col gap-8 px-5 pt-8 md:px-10">
      <header className="flex flex-col gap-2">
        <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight md:text-[2.5rem]">
          {promo ? t("sales") : q ? t("resultsFor", { query: q }) : (category?.name ?? t("allProducts"))}
        </h1>
        <p className="text-sm text-muted-foreground tabular-nums">{t("count", { count: result.totalItems ?? 0 })}</p>
      </header>

      {categories.length > 0 && !q && !promo && (
        <nav aria-label={t("categories")} className="-mx-5 overflow-x-auto px-5 md:mx-0 md:px-0">
          <ul className="flex w-max gap-2">
            {[{ id: undefined, name: t("allProducts") }, ...categories].map((c) => {
              const active = (c.id ?? null) === (category?.id ?? null)
              return (
                <li key={c.id ?? "tout"}>
                  <a
                    href={link({ categorie: c.id, page: undefined })}
                    aria-current={active ? "page" : undefined}
                    className={cn(
                      "inline-flex h-10 items-center rounded-full px-4 text-sm whitespace-nowrap shadow-[inset_0_0_0_1px_var(--border)]",
                      active && "bg-foreground text-background shadow-none",
                    )}
                  >
                    {c.name}
                  </a>
                </li>
              )
            })}
          </ul>
        </nav>
      )}

      {items.length === 0 ? (
        <div className="flex flex-col items-start gap-3 py-10">
          <p className="text-lg">{q ? t("noResults", { query: q }) : t("empty")}</p>
          {q && (
            <a href="/produits" className="underline underline-offset-4">
              {t("allProducts")}
            </a>
          )}
        </div>
      ) : (
        <ProductGrid
          products={items}
          template={(shop.template ?? "GENERAL") as Template}
          currency={shopMarket(shop).currency}
        />
      )}

      {totalPages > 1 && (
        <nav aria-label={t("pagination")} className="flex items-center justify-center gap-4 text-sm">
          {page > 0 && (
            <a
              href={link({ page: page > 1 ? String(page) : undefined })}
              rel="prev"
              className="underline underline-offset-4"
            >
              {t("previous")}
            </a>
          )}
          <span className="text-muted-foreground tabular-nums">
            {t("pageOf", { page: page + 1, total: totalPages })}
          </span>
          {page + 1 < totalPages && (
            <a href={link({ page: String(page + 2) })} rel="next" className="underline underline-offset-4">
              {t("next")}
            </a>
          )}
        </nav>
      )}
    </div>
  )
}
