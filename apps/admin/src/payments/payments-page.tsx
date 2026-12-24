import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { Empty, EmptyHeader, EmptyTitle } from "@butiki/ui/components/ui/empty"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@butiki/ui/components/ui/tabs"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useQuery } from "@tanstack/react-query"
import { useEffect, useRef, type ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { Link, useSearchParams } from "react-router"
import {
  getSummary,
  getTransaction,
  listPayouts,
  listPlatformPayouts,
  listRefunds,
  listTransactions,
  PaymentsError,
  type Page,
  type Payout,
  type PlatformPayout,
  type Refund,
  type Transaction,
  type TransactionDetail,
} from "./payments-api"

const PAGE_SIZE = 20
const VIEWS = ["transactions", "payouts", "refunds", "platformPayouts"] as const
type View = (typeof VIEWS)[number]

/** Filtres de chaque onglet : une liste de valeurs donne un menu, sinon un champ libre. */
const STATUS = {
  transactions: [
    "CREATED",
    "REQUESTED",
    "SUCCEEDED",
    "FAILED",
    "EXPIRED",
    "REQUEST_FAILED",
    "AMOUNT_MISMATCH",
    "ABANDONED",
  ],
  payouts: ["PENDING", "SUBMITTING", "SUBMITTED", "UNKNOWN", "PAID_OUT", "BLOCKED", "HOLD", "CANCELLED"],
  refunds: ["PENDING", "SUBMITTING", "SUBMITTED", "UNKNOWN", "COMPLETED", "BLOCKED", "DECLARED"],
  platformPayouts: ["PENDING", "SUBMITTING", "SUBMITTED", "UNKNOWN", "PAID_OUT", "BLOCKED"],
}
const PAYOUT_REASONS = [
  "ACCOUNT_NOT_READY",
  "COMPLIANCE_REQUIRED",
  "INSUFFICIENT_BALANCE",
  "TRANSFER_REFUSED",
  "FAILED_TOO_OFTEN",
  "REVIEW_REQUIRED",
]
const REFUND_REASONS = [
  "PAYER_NUMBER_UNAVAILABLE",
  "PAYOUT_ALREADY_SENT",
  "ACCOUNT_NOT_READY",
  "INSUFFICIENT_BALANCE",
  "TRANSFER_REFUSED",
  "FAILED_TOO_OFTEN",
  "REVIEW_REQUIRED",
]
type Reason = NonNullable<Payout["blockedReason"] | Refund["blockedReason"]>
type Filter = {
  name: "shopId" | "orderNumber" | "status" | "purpose" | "from" | "to" | "blockedReason" | "country"
  type?: "date"
  options?: string[]
  labels?: "status" | "purpose" | "reason"
  pattern?: string
}
const SHOP: Filter = { name: "shopId", pattern: "[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}" }
const FILTERS: Record<View, Filter[]> = {
  transactions: [
    SHOP,
    { name: "orderNumber" },
    { name: "status", options: STATUS.transactions, labels: "status" },
    { name: "purpose", options: ["ORDER", "SUBSCRIPTION"], labels: "purpose" },
    { name: "from", type: "date" },
    { name: "to", type: "date" },
  ],
  payouts: [
    SHOP,
    { name: "status", options: STATUS.payouts, labels: "status" },
    { name: "blockedReason", options: PAYOUT_REASONS, labels: "reason" },
  ],
  refunds: [
    SHOP,
    { name: "status", options: STATUS.refunds, labels: "status" },
    { name: "blockedReason", options: REFUND_REASONS, labels: "reason" },
  ],
  platformPayouts: [
    { name: "country", pattern: "[A-Za-z]{2}" },
    { name: "status", options: STATUS.platformPayouts, labels: "status" },
  ],
}
const CONTROL =
  "min-h-11 min-w-0 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

function useFormat() {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.payments" })
  return {
    t,
    date: (value: string) => new Date(value).toLocaleString(i18n.language),
    failure: (error: unknown) => {
      const status = error instanceof PaymentsError ? error.status : 0
      if (status === 400) return t("errors.invalidFilter")
      if (status === 403) return t("errors.forbidden")
      if (status === 404) return t("errors.notFound")
      return t("errors.generic")
    },
  }
}

function Failure({ error }: { error: unknown }) {
  const { failure } = useFormat()
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{failure(error)}</AlertDescription>
    </Alert>
  )
}

