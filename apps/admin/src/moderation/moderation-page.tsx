import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { Textarea } from "@butiki/ui/components/ui/textarea"
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"
import { useId, useState } from "react"
import { useTranslation } from "react-i18next"
import { useIsAdmin } from "../auth/role"
import { useStepUp } from "../auth/use-step-up"
import {
  decide,
  erase,
  listReports,
  ModerationError,
  PAGE_SIZE,
  restore,
  type Decision,
  type Report,
  type ReportStatus,
} from "./moderation-api"

const STATUSES: ReportStatus[] = ["OPEN", "UPHELD", "DISMISSED"]
const CONTROL =
  "min-h-11 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

function useFailure() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.moderation.errors" })
  return (error: unknown) => {
    if (!(error instanceof ModerationError)) return t("generic")
    if (error.code === "auth.reauthentication-required") return t("reauthenticate")
    if (error.status === 403) return t("forbidden")
    if (error.code === "report.already-decided") return t("alreadyDecided")
    if (error.code === "report.decision-invalid") return t("invalid")
    if (error.code === "product.not-removed") return t("notRemoved")
    return t("generic")
  }
}

function useTarget() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.moderation" })
  return (report: Report) => (report.productId ? (report.productName ?? report.productId) : t("wholeShop"))
}

/** File des signalements : liste par statut, puis détail avec décision, rétablissement et effacement. */
export function ModerationPage() {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.moderation" })
  const failure = useFailure()
  const target = useTarget()
  const [status, setStatus] = useState<ReportStatus>("OPEN")
  const [offset, setOffset] = useState(0)
  const [selected, setSelected] = useState<Report | null>(null)
  const reports = useQuery({
    queryKey: ["moderation", status, offset],
    queryFn: () => listReports(status, offset),
  })
  const items = reports.data?.items ?? []
  const total = reports.data?.total ?? 0

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <p className="text-sm text-muted-foreground">{t("intro")}</p>
      <label className="flex flex-col gap-1 self-start text-sm font-medium">
        {t("filterStatus")}
        <select
          className={CONTROL}
          value={status}
          onChange={(e) => {
            setStatus(e.target.value as ReportStatus)
            setOffset(0)
            setSelected(null)
          }}
        >
          {STATUSES.map((s) => (
            <option key={s} value={s}>
              {t(`status.${s}`)}
            </option>
          ))}
        </select>
      </label>
      {reports.isError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{failure(reports.error)}</AlertDescription>
        </Alert>
      )}
      {reports.isPending && <p role="status">{t("loading")}</p>}
      {reports.isSuccess && items.length === 0 && <p>{t("empty")}</p>}
      {items.length > 0 && (
        <>
          <p className="text-sm text-muted-foreground">{t("total", { count: total })}</p>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t("columns.date")}</TableHead>
                <TableHead>{t("columns.shop")}</TableHead>
                <TableHead>{t("columns.target")}</TableHead>
                <TableHead>{t("columns.reason")}</TableHead>
                <TableHead>{t("columns.source")}</TableHead>
                <TableHead>
                  <span className="sr-only">{t("columns.actions")}</span>
                </TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((r) => (
                <TableRow key={r.id} data-state={selected?.id === r.id ? "selected" : undefined}>
                  <TableCell>{new Date(r.createdAt!).toLocaleString(i18n.language)}</TableCell>
                  <TableCell>{r.shopName ?? r.shopSlug}</TableCell>
                  <TableCell>{target(r)}</TableCell>
                  <TableCell>{t(`reason.${r.reason}`)}</TableCell>
                  <TableCell>{t(`source.${r.source}`)}</TableCell>
                  <TableCell>
                    <Button
                      variant="outline"
                      className="min-h-11 min-w-11"
                      aria-pressed={selected?.id === r.id}
                      onClick={() => setSelected(r)}
                    >
                      {t("open")}
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </>
      )}
      {total > PAGE_SIZE && (
        <div className="flex gap-3">
          <Button
            variant="outline"
            className="min-h-11"
            disabled={offset === 0}
            onClick={() => setOffset(offset - PAGE_SIZE)}
          >
            {t("previous")}
          </Button>
          <Button
            variant="outline"
            className="min-h-11"
            disabled={offset + PAGE_SIZE >= total}
            onClick={() => setOffset(offset + PAGE_SIZE)}
          >
            {t("next")}
          </Button>
        </div>
      )}
      {selected && <ReportDetail key={selected.id} report={selected} onChanged={setSelected} />}
    </div>
  )
}

