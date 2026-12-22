import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { failureKey, type ErrorKey } from "../orders/order-errors"
import type { OrderStatus } from "../orders/orders-api"
import { useCurrentShop } from "../products/use-shop"
import { formatDay } from "../stats/format"
import { SalesChart } from "../stats/sales-chart"
import { getStats, isValidRange, type Range, type Stats } from "../stats/stats-api"
import { SHOP_WIZARD } from "./sign-up"

const PRESETS = [7, 30, 90] as const
type Choice = (typeof PRESETS)[number] | "custom"
type State = { kind: "loading" } | { kind: "error"; message: ErrorKey } | { kind: "ready"; stats: Stats }

/** Aujourd'hui dans le fuseau du navigateur : le serveur refuse un jour que la boutique n'a pas encore commencé. */
const today = () => new Date().toLocaleDateString("sv-SE")

/** Statistiques du commerçant : chiffres clés, courbe, statuts, paiements en ligne, produits les plus vendus. */
export function StatsPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.stats" })
  const shop = useCurrentShop()
  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <p className="max-w-prose text-sm text-muted-foreground">{t("intro")}</p>
      {shop.kind === "loading" && <p className="text-muted-foreground">{t("loading")}</p>}
      {shop.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("unavailable")}
        </p>
      )}
      {shop.kind === "no-shop" && (
        <Button asChild className="self-start">
          <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
        </Button>
      )}
      {shop.kind === "ready" && <Stats shopId={shop.shop.id!} />}
    </div>
  )
}

const LOADING: State = { kind: "loading" }