/** Paiements vus par l'équipe, en lecture seule. L'onglet, les filtres, la page et le détail sont dans l'adresse. */
export function PaymentsPage() {
  const { t } = useFormat()
  const [params, setParams] = useSearchParams()
  const view = VIEWS.find((v) => v === params.get("view")) ?? "transactions"
  const [shopId, paymentId] = (params.get("payment") ?? "").split(":")

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <Pending />
      <Tabs value={view} onValueChange={(next) => setParams({ view: next })} className="min-w-0 gap-4">
        <TabsList aria-label={t("views.label")} className="h-auto! max-w-full flex-wrap justify-start">
          {VIEWS.map((v) => (
            <TabsTrigger key={v} value={v} className="min-h-11">
              {t(`views.${v}`)}
            </TabsTrigger>
          ))}
        </TabsList>
        <TabsContent value={view} className="flex min-w-0 flex-col gap-4">
          <Filters key={params.toString()} view={view} />
          <List view={view} />
        </TabsContent>
      </Tabs>
      {shopId && paymentId && <Detail key={paymentId} shopId={shopId} id={paymentId} />}
    </div>
  )
}

/** Ce qui attend l'équipe : chaque ligne mène à la liste filtrée quand l'API sait la filtrer. */
function Pending() {
  const { t, date } = useFormat()
  const summary = useQuery({ queryKey: ["admin", "payments", "summary"], queryFn: getSummary })
  if (summary.isError) return <Failure error={summary.error} />
  if (!summary.data) return <p role="status">{t("loading")}</p>
  const { data } = summary

  const lines: { label: string; count: number; to?: string }[] = []
  for (const view of ["payouts", "refunds", "platformPayouts"] as const) {
    for (const [reason, count] of Object.entries(data[view].blocked)) {
      const filter = view === "platformPayouts" ? "" : `&blockedReason=${reason}`
      lines.push({
        label: t("pending.blocked", { kind: t(`views.${view}`), reason: t(`reason.${reason as Reason}`) }),
        count,
        to: `?view=${view}&status=BLOCKED${filter}`,
      })
    }
    lines.push({ label: t("pending.stuck", { kind: t(`views.${view}`) }), count: data[view].stuck })
  }
  lines.push({ label: t("pending.mismatches"), count: data.amountMismatches, to: "?status=AMOUNT_MISMATCH" })
  lines.push({ label: t("pending.orphans"), count: data.orphanPayments })
  lines.push({ label: t("pending.statementGaps"), count: data.statementGaps })
  const waiting = lines.filter((line) => line.count > 0)

  return (
    <section aria-labelledby="payments-pending" className="flex min-w-0 flex-col gap-2 rounded-xl border p-4">
      <h2 id="payments-pending" className="text-xl font-semibold">
        {t("pending.title")}
      </h2>
      {waiting.length === 0 ? (
        <p className="text-sm">{t("pending.none")}</p>
      ) : (
        <ul className="flex flex-col text-sm">
          {waiting.map((line) => (
            <li key={line.label} className="flex min-h-11 items-center gap-3">
              <strong className="min-w-8 tabular-nums">{line.count}</strong>
              {line.to ? (
                <Link to={line.to} className="inline-flex min-h-11 items-center underline underline-offset-4">
                  {line.label}
                </Link>
              ) : (
                line.label
              )}
            </li>
          ))}
        </ul>
      )}
      <p className="text-xs text-muted-foreground">
        {data.lastReconciliationAt
          ? t("pending.reconciled", { date: date(data.lastReconciliationAt) })
          : t("pending.notReconciled")}
      </p>
    </section>
  )
}

