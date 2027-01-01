import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { Textarea } from "@butiki/ui/components/ui/textarea"
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { useIsAdmin } from "../auth/role"
import { useStepUp } from "../auth/use-step-up"
import {
  addNote,
  decide,
  getCase,
  listCases,
  RiskError,
  type RiskCaseDetail,
  type RiskLevel,
  type RiskStatus,
  type RiskSummary,
} from "./risk-api"

const STATUSES: RiskStatus[] = ["OPEN", "FALSE_POSITIVE", "CONFIRMED", "CLOSED"]
const LEVELS: RiskLevel[] = ["LOG", "MERCHANT", "REVIEW"]
const LEVEL_VARIANT = { LOG: "neutral", MERCHANT: "warning", REVIEW: "danger" } as const
/** Plafond d'une prolongation accepté par défaut par l'API : 7 jours. */
const MAX_EXTENSION_HOURS = 168
const CONTROL =
  "min-h-11 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

/** Message pour un refus de l'API : le code, jamais le texte du serveur. */
function useFailure() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.risk.errors" })
  return (error: unknown) => {
    if (!(error instanceof RiskError)) return t("generic")
    if (error.code === "auth.reauthentication-required") return t("reauthenticate")
    if (error.status === 403) return t("forbidden")
    if (error.code === "risk.case-not-open") return t("notOpen")
    if (error.code === "risk.invalid-reason") return t("invalidReason")
    if (error.code === "risk.no-hold") return t("noHold")
    if (error.code === "risk.invalid-extension") return t("invalidExtension")
    return t("generic")
  }
}

/** Dossiers de risque : liste filtrable, puis détail avec règles, compteurs, notes et décision. */
export function RiskPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.risk" })
  const failure = useFailure()
  const [status, setStatus] = useState<RiskStatus | "">("OPEN")
  const [level, setLevel] = useState<RiskLevel | "">("")
  const [selected, setSelected] = useState<string | null>(null)
  const cases = useQuery({
    queryKey: ["risk", "cases", status, level],
    queryFn: () => listCases({ status: status || undefined, level: level || undefined }),
  })

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <p className="text-sm text-muted-foreground">{t("observation")}</p>
      <div className="flex flex-wrap gap-4">
        <label className="flex flex-col gap-1 text-sm font-medium">
          {t("filters.status")}
          <select className={CONTROL} value={status} onChange={(e) => setStatus(e.target.value as RiskStatus | "")}>
            <option value="">{t("filters.all")}</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {t(`status.${s}`)}
              </option>
            ))}
          </select>
        </label>
        <label className="flex flex-col gap-1 text-sm font-medium">
          {t("filters.level")}
          <select className={CONTROL} value={level} onChange={(e) => setLevel(e.target.value as RiskLevel | "")}>
            <option value="">{t("filters.all")}</option>
            {LEVELS.map((l) => (
              <option key={l} value={l}>
                {t(`level.${l}`)}
              </option>
            ))}
          </select>
        </label>
      </div>
      {cases.isError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{failure(cases.error)}</AlertDescription>
        </Alert>
      )}
      {cases.isSuccess && cases.data.length === 0 && <p>{t("empty")}</p>}
      {cases.isSuccess && cases.data.length > 0 && (
        <CaseTable cases={cases.data} selected={selected} onSelect={setSelected} />
      )}
      {selected && <CaseDetail key={selected} id={selected} />}
    </div>
  )
}