function Stats({ shopId }: { shopId: string }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.stats" })
  const [choice, setChoice] = useState<Choice>(30)
  const [custom, setCustom] = useState<{ from: string; to: string }>()
  const [draft, setDraft] = useState({ from: "", to: "" })
  const [attempt, setAttempt] = useState(0)
  const [result, setResult] = useState<{ key: string; state: State }>()

  const range: Range | undefined = choice === "custom" ? custom : { days: choice }
  const draftValid = isValidRange(draft.from, draft.to, today())
  const key = range && `${JSON.stringify(range)}#${attempt}`
  const state: State | undefined = key === undefined ? undefined : result?.key === key ? result.state : LOADING

  useEffect(() => {
    if (!range || !key) return
    let active = true
    getStats(shopId, range)
      .then((stats): State => ({ kind: "ready", stats }))
      .catch((error): State => ({ kind: "error", message: failureKey(error) }))
      .then((next) => active && setResult({ key, state: next }))
    return () => {
      active = false
    }
    // `range` est recalculé à chaque rendu : `key` le résume et seul lui déclenche un nouveau chargement.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [shopId, key])

  return (
    <>
      <fieldset className="flex flex-wrap items-end gap-2">
        <legend className="sr-only">{t("period.label")}</legend>
        {[...PRESETS, "custom" as const].map((option) => (
          <Button
            key={option}
            type="button"
            variant={choice === option ? "default" : "outline"}
            className="min-h-11 min-w-11"
            aria-pressed={choice === option}
            onClick={() => setChoice(option)}
          >
            {t(option === "custom" ? "period.custom" : `period.d${option}`)}
          </Button>
        ))}
      </fieldset>
      {choice === "custom" && (
        <form
          className="flex flex-wrap items-end gap-3"
          onSubmit={(event) => {
            event.preventDefault()
            if (draftValid) setCustom(draft)
          }}
        >
          {(["from", "to"] as const).map((field) => (
            <label key={field} className="flex flex-col gap-1 text-sm">
              {t(`period.${field}`)}
              <input
                type="date"
                required
                max={today()}
                value={draft[field]}
                onChange={(event) => setDraft({ ...draft, [field]: event.target.value })}
                className="min-h-11 rounded-lg border border-input bg-card px-3"
              />
            </label>
          ))}
          <Button type="submit" className="min-h-11" disabled={!draftValid}>
            {t("period.apply")}
          </Button>
          {draft.from && draft.to && !draftValid && (
            <p role="alert" className="basis-full text-sm text-danger">
              {t("period.invalid")}
            </p>
          )}
        </form>
      )}

      {state && <Announcement state={state} />}
      {state?.kind === "loading" && <StatsSkeleton label={t("loading")} />}
      {state?.kind === "error" && (
        <Card role="alert" className="items-start gap-3 px-5">
          <CardTitle>{t("unavailable")}</CardTitle>
          {state.message !== "errors.generic" && <FailureDetail message={state.message} />}
          <Button variant="outline" className="min-h-11" onClick={() => setAttempt((a) => a + 1)}>
            {t("retry")}
          </Button>
        </Card>
      )}
      {state?.kind === "ready" && <Figures stats={state.stats} />}
    </>
  )
}

function FailureDetail({ message }: { message: ErrorKey }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.orders" })
  return <p className="text-sm text-muted-foreground">{t(message)}</p>
}

/** Annonce aux lecteurs d'écran la période affichée et son résultat, à chaque changement de période. */
function Announcement({ state }: { state: State }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.stats" })
  const stats = state.kind === "ready" ? state.stats : undefined
  return (
    <p className="sr-only" role="status" aria-live="polite">
      {stats
        ? t("announce", {
            from: formatDay(stats.from, i18n.language, { dateStyle: "long" }),
            to: formatDay(stats.to, i18n.language, { dateStyle: "long" }),
            orders: stats.totals.orderCount,
            amount: formatMoney(stats.totals.revenue, stats.currency),
          })
        : state.kind === "loading"
          ? t("loading")
          : ""}
    </p>
  )
}

function StatsSkeleton({ label }: { label: string }) {
  return (
    <div className="flex flex-col gap-4" aria-busy="true" aria-label={label}>
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        {[0, 1, 2, 3].map((i) => (
          <Skeleton key={i} className="h-24 rounded-xl" />
        ))}
      </div>
      <Skeleton className="h-72 rounded-xl" />
    </div>
  )
}

function Figures({ stats }: { stats: Stats }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.stats" })
  const { totals, onlinePayments: online, currency } = stats
  const percent = (bps: number, sign = false) =>
    new Intl.NumberFormat(i18n.language, {
      style: "percent",
      maximumFractionDigits: 0,
      signDisplay: sign ? "exceptZero" : "auto",
    }).format(bps / 10_000)
  const change = (bps?: number) => (bps == null ? t("change.none") : t("change.versus", { change: percent(bps, true) }))

  return (
    <>
      <section aria-label={t("metrics.label")} className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Metric
          label={t("metrics.revenue")}
          value={formatMoney(totals.revenue, currency)}
          hint={change(stats.revenueChangeBps)}
        />
        <Metric
          label={t("metrics.orders")}
          value={String(totals.orderCount)}
          hint={change(stats.orderCountChangeBps)}
        />
        <Metric label={t("metrics.basket")} value={formatMoney(totals.averageBasket, currency)} />
        <Metric
          label={t("metrics.paidRate")}
          value={online.paidRateBps == null ? "–" : percent(online.paidRateBps)}
          hint={online.paidRateBps == null ? t("metrics.noRate") : undefined}
        />
      </section>

      <Card className="px-5 py-4">
        <SalesChart stats={stats} />
      </Card>

      <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-5 lg:grid-cols-2">
        <StatusCard stats={stats} />
        <PaymentsCard stats={stats} />
        <TopProductsCard stats={stats} />
        <LowStockCard stats={stats} />
      </div>
    </>
  )
}

function Metric({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <Card className="gap-1.5 px-5 py-4">
      <p className="text-[13px] text-muted-foreground">{label}</p>
      <p className="font-display text-[22px] font-semibold tracking-[-0.025em] whitespace-nowrap tabular md:text-[26px]">
        {value}
      </p>
      {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
    </Card>
  )
}

function Panel({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <Card className="gap-3">
      <CardHeader>
        <CardTitle>{title}</CardTitle>
      </CardHeader>
      <CardContent>{children}</CardContent>
    </Card>
  )
}

function Rows({ rows }: { rows: { key: string; label: string; value: string }[] }) {
  return (
    <dl className="flex flex-col divide-y divide-border/60 text-sm">
      {rows.map((row) => (
        <div key={row.key} className="flex items-baseline justify-between gap-3 py-2">
          <dt>{row.label}</dt>
          <dd className="font-medium tabular">{row.value}</dd>
        </div>
      ))}
    </dl>
  )
}

function StatusCard({ stats }: { stats: Stats }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice" })
  return (
    <Panel title={t("stats.statuses.title")}>
      <Rows
        rows={stats.byStatus.map((share) => ({
          key: share.status,
          label: t(`orders.status.${share.status as OrderStatus}`),
          value: String(share.count),
        }))}
      />
    </Panel>
  )
}

function PaymentsCard({ stats }: { stats: Stats }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.stats.payments" })
  const { paid, abandoned, pending, paidRateBps } = stats.onlinePayments
  if (paid + abandoned + pending === 0) {
    return (
      <Panel title={t("title")}>
        <p className="text-sm text-muted-foreground">{t("none")}</p>
      </Panel>
    )
  }
  return (
    <Panel title={t("title")}>
      <Rows
        rows={[
          { key: "paid", label: t("paid"), value: String(paid) },
          { key: "abandoned", label: t("abandoned"), value: String(abandoned) },
          { key: "pending", label: t("pending"), value: String(pending) },
        ]}
      />
      {paidRateBps != null && (
        <p className="mt-2 text-xs text-muted-foreground">
          {t("rate", {
            rate: new Intl.NumberFormat(i18n.language, { style: "percent", maximumFractionDigits: 0 }).format(
              paidRateBps / 10_000,
            ),
          })}
        </p>
      )}
    </Panel>
  )
}

function TopProductsCard({ stats }: { stats: Stats }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.stats.top" })
  return (
    <Panel title={t("title")}>
      {stats.topProducts.length === 0 ? (
        <p className="text-sm text-muted-foreground">{t("empty")}</p>
      ) : (
        <ol className="flex flex-col divide-y divide-border/60 text-sm">
          {stats.topProducts.map((product) => (
            <li key={product.id} className="flex items-baseline justify-between gap-3 py-2">
              <span className="min-w-0 truncate">{product.name}</span>
              <span className="shrink-0 text-right tabular">
                <span className="font-medium">{t("units", { count: product.quantity })}</span>
                <span className="block text-xs text-muted-foreground">
                  {formatMoney(product.revenue, stats.currency)}
                </span>
              </span>
            </li>
          ))}
        </ol>
      )}
    </Panel>
  )
}

function LowStockCard({ stats }: { stats: Stats }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.stats.lowStock" })
  const { total, items } = stats.lowStock
  return (
    <Panel title={t("title")}>
      {total === 0 ? (
        <p className="text-sm text-muted-foreground">{t("none")}</p>
      ) : (
        <>
          <p className="mb-1 text-sm font-medium">{t("count", { count: total })}</p>
          <ul className="text-sm text-muted-foreground">
            {items.map((item) => (
              <li key={item.id}>
                {item.stockQuantity === 0
                  ? t("soldOut", { name: item.name })
                  : t("left", { name: item.name, count: item.stockQuantity })}
              </li>
            ))}
          </ul>
          <Button asChild variant="ghost" className="mt-2 min-h-11 px-0">
            <Link to="/produits">{t("see")}</Link>
          </Button>
        </>
      )}
    </Panel>
  )
}
