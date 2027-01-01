import { Alert02Icon, PlusSignIcon, Search01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card } from "@butiki/ui/components/ui/card"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@butiki/ui/components/ui/select"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { ToggleGroup, ToggleGroupItem } from "@butiki/ui/components/ui/toggle-group"
import { Price } from "@butiki/ui/components/commerce"
import { cn } from "@butiki/ui/lib/utils"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import {
  listCategories,
  listProducts,
  type Category,
  type Product,
  type ProductPage,
  type ProductStatus,
} from "../products/products-api"
import { useCurrentShop } from "../products/use-shop"
import { SHOP_WIZARD } from "./sign-up"

const VIEWS = ["ALL", "ACTIVE", "DRAFT"] as const
type View = (typeof VIEWS)[number]
const ALL_CATEGORIES = "all"

type ListState = { kind: "loading" } | { kind: "error" } | { kind: "ready"; page: ProductPage }

/** Liste des produits : filtre par statut et catégorie, recherche par nom, pages de 20. */
export function ProductsPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
        {shop.kind === "ready" && (
          <div className="flex flex-wrap items-center gap-2">
            <Button asChild variant="ghost" size="sm">
              <Link to="/produits/import">{t("importLink")}</Link>
            </Button>
            <Button asChild>
              <Link to="/produits/nouveau">
                <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                {t("add")}
              </Link>
            </Button>
          </div>
        )}
      </div>
      {shop.kind === "loading" && <ListSkeleton />}
      {shop.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("errors.generic")}
        </p>
      )}
      {shop.kind === "no-shop" && (
        <Button asChild className="self-start">
          <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
        </Button>
      )}
      {shop.kind === "ready" && <ProductList shopId={shop.shop.id!} />}
    </div>
  )
}

