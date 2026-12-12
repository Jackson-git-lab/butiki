import { MetricCard, PageHeader } from "@butiki/ui/components/commerce"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardAction, CardContent, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { formatMoney } from "@butiki/ui/lib/utils"
import {
  ArrowRight01Icon,
  DeliveryTruck01Icon,
  PackageAddIcon,
  PackageIcon,
  PackageOutOfStockIcon,
  PaintBoardIcon,
  PlusSignIcon,
  ShoppingBag01Icon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon, type IconSvgElement } from "@hugeicons/react"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { getDashboard, type Dashboard } from "../dashboard/dashboard-api"
import { failureKey, formatDate, type ErrorKey } from "../orders/order-errors"
import { StatusBadge } from "../orders/order-ui"
import { listOrders, type OrderSummary } from "../orders/orders-api"
import { currentShop } from "../settings/settings-api"
import { SHOP_WIZARD } from "./sign-up"

const RECENT_ORDERS = 5

type State =
  | { kind: "no-shop" }
  | { kind: "error"; message: ErrorKey }
  | { kind: "ready"; dashboard: Dashboard; orders: OrderSummary[] }

/** La boutique, ses chiffres et ses dernières commandes, en un seul chargement : « réessayer » reprend tout. */
async function load(): Promise<State> {
  const shop = await currentShop()
  if (!shop) return { kind: "no-shop" }
  const [dashboard, page] = await Promise.all([getDashboard(shop.id!), listOrders(shop.id!, "ALL", 0)])
  return { kind: "ready", dashboard, orders: page.items.slice(0, RECENT_ORDERS) }
}

/** « Bonsoir » à partir de 18 h et avant 5 h, à l'heure de la boutique (du navigateur tant qu'elle est inconnue). */
function greeting(now: Date, timeZone?: string) {
  const hour = Number(new Intl.DateTimeFormat("en-GB", { hour: "2-digit", hourCycle: "h23", timeZone }).format(now))
  return hour < 5 || hour >= 18 ? "evening" : "day"
}

/** Accueil : ventes du jour et de la semaine, commandes à traiter, alertes et raccourcis. */
export function DashboardPage() {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.dashboard" })
  const [result, setResult] = useState<{ attempt: number; state: State }>()
  const [attempt, setAttempt] = useState(0)
  const state = result?.attempt === attempt ? result.state : undefined

  useEffect(() => {
    let active = true
    load()
      .catch((error): State => ({ kind: "error", message: failureKey(error) }))
      .then((loaded) => active && setResult({ attempt, state: loaded }))
    return () => {
      active = false
    }
  }, [attempt])

  const dashboard = state?.kind === "ready" ? state.dashboard : undefined
  const now = dashboard ? new Date(dashboard.generatedAt) : new Date()

  return (
    <div className="flex flex-col gap-6">
      <PageHeader
        title={t(`hello.${greeting(now, dashboard?.timeZone)}`)}
        subtitle={dashboard && <Summary dashboard={dashboard} language={i18n.language} />}
        actions={
          state?.kind === "ready" && (
            <Button asChild>
              <Link to="/produits/nouveau">
                <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                {t("shortcuts.addProduct")}
              </Link>
            </Button>
          )
        }
      />

      {state?.kind === "no-shop" ? (
        <Button asChild className="self-start">
          <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
        </Button>
      ) : (
        <Shortcuts />
      )}

      {!state && <DashboardSkeleton label={t("loading")} />}
      {state?.kind === "error" && (
        <Card role="alert" className="items-start gap-3 px-5">
          <CardTitle>{t("unavailable")}</CardTitle>
          {/* Le message commun parle de commandes : ici, seules la connexion et le serveur se distinguent. */}
          {state.message !== "errors.generic" && <FailureDetail message={state.message} />}
          <Button variant="outline" onClick={() => setAttempt((a) => a + 1)}>
            {t("retry")}
          </Button>
        </Card>
      )}
      {state?.kind === "ready" && <Figures dashboard={state.dashboard} orders={state.orders} />}
    </div>
  )
}

