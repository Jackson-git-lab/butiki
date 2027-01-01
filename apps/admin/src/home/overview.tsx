import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useQuery } from "@tanstack/react-query"
import type { ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { getSummary, type Summary } from "../payments/payments-api"
import { getOverview, type Overview as Figures } from "./overview-api"

/** Transferts bloqués, toutes causes, ou envoyés sans résultat depuis trop longtemps. */
const transfers = (summary: Summary) =>
  [summary.payouts, summary.refunds, summary.platformPayouts].reduce(
    (total, part) => total + part.stuck + Object.values(part.blocked).reduce((sum, count) => sum + count, 0),
    0,
  )

/**
 * Tableau de bord : Commerce pour les boutiques, les commandes et les abonnements, Paiements pour ce qui attend
 * l'équipe. Un service en panne est signalé : ses chiffres manquent, ils ne valent pas zéro.
 */
export function Overview() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.overview" })
  const commerce = useQuery({ queryKey: ["overview", "commerce"], queryFn: getOverview })
  const payments = useQuery({ queryKey: ["overview", "payments"], queryFn: getSummary })

  return (
    <div className="flex min-w-0 flex-col gap-6">
      {(commerce.isPending || payments.isPending) && <p role="status">{t("loading")}</p>}
      {commerce.isError && <Unavailable message={t("commerceDown")} />}
      {payments.isError && <Unavailable message={t("paymentsDown")} />}
      <Section id="overview-todo" title={t("todo.title")}>
        <ul className="grid min-w-0 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {commerce.data && (
            <>
              <Todo to="/verifications" label={t("todo.verifications")} count={commerce.data.verificationsToReview} />
              <Todo to="/moderation" label={t("todo.reports")} count={commerce.data.openReports} />
            </>
          )}
          {payments.data && (
            <>
              <Todo to="/signaux" label={t("todo.riskCases")} count={payments.data.openRiskCases} />
              <Todo to="/paiements" label={t("todo.transfers")} count={transfers(payments.data)} />
              <Todo to="/paiements" label={t("todo.mismatches")} count={payments.data.amountMismatches} />
              <Todo to="/paiements" label={t("todo.orphans")} count={payments.data.orphanPayments} />
              <Todo to="/paiements" label={t("todo.gaps")} count={payments.data.statementGaps} />
            </>
          )}
        </ul>
      </Section>
      {commerce.data && <CommerceFigures figures={commerce.data} />}
    </div>
  )
}

function Unavailable({ message }: { message: string }) {
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{message}</AlertDescription>
    </Alert>
  )
}

function Section({ id, title, children }: { id: string; title: string; children: ReactNode }) {
  return (
    <section aria-labelledby={id} className="flex min-w-0 flex-col gap-3">
      <h2 id={id} className="text-xl font-semibold">
        {title}
      </h2>
      {children}
    </section>
  )
}

function Todo({ to, label, count }: { to: string; label: string; count: number }) {
  const { i18n } = useTranslation()
  return (
    <li className="min-w-0">
      <Link to={to} className="flex min-h-11 items-center justify-between gap-3 rounded-xl border p-4">
        <span className="text-sm">{label}</span>
        <span className="text-2xl font-semibold">{count.toLocaleString(i18n.language)}</span>
      </Link>
    </li>
  )
}

function CommerceFigures({ figures }: { figures: Figures }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.overview" })
  const countries = new Intl.DisplayNames([i18n.language], { type: "region" })
  const number = (value: number) => value.toLocaleString(i18n.language)
  const at = new Date(figures.generatedAt).toLocaleTimeString(i18n.language, { timeStyle: "short" })

  return (
    <>
      <p className="text-xs text-muted-foreground">{t("generatedAt", { time: at })}</p>
      <Section id="overview-orders" title={t("orders.title")}>
        {figures.orders.length === 0 ? (
          <p className="text-sm">{t("orders.none")}</p>
        ) : (
          <div className="min-w-0 overflow-x-auto">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t("orders.currency")}</TableHead>
                  <TableHead>{t("orders.placed")}</TableHead>
                  <TableHead>{t("orders.paid")}</TableHead>
                  <TableHead>{t("orders.volume")}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {figures.orders.map((line) => (
                  <TableRow key={line.currency}>
                    <TableCell>{line.currency}</TableCell>
                    <TableCell>{number(line.orders)}</TableCell>
                    <TableCell>{number(line.paidOrders)}</TableCell>
                    <TableCell>{formatMoney(line.volume, line.currency)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        )}
      </Section>
      <Section id="overview-shops" title={t("shops.title")}>
        {figures.shops.length === 0 ? (
          <p className="text-sm">{t("shops.none")}</p>
        ) : (
          <div className="min-w-0 overflow-x-auto">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t("shops.country")}</TableHead>
                  <TableHead>{t("shops.status")}</TableHead>
                  <TableHead>{t("shops.count")}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {figures.shops.map((line) => (
                  <TableRow key={`${line.country}-${line.status}`}>
                    <TableCell>{countries.of(line.country) ?? line.country}</TableCell>
                    <TableCell>{t(`publication.${line.status}`, { defaultValue: line.status })}</TableCell>
                    <TableCell>{number(line.count)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        )}
      </Section>
      <Section id="overview-subscriptions" title={t("subscriptions.title")}>
        {figures.subscriptions.length === 0 ? (
          <p className="text-sm">{t("subscriptions.none")}</p>
        ) : (
          <dl className="grid w-fit grid-cols-[auto_auto] gap-x-6 gap-y-1 text-sm">
            {figures.subscriptions.map((line) => (
              <div key={line.status} className="contents">
                <dt className="text-muted-foreground">
                  {t(`subscriptions.${line.status}`, { defaultValue: line.status })}
                </dt>
                <dd>{number(line.count)}</dd>
              </div>
            ))}
          </dl>
        )}
      </Section>
    </>
  )
}