function ProductList({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products" })
  const [view, setView] = useState<View>("ALL")
  const [search, setSearch] = useState("")
  const [query, setQuery] = useState("")
  const [category, setCategory] = useState(ALL_CATEGORIES)
  const [page, setPage] = useState(0)
  const [categories, setCategories] = useState<Category[]>([])
  const [state, setState] = useState<ListState>({ kind: "loading" })
  const [retry, setRetry] = useState(0)

  // La recherche part 300 ms après la dernière frappe.
  useEffect(() => {
    const timer = setTimeout(() => {
      setQuery(search.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [search])

  useEffect(() => {
    listCategories(shopId)
      .then(setCategories)
      .catch(() => setCategories([]))
  }, [shopId])

  useEffect(() => {
    let active = true
    listProducts(shopId, {
      q: query,
      status: view === "ALL" ? undefined : (view as ProductStatus),
      categoryId: category === ALL_CATEGORIES ? undefined : category,
      page,
    })
      .then((result) => active && setState({ kind: "ready", page: result }))
      .catch(() => active && setState({ kind: "error" }))
    return () => {
      active = false
    }
  }, [shopId, query, view, category, page, retry])

  const filtered = query !== "" || view !== "ALL" || category !== ALL_CATEGORIES
  const ready = state.kind === "ready" ? state.page : null
  const items = ready?.items ?? []

  if (ready && ready.totalItems === 0 && !filtered) {
    return (
      <Card className="items-center gap-3 px-6 py-12 text-center">
        <h2 className="text-lg font-semibold">{t("empty.title")}</h2>
        <p className="max-w-sm text-sm text-muted-foreground">{t("empty.description")}</p>
        <Button asChild>
          <Link to="/produits/nouveau">{t("add")}</Link>
        </Button>
      </Card>
    )
  }

  return (
    <>
      <ToggleGroup
        type="single"
        value={view}
        onValueChange={(v: string) => {
          if (!v) return
          setView(v as View)
          setPage(0)
        }}
        variant="outline"
        aria-label={t("filter")}
        className="w-max"
      >
        {VIEWS.map((id) => (
          <ToggleGroupItem key={id} value={id} className="px-3.5 whitespace-nowrap">
            {t(`views.${id}`)}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>
      <div className="flex flex-col gap-2 sm:flex-row">
        <div className="relative flex-1 sm:max-w-sm">
          <HugeiconsIcon
            icon={Search01Icon}
            strokeWidth={2}
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
          />
          <input
            type="search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder={t("search")}
            aria-label={t("search")}
            className="h-11 w-full rounded-lg border border-input bg-card pr-3 pl-9 text-base outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 md:h-9 md:text-sm"
          />
        </div>
        {categories.length > 0 && (
          <Select
            value={category}
            onValueChange={(v: string) => {
              setCategory(v)
              setPage(0)
            }}
          >
            <SelectTrigger className="w-full bg-card sm:w-52" aria-label={t("category")}>
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_CATEGORIES}>{t("allCategories")}</SelectItem>
              {categories.map((c) => (
                <SelectItem key={c.id} value={c.id!}>
                  {c.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        )}
      </div>

      {state.kind === "loading" && <ListSkeleton />}
      {state.kind === "error" && (
        <div role="alert" className="flex flex-col items-start gap-2">
          <p className="text-danger">{t("errors.generic")}</p>
          <Button variant="outline" onClick={() => setRetry((r) => r + 1)}>
            {t("retry")}
          </Button>
        </div>
      )}
      {ready && items.length === 0 && <p className="text-center text-sm text-muted-foreground">{t("noMatch")}</p>}
      {ready && items.length > 0 && (
        <Card className="gap-0 overflow-hidden py-0">
          <ul className="md:hidden" aria-label={t("title")}>
            {items.map((p) => (
              <li key={p.id} className="border-b border-border/70 last:border-0">
                <Link to={`/produits/${p.id}`} className="flex items-center gap-3 px-4 py-3 active:bg-muted/60">
                  <Thumb product={p} />
                  <span className="flex min-w-0 flex-1 flex-col gap-1">
                    <span className="truncate text-[15px] font-medium">{p.name}</span>
                    <span className="text-[13px]">
                      <Stock product={p} />
                    </span>
                  </span>
                  <span className="flex flex-col items-end gap-1">
                    <Price amount={p.priceAmount ?? 0} className="text-[15px]" />
                    <Status product={p} />
                  </span>
                </Link>
              </li>
            ))}
          </ul>
          <Table className="hidden md:table">
            <TableHeader>
              <TableRow className="hover:bg-transparent">
                <TableHead>{t("columns.product")}</TableHead>
                <TableHead>{t("columns.status")}</TableHead>
                <TableHead>{t("columns.stock")}</TableHead>
                <TableHead className="text-right">{t("columns.price")}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((p) => (
                <TableRow key={p.id} className="relative">
                  <TableCell>
                    <Link
                      to={`/produits/${p.id}`}
                      className="flex items-center gap-3 font-medium after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-ring focus-visible:after:ring-inset"
                    >
                      <Thumb product={p} />
                      {p.name}
                    </Link>
                  </TableCell>
                  <TableCell>
                    <Status product={p} />
                  </TableCell>
                  <TableCell>
                    <Stock product={p} />
                  </TableCell>
                  <TableCell className="text-right">
                    <Price amount={p.priceAmount ?? 0} compareAt={p.compareAtAmount} />
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}
      {ready && ready.totalPages! > 1 && (
        <nav className="flex items-center justify-center gap-3" aria-label={t("pagination")}>
          <Button variant="outline" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            {t("previous")}
          </Button>
          <span className="text-sm text-muted-foreground tabular-nums">
            {t("pageOf", { page: page + 1, total: ready.totalPages })}
          </span>
          <Button
            variant="outline"
            size="sm"
            disabled={page + 1 >= ready.totalPages!}
            onClick={() => setPage((p) => p + 1)}
          >
            {t("next")}
          </Button>
        </nav>
      )}
    </>
  )
}

function Thumb({ product }: { product: Product }) {
  const image = product.images?.[0]
  return image ? (
    <img
      src={image.url}
      srcSet={image.srcset}
      sizes="48px"
      alt=""
      className="size-12 shrink-0 rounded-lg object-cover md:size-10"
      loading="lazy"
    />
  ) : (
    <span className="size-12 shrink-0 rounded-lg bg-muted md:size-10" aria-hidden />
  )
}

function Status({ product }: { product: Product }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products" })
  if (product.moderationStatus === "REMOVED") return <Badge variant="danger">{t("moderation.badge")}</Badge>
  return product.status === "ACTIVE" ? (
    <Badge variant="success">{t("status.ACTIVE")}</Badge>
  ) : (
    <Badge variant="neutral">{t("status.DRAFT")}</Badge>
  )
}

function Stock({ product }: { product: Product }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products" })
  const count = product.stockQuantity ?? 0
  if (count === 0) return <span className="text-muted-foreground tabular-nums">{t("stock.out")}</span>
  return (
    <span className={cn("inline-flex items-center gap-1 tabular-nums", product.lowStock && "font-medium text-warning")}>
      {product.lowStock && <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-3.5" />}
      {t("stock.count", { count })}
      {product.lowStock && <span className="sr-only">{t("stock.low")}</span>}
    </span>
  )
}

function ListSkeleton() {
  return (
    <div className="flex flex-col gap-2" aria-busy="true">
      {[0, 1, 2].map((i) => (
        <Skeleton key={i} className="h-14 w-full rounded-xl" />
      ))}
    </div>
  )
}
