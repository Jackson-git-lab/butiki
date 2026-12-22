import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { formatMoney } from "@butiki/ui/lib/utils"
import { ArrowLeft01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { useCallback, useEffect, useState, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { Link, useParams } from "react-router"
import { CustomerConsents } from "../customers/customer-consents"
import { CustomerForm } from "../customers/customer-form"
import {
  displayName,
  errorKey,
  getCustomer,
  type Customer,
  type CustomerDetail,
  type CustomerErasure,
  type ErrorKey,
} from "../customers/customers-api"
import { OwnerActions } from "../customers/owner-actions"
import { formatDate } from "../orders/order-errors"
import { StatusBadge } from "../orders/order-ui"
import { useCurrentShop } from "../products/use-shop"
import { SHOP_WIZARD } from "./sign-up"

type Loaded =
  | { kind: "loading" }
  | { kind: "error"; message: ErrorKey }
  | { kind: "not-found" }
  | { kind: "ready"; detail: CustomerDetail }

/** Fiche d'un client : coordonnées, consentements, adresses, commandes, export et effacement. */
export function CustomerDetailPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const shop = useCurrentShop()

  return (
    <div className="flex flex-col gap-5">
      <Link
        to="/clients"
        className="inline-flex min-h-11 items-center gap-1 self-start text-sm text-muted-foreground hover:text-foreground"
      >
        <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} className="size-4" />
        {t("detail.back")}
      </Link>
      {shop.kind === "loading" && <Skeleton className="h-40 w-full rounded-xl" />}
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
      {shop.kind === "ready" && <CustomerView shopId={shop.shop.id!} />}
    </div>
  )
}

function CustomerView({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const { customerId = "" } = useParams()
  const [state, setState] = useState<Loaded>({ kind: "loading" })
  const [retry, setRetry] = useState(0)
  const [erasure, setErasure] = useState<CustomerErasure | null>(null)

  useEffect(() => {
    let active = true
    getCustomer(shopId, customerId)
      .then((detail) => active && setState({ kind: "ready", detail }))
      .catch((err) => {
        if (!active) return
        const message = errorKey(err)
        setState(message === "errors.notFound" ? { kind: "not-found" } : { kind: "error", message })
      })
    return () => {
      active = false
    }
  }, [shopId, customerId, retry])

  const setCustomer = useCallback(
    (customer: Customer) =>
      setState((s) => (s.kind === "ready" ? { kind: "ready", detail: { ...s.detail, customer } } : s)),
    [],
  )

  if (state.kind === "loading") {
    return (
      <div className="flex flex-col gap-4" role="status" aria-busy="true" aria-label={t("loading")}>
        <Skeleton className="h-8 w-64" />
        <Skeleton className="h-40 w-full rounded-xl" />
      </div>
    )
  }
  if (state.kind === "not-found") return <p role="alert">{t("detail.notFound")}</p>
  if (state.kind === "error") {
    return (
      <div role="alert" className="flex flex-col items-start gap-2">
        <p className="text-danger">{t(state.message)}</p>
        <Button
          variant="outline"
          className="min-h-11"
          onClick={() => {
            setState({ kind: "loading" })
            setRetry((r) => r + 1)
          }}
        >
          {t("retry")}
        </Button>
      </div>
    )
  }

  const { customer, addresses, orders } = state.detail
  const erased = customer.erased
  const stat = (label: string, value: ReactNode) => (
    <div className="flex flex-col gap-0.5">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className="text-base font-semibold tabular">{value}</dd>
    </div>
  )

  return (
    <>
      <h1 className="text-3xl font-semibold tracking-tight">{displayName(customer) ?? t("noName")}</h1>

      {erasure && (
        <p role="status" className="rounded-xl bg-muted px-4 py-3 text-sm">
          {t("erase.done", { orders: erasure.ordersKept, addresses: erasure.addressesDeleted })}
        </p>
      )}
      {erased && (
        <p className="rounded-xl bg-muted px-4 py-3 text-sm">
          {t("detail.erased", {
            date: customer.erasedAt ? formatDate(customer.erasedAt, i18n.language) : "",
          })}
        </p>
      )}

      <dl className="grid grid-cols-1 gap-4 rounded-xl border border-border/70 bg-card p-5 sm:grid-cols-3">
        {stat(t("detail.orders"), customer.ordersCount)}
        {stat(t("detail.spent"), formatMoney(customer.totalSpentAmount, customer.currency))}
        {stat(t("detail.lastOrder"), customer.lastOrderAt ? formatDate(customer.lastOrderAt, i18n.language) : "–")}
      </dl>

      {!erased && (
        <>
          <Card>
            <CardHeader>
              <CardTitle>{t("form.title")}</CardTitle>
            </CardHeader>
            <CardContent>
              <CustomerForm shopId={shopId} customer={customer} onSaved={setCustomer} />
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("consent.title")}</CardTitle>
            </CardHeader>
            <CardContent>
              <CustomerConsents shopId={shopId} customer={customer} onChanged={setCustomer} />
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("addresses.title")}</CardTitle>
            </CardHeader>
            <CardContent>
              {addresses.length === 0 ? (
                <p className="text-sm text-muted-foreground">{t("addresses.empty")}</p>
              ) : (
                <ul className="flex flex-col divide-y divide-border/70">
                  {addresses.map((a) => (
                    <li key={a.id} className="flex flex-col gap-0.5 py-3 first:pt-0 last:pb-0">
                      <span className="text-sm font-medium">{`${a.area}, ${a.district}`}</span>
                      {a.landmark && (
                        <span className="text-sm text-muted-foreground">
                          {t("addresses.landmark", { landmark: a.landmark })}
                        </span>
                      )}
                      <span className="text-sm text-muted-foreground">
                        {t("addresses.used", { count: a.useCount, date: formatDate(a.lastUsedAt, i18n.language) })}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </CardContent>
          </Card>
        </>
      )}

      <Card className="gap-0 overflow-hidden pb-0">
        <CardHeader className="pb-4">
          <CardTitle>{t("history.title")}</CardTitle>
          <CardDescription>{t("history.description")}</CardDescription>
        </CardHeader>
        {orders.length === 0 ? (
          <p className="border-t border-border/70 px-6 py-6 text-sm text-muted-foreground">{t("history.empty")}</p>
        ) : (
          <ul className="border-t border-border/70">
            {orders.map((o) => (
              <li key={o.id} className="border-b border-border/70 last:border-0">
                <Link
                  to={`/commandes/${o.id}`}
                  className="flex min-h-11 flex-wrap items-center justify-between gap-x-4 gap-y-1 px-6 py-3 hover:bg-muted/50 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-ring"
                >
                  <span className="flex flex-col gap-0.5">
                    <span className="text-sm font-semibold tabular">{t("history.order", { number: o.number })}</span>
                    <span className="text-[13px] text-muted-foreground">{formatDate(o.createdAt, i18n.language)}</span>
                  </span>
                  <span className="flex items-center gap-3">
                    <StatusBadge status={o.status} />
                    <span className="text-sm font-medium tabular">{formatMoney(o.totalAmount, o.currency)}</span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </Card>

      {!erased && (
        <Card>
          <CardHeader>
            <CardTitle>{t("owner.title")}</CardTitle>
          </CardHeader>
          <CardContent>
            <OwnerActions
              shopId={shopId}
              customer={customer}
              onErased={(result) => {
                setErasure(result)
                setState({ kind: "loading" })
                setRetry((r) => r + 1)
              }}
            />
          </CardContent>
        </Card>
      )}
    </>
  )
}