function Filters({ view }: { view: View }) {
  const { t } = useFormat()
  const [params, setParams] = useSearchParams()
  return (
    <form
      className="flex min-w-0 flex-wrap items-end gap-4"
      onSubmit={(e) => {
        e.preventDefault()
        const form = new FormData(e.currentTarget)
        const next = new URLSearchParams({ view })
        for (const { name } of FILTERS[view]) {
          const value = String(form.get(name) ?? "").trim()
          if (value) next.set(name, name === "country" ? value.toUpperCase() : value)
        }
        setParams(next)
      }}
    >
      {FILTERS[view].map(({ name, type, options, labels, pattern }) => (
        <label key={name} className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t(`filters.${name}`)}
          {options ? (
            <select name={name} className={CONTROL} defaultValue={params.get(name) ?? ""}>
              <option value="">{t("filters.all")}</option>
              {options.map((option) => (
                <option key={option} value={option}>
                  {t(`${labels!}.${option}` as "status.CREATED")}
                </option>
              ))}
            </select>
          ) : (
            <input
              name={name}
              type={type ?? "text"}
              pattern={pattern}
              className={CONTROL}
              defaultValue={params.get(name) ?? ""}
            />
          )}
        </label>
      ))}
      <Button type="submit" variant="outline" className="min-h-11">
        {t("filters.submit")}
      </Button>
    </form>
  )
}

/** Jour suivant à minuit UTC : la borne `to` de l'API est exclue, le jour choisi doit rester compris. */
function dayAfter(day: string) {
  const date = new Date(`${day}T00:00:00Z`)
  date.setUTCDate(date.getUTCDate() + 1)
  return date.toISOString()
}

type Row = Transaction | Payout | Refund | PlatformPayout

function fetchPage(view: View, params: URLSearchParams, offset: number): Promise<Page<Row>> {
  const query: Record<string, string> = {}
  for (const { name } of FILTERS[view]) {
    const value = params.get(name)
    if (value) query[name] = value
  }
  if (query.from) query.from = `${query.from}T00:00:00Z`
  if (query.to) query.to = dayAfter(query.to)
  const list = {
    transactions: listTransactions,
    payouts: listPayouts,
    refunds: listRefunds,
    platformPayouts: listPlatformPayouts,
  }[view]
  return list({ ...query, limit: PAGE_SIZE, offset })
}