function ReportDetail({ report, onChanged }: { report: Report; onChanged: (report: Report) => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.moderation" })
  const failure = useFailure()
  const target = useTarget()
  const client = useQueryClient()
  const stepUp = useStepUp()
  const isAdmin = useIsAdmin()
  const id = report.id!
  const refresh = () => void client.invalidateQueries({ queryKey: ["moderation"] })
  const [decision, setDecision] = useState<Decision>("DISMISS")
  const [reason, setReason] = useState("")
  const [confirming, setConfirming] = useState(false)

  const deciding = useMutation({
    mutationFn: () => stepUp(() => decide(id, decision, reason)),
    onSuccess: (data) => {
      onChanged(data)
      refresh()
    },
    onSettled: () => setConfirming(false),
  })

  const label = (d: Decision) =>
    t(d === "DISMISS" ? "decision.DISMISS" : report.productId ? "decision.UPHOLD_PRODUCT" : "decision.UPHOLD_SHOP")

  return (
    <section aria-labelledby="report-detail" className="flex min-w-0 flex-col gap-4 break-words rounded-xl border p-4">
      <h2 id="report-detail" className="text-xl font-semibold">
        {t("detail.title", { target: target(report) })}
      </h2>
      <p className="text-sm text-muted-foreground">
        {t(`status.${report.status}`)} · {t(`reason.${report.reason}`)}
      </p>
      {report.matchedWord && <p>{t("detail.matched", { word: report.matchedWord })}</p>}
      <div>
        <h3 className="font-semibold">{t("detail.comment")}</h3>
        <p className="whitespace-pre-line">{report.comment ?? t("detail.noComment")}</p>
      </div>
      {!report.productId && <p className="text-sm text-muted-foreground">{t("detail.shopHint")}</p>}
      {report.productModeration === "REMOVED" && <p className="font-medium">{t("detail.removed")}</p>}
      {report.decisionReason && <p>{t("detail.decisionReason", { reason: report.decisionReason })}</p>}

      {isAdmin && report.status === "OPEN" && (
        <form
          className="flex flex-col gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            setConfirming(true)
          }}
        >
          <fieldset className="flex flex-wrap gap-4">
            <legend className="text-sm font-medium">{t("decision.legend")}</legend>
            {(["DISMISS", "UPHOLD"] as const).map((value) => (
              <label key={value} className="flex min-h-11 items-center gap-2">
                <input
                  type="radio"
                  name="decision"
                  className="size-5"
                  checked={decision === value}
                  onChange={() => {
                    setDecision(value)
                    setConfirming(false)
                  }}
                />
                {label(value)}
              </label>
            ))}
          </fieldset>
          <label htmlFor="report-reason" className="text-sm font-medium">
            {t("decision.reason")}
          </label>
          <Textarea id="report-reason" value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
          <p className="text-xs text-muted-foreground">{t("decision.hint")}</p>
          {!confirming && (
            <Button type="submit" className="min-h-11 self-start" disabled={reason.trim().length < 3}>
              {t("decision.submit")}
            </Button>
          )}
          {confirming && (
            <Alert variant="warning" role="alert">
              <AlertDescription className="flex flex-col gap-3">
                <span>{t("decision.confirm", { action: label(decision) })}</span>
                <span className="flex gap-3">
                  <Button
                    type="button"
                    className="min-h-11"
                    disabled={deciding.isPending}
                    onClick={() => deciding.mutate()}
                  >
                    {t("decision.confirmYes")}
                  </Button>
                  <Button type="button" variant="outline" className="min-h-11" onClick={() => setConfirming(false)}>
                    {t("decision.confirmNo")}
                  </Button>
                </span>
              </AlertDescription>
            </Alert>
          )}
          {deciding.isError && (
            <Alert variant="destructive" role="alert">
              <AlertDescription>{failure(deciding.error)}</AlertDescription>
            </Alert>
          )}
        </form>
      )}

      {isAdmin && report.productId && report.productModeration === "REMOVED" && (
        <ReasonForm
          title={t("restore.title")}
          label={t("restore.reason")}
          submit={t("restore.submit")}
          action={(why) => restore(report.shopId!, report.productId!, why)}
          onDone={() => {
            onChanged({ ...report, productModeration: "ACTIVE" })
            refresh()
          }}
        />
      )}
      {isAdmin && report.comment && (
        <ReasonForm
          title={t("erase.title")}
          label={t("erase.reason")}
          hint={t("erase.hint")}
          submit={t("erase.submit")}
          action={(why) => erase(id, why)}
          onDone={() => {
            onChanged({ ...report, comment: undefined })
            refresh()
          }}
        />
      )}
    </section>
  )
}

/** Action sensible justifiée par un motif. */
function ReasonForm({
  title,
  label,
  hint,
  submit,
  action,
  onDone,
}: {
  title: string
  label: string
  hint?: string
  submit: string
  action: (reason: string) => Promise<unknown>
  onDone: () => void
}) {
  const failure = useFailure()
  const stepUp = useStepUp()
  const field = useId()
  const [reason, setReason] = useState("")
  const sending = useMutation({ mutationFn: () => stepUp(() => action(reason)), onSuccess: onDone })
  return (
    <form
      className="flex flex-col gap-2"
      onSubmit={(e) => {
        e.preventDefault()
        sending.mutate()
      }}
    >
      <h3 className="font-semibold">{title}</h3>
      {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
      <label htmlFor={field} className="text-sm font-medium">
        {label}
      </label>
      <Textarea id={field} value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
      <Button
        type="submit"
        variant="outline"
        className="min-h-11 self-start"
        disabled={reason.trim().length < 3 || sending.isPending}
      >
        {submit}
      </Button>
      {sending.isError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{failure(sending.error)}</AlertDescription>
        </Alert>
      )}
    </form>
  )
}
