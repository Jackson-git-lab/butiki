import { Button } from "@butiki/ui/components/ui/button"
import { Card } from "@butiki/ui/components/ui/card"
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@butiki/ui/components/ui/empty"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { formatMoney } from "@butiki/ui/lib/utils"
import { ArrowRight01Icon, Search01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { displayName, errorKey, listCustomers, type CustomerPage, type ErrorKey } from "../customers/customers-api"
import { formatDate } from "../orders/order-errors"
import { useCurrentShop } from "../products/use-shop"
import { SHOP_WIZARD } from "./sign-up"

type Loaded = { kind: "loading" } | { kind: "error"; message: ErrorKey } | { kind: "ready"; page: CustomerPage }

/** Clients de la boutique : recherche, pagination, accès à la fiche. */
export function CustomersPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
        <Button asChild variant="outline" className="min-h-11">
          <Link to="/clients/numeros-bloques">{t("blocked.link")}</Link>
        </Button>
      </div>
      {shop.kind === "loading" && <ListSkeleton label={t("loading")} />}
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
      {shop.kind === "ready" && <CustomerList shopId={shop.shop.id!} />}
    </div>
  )
}

function CustomerList({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const [search, setSearch] = useState("")
  const [query, setQuery] = useState("")
  const [page, setPage] = useState(0)
  const [state, setState] = useState<Loaded>({ kind: "loading" })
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
    let active = true
    listCustomers(shopId, query, page)
      .then((loaded) => active && setState({ kind: "ready", page: loaded }))
      .catch((err) => active && setState({ kind: "error", message: errorKey(err) }))
    return () => {
      active = false
    }
  }, [shopId, query, page, retry])

  const ready = state.kind === "ready" ? state.page : null
  const rows = ready?.items ?? []
  const contact = (c: (typeof rows)[number]) => [c.phone, c.email].filter(Boolean).join(" · ")
  const lastOrder = (c: (typeof rows)[number]) => (c.lastOrderAt ? formatDate(c.lastOrderAt, i18n.language) : "–")

  return (
    <>
      <Card className="gap-0 overflow-hidden py-0">
        <div className="relative border-b border-border/70 p-3">
          <HugeiconsIcon
            icon={Search01Icon}
            strokeWidth={2}
            className="pointer-events-none absolute top-1/2 left-6 size-4 -translate-y-1/2 text-muted-foreground"
          />
          <input
            type="search"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value)
              setState({ kind: "loading" })
            }}
            placeholder={t("search")}
            aria-label={t("searchLabel")}
            className="h-11 w-full rounded-lg border border-input bg-card pr-3 pl-9 text-base outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 md:h-9 md:text-sm"
          />
        </div>

        {state.kind === "loading" && <ListSkeleton label={t("loading")} />}
        {state.kind === "error" && (
          <div role="alert" className="flex flex-col items-start gap-2 px-4 py-6">
            <p className="text-danger">{t(state.message)}</p>
            <Button variant="outline" className="min-h-11" onClick={() => setRetry((r) => r + 1)}>
              {t("retry")}
            </Button>
          </div>
        )}
        {ready && rows.length === 0 && (
          <Empty className="py-12">
            <EmptyHeader>
              <EmptyMedia variant="icon">
                <HugeiconsIcon icon={Search01Icon} strokeWidth={2} />
              </EmptyMedia>
              <EmptyTitle>{query ? t("noMatch.title") : t("empty.title")}</EmptyTitle>
              <EmptyDescription>{query ? t("noMatch.description") : t("empty.description")}</EmptyDescription>
            </EmptyHeader>
          </Empty>
        )}
        {ready && rows.length > 0 && (
          <>
            {/* Mobile : liste */}
            <ul className="md:hidden" aria-label={t("title")}>
              {rows.map((c) => (
                <li key={c.id} className="border-b border-border/70 last:border-0">
                  <Link
                    to={`/clients/${c.id}`}
                    className="flex min-h-11 gap-3 px-4 py-3.5 active:bg-muted/60 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-ring"
                  >
                    <span className="flex min-w-0 flex-1 flex-col gap-1">
                      <span className="flex items-baseline justify-between gap-3">
                        <span className="min-w-0 truncate text-[15px] font-semibold">
                          {displayName(c) ?? t("noName")}
                        </span>
                        <span className="shrink-0 text-[15px] font-medium tabular">
                          {formatMoney(c.totalSpentAmount, c.currency)}
                        </span>
                      </span>
                      <span className="truncate text-[13px] text-muted-foreground">{contact(c)}</span>
                      <span className="text-[13px] text-muted-foreground">
                        {t("ordersCount", { count: c.ordersCount })} · {lastOrder(c)}
                      </span>
                    </span>
                    <HugeiconsIcon
                      icon={ArrowRight01Icon}
                      strokeWidth={2}
                      className="mt-1 size-4 shrink-0 text-muted-foreground/70"
                    />
                  </Link>
                </li>
              ))}
            </ul>

            {/* Bureau : tableau */}
            <Table className="hidden md:table">
              <TableHeader>
                <TableRow className="hover:bg-transparent">
                  <TableHead>{t("columns.customer")}</TableHead>
                  <TableHead>{t("columns.contact")}</TableHead>
                  <TableHead>{t("columns.orders")}</TableHead>
                  <TableHead className="text-right">{t("columns.spent")}</TableHead>
                  <TableHead>{t("columns.last")}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((c) => (
                  <TableRow key={c.id} className="relative cursor-pointer">
                    <TableCell className="max-w-56 truncate font-semibold">
                      <Link
                        to={`/clients/${c.id}`}
                        className="after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-ring focus-visible:after:ring-inset"
                      >
                        {displayName(c) ?? t("noName")}
                      </Link>
                    </TableCell>
                    <TableCell className="max-w-64 truncate text-muted-foreground">{contact(c)}</TableCell>
                    <TableCell className="tabular">{c.ordersCount}</TableCell>
                    <TableCell className="text-right tabular">{formatMoney(c.totalSpentAmount, c.currency)}</TableCell>
                    <TableCell className="text-muted-foreground">{lastOrder(c)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </>
        )}
      </Card>

      {ready && ready.totalItems > 0 && (
        <p className="text-center text-xs text-muted-foreground tabular">{t("count", { count: ready.totalItems })}</p>
      )}
      {ready && ready.totalPages > 1 && (
        <nav className="flex items-center justify-center gap-3" aria-label={t("pagination")}>
          <Button variant="outline" className="min-h-11" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            {t("previous")}
          </Button>
          <span className="text-sm text-muted-foreground tabular-nums">
            {t("pageOf", { page: page + 1, total: ready.totalPages })}
          </span>
          <Button
            variant="outline"
            className="min-h-11"
            disabled={page + 1 >= ready.totalPages}
            onClick={() => setPage((p) => p + 1)}
          >
            {t("next")}
          </Button>
        </nav>
      )}
    </>
  )
}

function ListSkeleton({ label }: { label: string }) {
  return (
    <div className="flex flex-col gap-2 p-3" role="status" aria-busy="true" aria-label={label}>
      {[0, 1, 2].map((i) => (
        <Skeleton key={i} className="h-14 w-full rounded-xl" />
      ))}
    </div>
  )
}