function List({ view }: { view: View }) {
  const { t, date } = useFormat()
  const [params, setParams] = useSearchParams()
  const offset = Math.max(0, Number(params.get("offset")) || 0)
  const filters = FILTERS[view].map(({ name }) => params.get(name))
  const page = useQuery({
    queryKey: ["admin", "payments", view, filters, offset],
    queryFn: () => fetchPage(view, params, offset),
  })

  const goTo = (next: number) => {
    const updated = new URLSearchParams(params)
    updated.set("offset", String(next))
    setParams(updated)
  }
  const open = (shopId: string, paymentId: string) => {
    const updated = new URLSearchParams(params)
    updated.set("payment", `${shopId}:${paymentId}`)
    setParams(updated)
  }

  if (page.isError) return <Failure error={page.error} />
  if (!page.data) return <p role="status">{t("loading")}</p>
  const { items, hasMore } = page.data

  return (
    <>
      {items.length === 0 ? (
        <Empty className="border">
          <EmptyHeader>
            <EmptyTitle>{t("empty")}</EmptyTitle>
          </EmptyHeader>
        </Empty>
      ) : (
        <div className="min-w-0 overflow-x-auto">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t(view === "platformPayouts" ? "columns.country" : "columns.order")}</TableHead>
                <TableHead>{t("columns.amount")}</TableHead>
                <TableHead>{t("columns.status")}</TableHead>
                <TableHead>{t("columns.created")}</TableHead>
                {view !== "platformPayouts" && (
                  <TableHead>
                    <span className="sr-only">{t("columns.actions")}</span>
                  </TableHead>
                )}
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((row) => (
                <TableRow key={row.id}>
                  <TableCell className="max-w-64 break-words whitespace-normal">
                    {"country" in row ? (
                      <>
                        <span className="font-medium">{row.country}</span>
                        <span className="block text-xs text-muted-foreground">
                          {row.businessDay} · {row.chunk}
                        </span>
                        {row.reference && <code className="block text-xs break-all select-all">{row.reference}</code>}
                      </>
                    ) : (
                      <>
                        <span className="font-medium">{row.orderNumber}</span>
                        <span className="block text-xs text-muted-foreground">{row.shopName ?? row.shopId}</span>
                      </>
                    )}
                  </TableCell>
                  <TableCell>
                    {formatMoney("grossAmount" in row ? row.grossAmount : row.amount, row.currency)}
                  </TableCell>
                  <TableCell>
                    {t(`status.${row.status}`)}
                    {"blockedReason" in row && row.blockedReason && (
                      <span className="block text-xs text-muted-foreground">{t(`reason.${row.blockedReason}`)}</span>
                    )}
                  </TableCell>
                  <TableCell>{date(row.createdAt)}</TableCell>
                  {!("country" in row) && (
                    <TableCell>
                      <Button
                        variant="outline"
                        className="min-h-11 min-w-11"
                        aria-label={t("openPayment", { order: row.orderNumber })}
                        onClick={() => open(row.shopId, "paymentId" in row ? row.paymentId : row.id)}
                      >
                        {t("open")}
                      </Button>
                    </TableCell>
                  )}
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>
      )}
      {(offset > 0 || hasMore) && (
        <nav aria-label={t("pagination.label")} className="flex flex-wrap items-center gap-3">
          <Button
            variant="outline"
            className="min-h-11"
            disabled={offset === 0}
            onClick={() => goTo(Math.max(0, offset - PAGE_SIZE))}
          >
            {t("pagination.previous")}
          </Button>
          <Button variant="outline" className="min-h-11" disabled={!hasMore} onClick={() => goTo(offset + PAGE_SIZE)}>
            {t("pagination.next")}
          </Button>
        </nav>
      )}
    </>
  )
}

/** Paires libellé et valeur ; les valeurs absentes sont omises. */
function Facts({ facts }: { facts: [string, ReactNode][] }) {
  return (
    <dl className="grid min-w-0 grid-cols-[minmax(0,auto)_minmax(0,1fr)] gap-x-4 gap-y-1 text-sm">
      {facts
        .filter(([, value]) => value !== null && value !== undefined)
        .map(([label, value]) => (
          <div key={label} className="contents">
            <dt className="break-words text-muted-foreground">{label}</dt>
            <dd className="min-w-0 break-all">{value}</dd>
          </div>
        ))}
    </dl>
  )
}

const reference = (value: string | null | undefined) => value && <code className="select-all">{value}</code>

function Detail({ shopId, id }: { shopId: string; id: string }) {
  const { t } = useFormat()
  const [params, setParams] = useSearchParams()
  const heading = useRef<HTMLHeadingElement>(null)
  const detail = useQuery({
    queryKey: ["admin", "payment", shopId, id],
    queryFn: () => getTransaction(shopId, id),
  })
  const loaded = Boolean(detail.data)
  useEffect(() => heading.current?.focus(), [loaded])

  if (detail.isError) return <Failure error={detail.error} />
  if (!detail.data) return <p role="status">{t("loading")}</p>
  const close = () => {
    const updated = new URLSearchParams(params)
    updated.delete("payment")
    setParams(updated)
  }

  return (
    <section aria-labelledby="payment-detail" className="flex min-w-0 flex-col gap-4 break-words rounded-xl border p-4">
      <div className="flex min-w-0 flex-wrap items-center justify-between gap-3">
        <h2 ref={heading} tabIndex={-1} id="payment-detail" className="min-w-0 text-xl font-semibold">
          {t("detail.title", { order: detail.data.payment.transaction.orderNumber })}
        </h2>
        <Button variant="outline" className="min-h-11" onClick={close}>
          {t("detail.close")}
        </Button>
      </div>
      <DetailBody detail={detail.data} />
    </section>
  )
}

function DetailBody({ detail }: { detail: TransactionDetail }) {
  const { t, date } = useFormat()
  const { payment, journal, payout, refund } = detail
  const tx = payment.transaction
  const money = (amount: number | null | undefined) =>
    amount === null || amount === undefined ? null : formatMoney(amount, tx.currency)

  return (
    <>
      <Facts
        facts={[
          [t("detail.shop"), tx.shopName ?? tx.shopId],
          [t("filters.purpose"), t(`purpose.${tx.purpose}`)],
          [t("columns.status"), t(`status.${tx.status}`)],
          [t("columns.created"), date(tx.createdAt)],
          [t("detail.attempt"), tx.attempt],
          [t("columns.amount"), money(tx.grossAmount)],
          [t("detail.merchantAmount"), money(tx.merchantAmount)],
          [t("detail.fee"), money(payment.feeAmount)],
          [t("detail.providerFee"), money(payment.providerFeeAmount)],
          [t("detail.paidAmount"), money(tx.paidAmount)],
          [t("detail.payer"), payment.payerNumberMasked],
          [t("filters.country"), payment.platformCountry],
          [t("detail.failure"), payment.failureReason],
          [t("detail.late"), payment.late ? t("yes") : null],
          [t("detail.reference"), reference(tx.reference)],
          [t("detail.providerRequest"), reference(payment.providerRequestId)],
          [t("detail.providerTransaction"), reference(payment.providerTransactionId)],
        ]}
      />

      <h3 className="font-semibold">{t("detail.payout")}</h3>
      {payout ? (
        <>
          <Facts
            facts={[
              [t("columns.amount"), money(payout.payout.amount)],
              [t("columns.status"), t(`status.${payout.payout.status}`)],
              [t("filters.blockedReason"), payout.payout.blockedReason && t(`reason.${payout.payout.blockedReason}`)],
              [t("detail.paidAt"), payout.payout.paidAt && date(payout.payout.paidAt)],
            ]}
          />
          <ul aria-label={t("detail.attempts")} className="flex flex-col gap-2 text-sm">
            {payout.attempts.map((attempt) => (
              <li key={attempt.number} className="min-w-0 break-all rounded-lg bg-secondary p-3">
                <strong>
                  {t("detail.attemptLine", { number: attempt.number, status: t(`attemptStatus.${attempt.status}`) })}
                </strong>{" "}
                · {date(attempt.createdAt)}
                <br />
                {reference(attempt.reference)} {reference(attempt.providerTransferId)} {attempt.errorCode}
                {!attempt.maybeSent && <span className="block">{t("detail.notSent")}</span>}
              </li>
            ))}
          </ul>
        </>
      ) : (
        <p className="text-sm">{t("detail.noPayout")}</p>
      )}

      <h3 className="font-semibold">{t("detail.refund")}</h3>
      {refund ? (
        <Facts
          facts={[
            [t("columns.amount"), money(refund.amount)],
            [t("columns.status"), t(`status.${refund.status}`)],
            [t("filters.blockedReason"), refund.blockedReason && t(`reason.${refund.blockedReason}`)],
            [t("detail.cause"), t(`cause.${refund.cause}`)],
            [t("detail.mode"), t(`mode.${refund.mode}`)],
            [t("detail.declaredOn"), refund.declaredOn],
            [t("detail.completedAt"), refund.completedAt && date(refund.completedAt)],
            [t("detail.reference"), reference(refund.reference)],
            [t("detail.providerTransfer"), reference(refund.providerTransferId)],
          ]}
        />
      ) : (
        <p className="text-sm">{t("detail.noRefund")}</p>
      )}

      <h3 className="font-semibold">{t("detail.journal")}</h3>
      {journal.length === 0 ? (
        <p className="text-sm">{t("detail.noJournal")}</p>
      ) : (
        <ol className="flex flex-col gap-2 text-sm">
          {journal.map((entry, index) => (
            <li key={index} className="min-w-0 break-all rounded-lg bg-secondary p-3">
              <strong>{entry.type}</strong> · {date(entry.at)}
              <span className="block text-muted-foreground">
                {Object.entries(entry.detail)
                  .map(([key, value]) => `${key}: ${String(value)}`)
                  .join(" · ")}
              </span>
            </li>
          ))}
        </ol>
      )}
    </>
  )
}
