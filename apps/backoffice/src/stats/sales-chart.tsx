import { formatMoney } from "@butiki/ui/lib/utils"
import { useId } from "react"
import { useTranslation } from "react-i18next"
import { formatDay } from "./format"
import type { Stats } from "./stats-api"

const WIDTH = 640
const HEIGHT = 200
const BASELINE = HEIGHT - 4

/**
 * Chiffre d'affaires par jour, semaine ou mois : barres en SVG, sans bibliothèque. Le graphique est décrit par un
 * texte (résumé et maximum) et doublé d'un tableau, pour qui ne peut pas le voir.
 */
export function SalesChart({ stats }: { stats: Stats }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.stats.chart" })
  const tableId = useId()
  const { series, currency } = stats
  const granularity = stats.granularity as "DAY" | "WEEK" | "MONTH"
  const max = Math.max(...series.map((p) => p.revenue), 0)
  const slot = WIDTH / series.length
  const bar = Math.max(Math.min(slot * 0.7, 40), 2)
  const date = (day: string) => formatDay(day, i18n.language, { day: "numeric", month: "short" })
  const description = t("alt", {
    unit: t(granularity).toLowerCase(),
    orders: stats.totals.orderCount,
    amount: formatMoney(stats.totals.revenue, currency),
    max: formatMoney(max, currency),
  })

  return (
    <figure className="flex flex-col gap-3">
      <figcaption className="flex flex-wrap items-baseline justify-between gap-2">
        <span className="font-medium">{t("title")}</span>
        <span className="text-sm text-muted-foreground">{t(granularity)}</span>
      </figcaption>
      {stats.totals.orderCount === 0 ? (
        <p className="rounded-xl bg-muted/60 px-4 py-8 text-center text-sm text-muted-foreground">{t("empty")}</p>
      ) : (
        <>
          <svg
            role="img"
            aria-label={description}
            viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
            className="h-48 w-full text-primary-ink"
            preserveAspectRatio="none"
          >
            <line x1="0" x2={WIDTH} y1={BASELINE} y2={BASELINE} stroke="currentColor" strokeOpacity="0.35" />
            {series.map((point, i) => {
              const height = max === 0 ? 0 : Math.max((point.revenue / max) * (BASELINE - 8), point.revenue > 0 ? 2 : 0)
              return (
                <rect
                  key={point.start}
                  x={i * slot + (slot - bar) / 2}
                  y={BASELINE - height}
                  width={bar}
                  height={height}
                  rx="2"
                  fill="currentColor"
                />
              )
            })}
          </svg>
          <div className="flex justify-between text-xs text-muted-foreground tabular" aria-hidden="true">
            <span>{date(series[0]!.start)}</span>
            <span>{formatMoney(max, currency)}</span>
            <span>{date(series[series.length - 1]!.start)}</span>
          </div>
        </>
      )}
      <details>
        <summary className="inline-flex min-h-11 cursor-pointer items-center text-sm text-primary-ink underline-offset-4 hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none">
          {t("table")}
        </summary>
        <div className="max-h-72 overflow-auto">
          <table id={tableId} className="w-full text-sm tabular">
            <caption className="sr-only">{t("title")}</caption>
            <thead>
              <tr className="text-left text-muted-foreground">
                <th scope="col" className="py-1.5 font-normal">
                  {t("date")}
                </th>
                <th scope="col" className="py-1.5 text-right font-normal">
                  {t("orders")}
                </th>
                <th scope="col" className="py-1.5 text-right font-normal">
                  {t("revenue")}
                </th>
              </tr>
            </thead>
            <tbody>
              {series.map((point) => (
                <tr key={point.start} className="border-t border-border/60">
                  <th scope="row" className="py-1.5 text-left font-normal">
                    {formatDay(point.start, i18n.language, { dateStyle: "medium" })}
                  </th>
                  <td className="py-1.5 text-right">{point.orderCount}</td>
                  <td className="py-1.5 text-right">{formatMoney(point.revenue, currency)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  )
}
