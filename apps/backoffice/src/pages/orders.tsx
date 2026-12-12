import { Button } from "@butiki/ui/components/ui/button"
import { Card } from "@butiki/ui/components/ui/card"
import { Empty, EmptyDescription, EmptyHeader, EmptyMedia, EmptyTitle } from "@butiki/ui/components/ui/empty"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@butiki/ui/components/ui/tabs"
import { formatMoney } from "@butiki/ui/lib/utils"
import { ArrowRight01Icon, Search01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useSearchParams } from "react-router"
import { failureKey, formatDate, type ErrorKey } from "../orders/order-errors"
import { StatusBadge } from "../orders/order-ui"
import { listOrders, matchesSearch, TABS, type OrderPage, type Tab } from "../orders/orders-api"
import { useCurrentShop } from "../products/use-shop"
import { SHOP_WIZARD } from "./sign-up"

/** Résultat d'une requête, rangé sous sa clé : tant que la clé courante diffère, on est en chargement. */
type ListState = { key: string } & ({ kind: "error"; message: ErrorKey } | { kind: "ready"; page: OrderPage })

/** Commandes : liste par onglet (à traiter, payées, expédiées, terminées), recherche, accès au détail. */
export function OrdersPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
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
      {shop.kind === "ready" && <OrderList shopId={shop.shop.id!} />}
    </div>
  )
}

function OrderList({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  // « ?vue=TO_HANDLE » ouvre directement un onglet (lien de l'accueil).
  const [params] = useSearchParams()
  const [tab, setTab] = useState<Tab>(() => TABS.find((id) => id === params.get("vue")) ?? "ALL")
  const [page, setPage] = useState(0)
  const [search, setSearch] = useState("")
  const [result, setResult] = useState<ListState>()
  const [retry, setRetry] = useState(0)
  const key = `${shopId}|${tab}|${page}|${retry}`
  const state = result?.key === key ? result : undefined

  useEffect(() => {
    let active = true
    listOrders(shopId, tab, page)
      .then((loaded) => active && setResult({ key, kind: "ready", page: loaded }))
      .catch((error) => active && setResult({ key, kind: "error", message: failureKey(error) }))
    return () => {
      active = false
    }
  }, [shopId, tab, page, key])

  const ready = state?.kind === "ready" ? state.page : null
  const rows = ready ? ready.items.filter((o) => matchesSearch(o, search)) : []

  return (
    <Tabs
      value={tab}
      onValueChange={(value) => {
        setTab(value as Tab)
        setPage(0)
      }}
    >
      <Card className="gap-0 overflow-hidden py-0">
        <div className="flex flex-col gap-3 border-b border-border/70 px-3 py-3 md:flex-row md:items-center md:px-4">
          <TabsList aria-label={t("tabsLabel")} className="max-w-full justify-start gap-1 overflow-x-auto">
            {TABS.map((id) => (
              <TabsTrigger key={id} value={id} className="flex-none px-3 whitespace-nowrap">
                {t(`tabs.${id}`)}
              </TabsTrigger>
            ))}
          </TabsList>
          <div className="relative md:ml-auto md:w-64">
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
              aria-label={t("searchLabel")}
              className="h-11 w-full rounded-lg border border-input bg-card pr-3 pl-9 text-base outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 md:h-9 md:text-sm"
            />
          </div>
        </div>

        <TabsContent value={tab} className="m-0">
          {!state && <ListSkeleton />}
          {state?.kind === "error" && (
            <div role="alert" className="flex flex-col items-start gap-2 px-4 py-6">
              <p className="text-danger">{t(state.message)}</p>
              <Button variant="outline" onClick={() => setRetry((r) => r + 1)}>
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
                <EmptyTitle>
                  {ready.totalItems === 0 && tab === "ALL" ? t("empty.title") : t("noMatch.title")}
                </EmptyTitle>
                <EmptyDescription>
                  {ready.totalItems === 0 && tab === "ALL" ? t("empty.description") : t("noMatch.description")}
                </EmptyDescription>
              </EmptyHeader>
            </Empty>
          )}
          {ready && rows.length > 0 && (
            <>
              {/* Mobile : liste */}
              <ul className="md:hidden" aria-label={t("title")}>
                {rows.map((o) => (
                  <li key={o.id} className="border-b border-border/70 last:border-0">
                    <Link to={`/commandes/${o.id}`} className="flex gap-3 px-4 py-3.5 active:bg-muted/60">
                      <span className="flex min-w-0 flex-1 flex-col gap-1.5">
                        <span className="flex items-baseline justify-between gap-3">
                          <span className="text-[15px] font-semibold tabular">{t("order", { number: o.number })}</span>
                          <span className="text-[15px] font-medium tabular">
                            {formatMoney(o.totalAmount, o.currency)}
                          </span>
                        </span>
                        <span className="truncate text-[13px] text-muted-foreground">
                          {o.customerName ?? o.customerPhone} · {formatDate(o.createdAt, i18n.language)}
                        </span>
                        <span className="flex flex-wrap gap-1.5">
                          <StatusBadge status={o.status} />
                        </span>
                      </span>
                      <HugeiconsIcon
                        icon={ArrowRight01Icon}
                        strokeWidth={2}
                        className="mt-1 size-4 text-muted-foreground/70"
                      />
                    </Link>
                  </li>
                ))}
              </ul>

              {/* Bureau : tableau */}
              <Table className="hidden md:table">
                <TableHeader>
                  <TableRow className="hover:bg-transparent">
                    <TableHead>{t("columns.order")}</TableHead>
                    <TableHead>{t("columns.date")}</TableHead>
                    <TableHead>{t("columns.customer")}</TableHead>
                    <TableHead className="text-right">{t("columns.total")}</TableHead>
                    <TableHead>{t("columns.payment")}</TableHead>
                    <TableHead>{t("columns.status")}</TableHead>
                    <TableHead>{t("columns.items")}</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {rows.map((o) => (
                    <TableRow key={o.id} className="relative cursor-pointer">
                      <TableCell className="font-semibold tabular">
                        <Link
                          to={`/commandes/${o.id}`}
                          className="after:absolute after:inset-0 focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-ring focus-visible:after:ring-inset"
                        >
                          {t("order", { number: o.number })}
                        </Link>
                      </TableCell>
                      <TableCell className="text-muted-foreground">{formatDate(o.createdAt, i18n.language)}</TableCell>
                      <TableCell>{o.customerName ?? o.customerPhone}</TableCell>
                      <TableCell className="text-right tabular">{formatMoney(o.totalAmount, o.currency)}</TableCell>
                      <TableCell>{t(`method.${o.paymentMethod}`)}</TableCell>
                      <TableCell>
                        <StatusBadge status={o.status} />
                      </TableCell>
                      <TableCell className="text-muted-foreground tabular">
                        {t("items", { count: o.itemCount })}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </>
          )}
        </TabsContent>
      </Card>

      {ready && (
        <p className="text-center text-xs text-muted-foreground tabular">{t("count", { count: rows.length })}</p>
      )}
      {ready && ready.totalPages > 1 && (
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
            disabled={page + 1 >= ready.totalPages}
            onClick={() => setPage((p) => p + 1)}
          >
            {t("next")}
          </Button>
        </nav>
      )}
    </Tabs>
  )
}

function ListSkeleton() {
  return (
    <div className="flex flex-col gap-2 p-3" aria-busy="true">
      {[0, 1, 2].map((i) => (
        <Skeleton key={i} className="h-14 w-full rounded-xl" />
      ))}
    </div>
  )
}