function FailureDetail({ message }: { message: ErrorKey }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  return <p className="text-sm text-muted-foreground">{t(message)}</p>
}

function Summary({ dashboard, language }: { dashboard: Dashboard; language: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.dashboard" })
  const date = new Intl.DateTimeFormat(language === "en" ? "en-GB" : "fr-FR", {
    weekday: "long",
    day: "numeric",
    month: "long",
    timeZone: dashboard.timeZone,
  }).format(new Date(dashboard.generatedAt))
  return t("summary", {
    date: date.charAt(0).toUpperCase() + date.slice(1),
    orders: dashboard.toHandle.total === 0 ? t("todo.noOrder") : t("todo.orders", { count: dashboard.toHandle.total }),
    amount: formatMoney(dashboard.today.revenue, dashboard.currency),
  })
}

const SHORTCUTS = [
  { id: "addProduct", icon: PackageAddIcon, to: "/produits/nouveau" },
  { id: "orders", icon: ShoppingBag01Icon, to: "/commandes" },
  { id: "delivery", icon: DeliveryTruck01Icon, to: "/livraison" },
  { id: "appearance", icon: PaintBoardIcon, to: "/apparence" },
] as const

function Shortcuts() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.dashboard" })
  return (
    <nav
      aria-label={t("shortcuts.label")}
      className="-mx-4 overflow-x-auto px-4 [scrollbar-width:none] md:mx-0 md:px-0 [&::-webkit-scrollbar]:hidden"
    >
      <ul className="flex gap-3 md:grid md:grid-cols-4">
        {SHORTCUTS.map((shortcut) => (
          <li key={shortcut.id} className="w-40 shrink-0 md:w-auto">
            <Link
              to={shortcut.to}
              className="group flex h-full flex-col gap-3 rounded-2xl bg-card p-4 shadow-card transition-[box-shadow,transform] duration-200 ease-[var(--ease-apple)] hover:shadow-pop focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none active:scale-[0.98]"
            >
              <span className="grid size-10 place-items-center rounded-xl bg-primary/10 text-primary-ink transition-transform duration-300 ease-[var(--ease-apple)] group-hover:scale-105">
                <HugeiconsIcon icon={shortcut.icon} strokeWidth={1.8} className="size-5" />
              </span>
              <span className="text-sm font-medium">{t(`shortcuts.${shortcut.id}`)}</span>
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  )
}

const METRICS = "grid grid-cols-2 gap-3 lg:grid-cols-4"
const COLUMNS = "grid grid-cols-[minmax(0,1fr)] items-start gap-5 lg:grid-cols-[minmax(0,1fr)_320px]"

function DashboardSkeleton({ label }: { label: string }) {
  return (
    <div className="flex flex-col gap-6" role="status" aria-busy="true" aria-label={label}>
      <div className={METRICS}>
        {[0, 1, 2, 3].map((i) => (
          <Skeleton key={i} className="h-24 rounded-xl" />
        ))}
      </div>
      <div className={COLUMNS}>
        <Skeleton className="h-80 rounded-xl" />
        <Skeleton className="h-40 rounded-xl" />
      </div>
    </div>
  )
}

function Figures({ dashboard, orders }: { dashboard: Dashboard; orders: OrderSummary[] }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.dashboard" })
  const { today, week, currency } = dashboard
  return (
    <>
      <section aria-label={t("metrics.label")} className={METRICS}>
        <MetricCard label={t("metrics.salesToday")} value={formatMoney(today.revenue, currency)} />
        <MetricCard label={t("metrics.ordersToday")} value={String(today.orderCount)} />
        <MetricCard
          label={t("metrics.salesWeek")}
          value={formatMoney(week.revenue, currency)}
          hint={t("metrics.sinceMonday")}
        />
        <MetricCard label={t("metrics.ordersWeek")} value={String(week.orderCount)} hint={t("metrics.sinceMonday")} />
      </section>
      <div className={COLUMNS}>
        <RecentOrders orders={orders} />
        <ToHandle dashboard={dashboard} />
      </div>
    </>
  )
}

function RecentOrders({ orders }: { orders: OrderSummary[] }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice" })
  return (
    <Card className="gap-0 overflow-hidden pb-0">
      <CardHeader className="pb-3">
        <CardTitle>{t("dashboard.recent.title")}</CardTitle>
        <CardAction>
          <Button variant="ghost" size="sm" asChild>
            <Link to="/commandes">
              {t("dashboard.recent.all")}
              <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} />
            </Link>
          </Button>
        </CardAction>
      </CardHeader>
      {orders.length === 0 ? (
        <p className="border-t border-border/70 px-5 py-6 text-sm text-muted-foreground">
          {t("orders.empty.description")}
        </p>
      ) : (
        <ul className="border-t border-border/70" aria-label={t("dashboard.recent.title")}>
          {orders.map((o) => (
            <li key={o.id} className="border-b border-border/70 last:border-0">
              <Link
                to={`/commandes/${o.id}`}
                className="flex items-center gap-3 px-5 py-3 transition-colors hover:bg-muted/50 focus-visible:bg-muted/60 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none focus-visible:ring-inset"
              >
                <span className="min-w-0 flex-1">
                  <span className="block text-sm font-medium tabular">{t("orders.order", { number: o.number })}</span>
                  <span className="block truncate text-xs text-muted-foreground">
                    {o.customerName ?? o.customerPhone} · {formatDate(o.createdAt, i18n.language)}
                  </span>
                </span>
                <span className="hidden sm:block">
                  <StatusBadge status={o.status} />
                </span>
                <span className="text-sm font-medium tabular">{formatMoney(o.totalAmount, o.currency)}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

/** Ce qui attend le commerçant : les commandes, puis les alertes. */
function ToHandle({ dashboard }: { dashboard: Dashboard }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.dashboard.todo" })
  const { toHandle, lowStock } = dashboard
  return (
    <Card className="gap-3">
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
      </CardHeader>
      <CardContent className="flex flex-col px-3">
        <TodoRow
          icon={PackageIcon}
          tone="text-primary-ink"
          label={toHandle.total === 0 ? t("noOrder") : t("orders", { count: toHandle.total })}
          to="/commandes?vue=TO_HANDLE"
        />
        {lowStock.total > 0 && (
          <TodoRow
            icon={PackageOutOfStockIcon}
            tone="text-warning"
            label={t("lowStock", { count: lowStock.total })}
            detail={lowStock.items
              .map(({ name, stockQuantity }) =>
                stockQuantity === 0 ? t("soldOut", { name }) : t("left", { name, count: stockQuantity }),
              )
              .join(", ")}
            to="/produits"
          />
        )}
      </CardContent>
    </Card>
  )
}

function TodoRow({
  icon,
  tone,
  label,
  detail,
  to,
}: {
  icon: IconSvgElement
  tone: string
  label: string
  detail?: string
  to: string
}) {
  return (
    <Link
      to={to}
      className="flex items-center gap-3 rounded-lg px-2 py-2.5 transition-colors hover:bg-foreground/[0.035] focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
    >
      <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-muted">
        <HugeiconsIcon icon={icon} strokeWidth={1.9} className={`size-4.5 ${tone}`} />
      </span>
      <span className="min-w-0 flex-1">
        <span className="block text-sm font-medium tabular">{label}</span>
        {detail && <span className="block truncate text-xs text-muted-foreground">{detail}</span>}
      </span>
      <HugeiconsIcon icon={ArrowRight01Icon} strokeWidth={2} className="size-4 shrink-0 text-muted-foreground" />
    </Link>
  )
}