function CaseTable({
  cases,
  selected,
  onSelect,
}: {
  cases: RiskSummary[]
  selected: string | null
  onSelect: (id: string) => void
}) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.risk" })
  return (
    <Table>
      <TableHeader>
        <TableRow>
          <TableHead>{t("columns.level")}</TableHead>
          <TableHead>{t("columns.subject")}</TableHead>
          <TableHead>{t("columns.score")}</TableHead>
          <TableHead>{t("columns.status")}</TableHead>
          <TableHead>{t("columns.updated")}</TableHead>
          <TableHead>
            <span className="sr-only">{t("columns.actions")}</span>
          </TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {cases.map((c) => (
          <TableRow key={c.id} data-state={selected === c.id ? "selected" : undefined}>
            <TableCell>
              <Badge variant={LEVEL_VARIANT[c.level as RiskLevel]}>{t(`level.${c.level}`)}</Badge>
            </TableCell>
            <TableCell>{t(`subject.${c.subjectType}`)}</TableCell>
            <TableCell>{c.score}</TableCell>
            <TableCell>{t(`status.${c.status}`)}</TableCell>
            <TableCell>{new Date(c.updatedAt).toLocaleString(i18n.language)}</TableCell>
            <TableCell>
              <Button
                variant="outline"
                className="min-h-11 min-w-11"
                aria-pressed={selected === c.id}
                onClick={() => onSelect(c.id)}
              >
                {t("open")}
              </Button>
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  )
}

function CaseDetail({ id }: { id: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.risk" })
  const failure = useFailure()
  const client = useQueryClient()
  const stepUp = useStepUp()
  const isAdmin = useIsAdmin()
  const detail = useQuery({ queryKey: ["risk", "case", id], queryFn: () => getCase(id) })
  const [note, setNote] = useState("")
  const [reason, setReason] = useState("")
  const [choice, setChoice] = useState<"FALSE_POSITIVE" | "CONFIRMED">("FALSE_POSITIVE")
  const [confirming, setConfirming] = useState(false)

  const refreshed = (data: RiskCaseDetail) => {
    client.setQueryData(["risk", "case", id], data)
    void client.invalidateQueries({ queryKey: ["risk", "cases"] })
  }
  const noting = useMutation({
    mutationFn: () => stepUp(() => addNote(id, note)),
    onSuccess: (data) => {
      refreshed(data)
      setNote("")
    },
  })
  const deciding = useMutation({
    mutationFn: () => stepUp(() => decide(id, choice, reason)),
    onSuccess: (data) => {
      refreshed(data)
      setReason("")
      setConfirming(false)
    },
    onError: () => setConfirming(false),
  })

  if (detail.isError) {
    return (
      <Alert variant="destructive" role="alert">
        <AlertDescription>{failure(detail.error)}</AlertDescription>
      </Alert>
    )
  }
  if (!detail.data) return <p role="status">{t("loading")}</p>
  const { summary, signals, decisions } = detail.data
  const open = summary.status === "OPEN"

  return (
    <section aria-labelledby="risk-detail" className="flex min-w-0 flex-col gap-4 break-words rounded-xl border p-4">
      <h2 id="risk-detail" className="text-xl font-semibold">
        {t("detail.title", { subject: t(`subject.${summary.subjectType}`), score: summary.score })}
      </h2>
      {summary.shadow && <p className="text-sm text-muted-foreground">{t("detail.shadow")}</p>}

      <HoldSection id={id} detail={detail.data} onChanged={refreshed} />

      <h3 className="font-semibold">{t("detail.rules")}</h3>
      <ul className="flex flex-col gap-3">
        {signals.map((s) => (
          <li key={s.rule} className="rounded-lg bg-secondary p-3">
            <p className="font-medium">
              {t(`rules.${s.rule}`, { defaultValue: s.rule })}{" "}
              <span className="text-sm">({t("detail.points", { count: s.points })})</span>
            </p>
            <dl className="mt-1 grid grid-cols-[auto_1fr] gap-x-3 text-sm">
              {Object.entries(s.details).map(([key, value]) => (
                <div key={key} className="contents">
                  <dt className="text-muted-foreground">{key}</dt>
                  <dd>{String(value)}</dd>
                </div>
              ))}
            </dl>
          </li>
        ))}
      </ul>

      <h3 className="font-semibold">{t("detail.history")}</h3>
      {decisions.length === 0 ? (
        <p className="text-sm">{t("detail.noHistory")}</p>
      ) : (
        <ul className="flex flex-col gap-2 text-sm">
          {decisions.map((d) => (
            <li key={d.id}>
              <strong>{t(`action.${d.action}`)}</strong> · {new Date(d.createdAt).toLocaleString(i18n.language)} ·{" "}
              {d.reason}
            </li>
          ))}
        </ul>
      )}

      {isAdmin && (
        <form
          className="flex flex-col gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            noting.mutate()
          }}
        >
          <label htmlFor="risk-note" className="text-sm font-medium">
            {t("note.label")}
          </label>
          <Textarea id="risk-note" value={note} maxLength={500} onChange={(e) => setNote(e.target.value)} />
          <p className="text-xs text-muted-foreground">{t("note.hint")}</p>
          <Button
            type="submit"
            variant="outline"
            className="min-h-11 self-start"
            disabled={note.trim().length < 3 || noting.isPending}
          >
            {t("note.submit")}
          </Button>
          {noting.isError && (
            <Alert variant="destructive" role="alert">
              <AlertDescription>{failure(noting.error)}</AlertDescription>
            </Alert>
          )}
        </form>
      )}

      {isAdmin && open && (
        <form
          className="flex flex-col gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            setConfirming(true)
          }}
        >
          <fieldset className="flex flex-wrap gap-4">
            <legend className="text-sm font-medium">{t("decision.legend")}</legend>
            <p className="w-full text-xs text-muted-foreground">{t("decision.noEffectOnHold")}</p>
            {(["FALSE_POSITIVE", "CONFIRMED"] as const).map((value) => (
              <label key={value} className="flex min-h-11 items-center gap-2">
                <input
                  type="radio"
                  name="decision"
                  className="size-5"
                  checked={choice === value}
                  onChange={() => {
                    setChoice(value)
                    setConfirming(false)
                  }}
                />
                {t(`action.${value}`)}
              </label>
            ))}
          </fieldset>
          <label htmlFor="risk-reason" className="text-sm font-medium">
            {t("decision.reason")}
          </label>
          <Textarea id="risk-reason" value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
          {!confirming && (
            <Button type="submit" className="min-h-11 self-start" disabled={reason.trim().length < 3}>
              {t("decision.submit")}
            </Button>
          )}
          {confirming && (
            <Alert variant="warning" role="alert">
              <AlertDescription className="flex flex-col gap-3">
                <span>{t("decision.confirm", { action: t(`action.${choice}`) })}</span>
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
    </section>
  )
}

/**
 * Retenue des reversements de la boutique : ce que ce dossier a retenu (ou aurait retenu), puis levée et prolongation
 * tant qu'elle court, même si le dossier est déjà tranché.
 */
function HoldSection({
  id,
  detail,
  onChanged,
}: {
  id: string
  detail: RiskCaseDetail
  onChanged: (data: RiskCaseDetail) => void
}) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.risk.hold" })
  const failure = useFailure()
  const client = useQueryClient()
  const stepUp = useStepUp()
  const isAdmin = useIsAdmin()
  const [reason, setReason] = useState("")
  const [hours, setHours] = useState("24")
  const [confirming, setConfirming] = useState<"RELEASE_HOLD" | "EXTEND_HOLD" | null>(null)
  const date = (value: string) => new Date(value).toLocaleString(i18n.language)

  const extension = Number(hours)
  const validExtension = Number.isInteger(extension) && extension >= 1 && extension <= MAX_EXTENSION_HOURS
  const validReason = reason.trim().length >= 3

  const changing = useMutation({
    mutationFn: (decision: "RELEASE_HOLD" | "EXTEND_HOLD") =>
      stepUp(() => decide(id, decision, reason, decision === "EXTEND_HOLD" ? extension : undefined)),
    onSuccess: (data) => {
      onChanged(data)
      setReason("")
    },
    // Retenue déjà levée ou échue : relire le dossier pour retirer les boutons.
    onError: (error) => {
      if (error instanceof RiskError && error.code === "risk.no-hold") {
        void client.invalidateQueries({ queryKey: ["risk", "case", id] })
      }
    },
    onSettled: () => setConfirming(null),
  })

  return (
    <div className="flex flex-col gap-2">
      <h3 className="font-semibold">{t("title")}</h3>
      <p className="text-sm">{detail.shopHoldUntil ? t("running", { date: date(detail.shopHoldUntil) }) : t("none")}</p>
      {detail.summary.holdUntil && (
        <p className="text-sm text-muted-foreground">{t("placed", { date: date(detail.summary.holdUntil) })}</p>
      )}
      {detail.summary.wouldHold && <p className="text-sm text-muted-foreground">{t("wouldHold")}</p>}

      {isAdmin && detail.shopHoldUntil && (
        <form
          className="flex flex-col gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            setConfirming("EXTEND_HOLD")
          }}
        >
          <label htmlFor="risk-hold-reason" className="text-sm font-medium">
            {t("reason")}
          </label>
          <Textarea id="risk-hold-reason" value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
          <label className="flex flex-col gap-1 self-start text-sm font-medium">
            {t("hours")}
            <input
              type="number"
              inputMode="numeric"
              min={1}
              max={MAX_EXTENSION_HOURS}
              step={1}
              className={CONTROL}
              value={hours}
              onChange={(e) => {
                setHours(e.target.value)
                setConfirming(null)
              }}
            />
          </label>
          {!confirming && (
            <span className="flex flex-wrap gap-3">
              <Button type="submit" className="min-h-11" disabled={!validReason || !validExtension}>
                {t("extend")}
              </Button>
              <Button
                type="button"
                variant="outline"
                className="min-h-11"
                disabled={!validReason}
                onClick={() => setConfirming("RELEASE_HOLD")}
              >
                {t("release")}
              </Button>
            </span>
          )}
          {confirming && (
            <Alert variant="warning" role="alert">
              <AlertDescription className="flex flex-col gap-3">
                <span>
                  {confirming === "RELEASE_HOLD" ? t("confirmRelease") : t("confirmExtend", { hours: extension })}
                </span>
                <span className="flex gap-3">
                  <Button
                    type="button"
                    className="min-h-11"
                    disabled={changing.isPending || !validReason}
                    onClick={() => changing.mutate(confirming)}
                  >
                    {t("confirmYes")}
                  </Button>
                  <Button type="button" variant="outline" className="min-h-11" onClick={() => setConfirming(null)}>
                    {t("confirmNo")}
                  </Button>
                </span>
              </AlertDescription>
            </Alert>
          )}
        </form>
      )}
      {changing.isError && (
        <Alert variant="destructive" role="alert">
          <AlertDescription>{failure(changing.error)}</AlertDescription>
        </Alert>
      )}
    </div>
  )
}
