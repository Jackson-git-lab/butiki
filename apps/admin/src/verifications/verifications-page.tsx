import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@butiki/ui/components/ui/table"
import { Textarea } from "@butiki/ui/components/ui/textarea"
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { useIsAdmin } from "../auth/role"
import { useStepUp } from "../auth/use-step-up"
import {
  decide,
  listAccounts,
  listVerifications,
  VerificationsError,
  type AccountStatus,
  type Decision,
  type Verification,
  type VerificationState,
} from "./verifications-api"

const PAGE_SIZE = 20
const STATES: VerificationState[] = ["NAME_TO_REVIEW", "VERIFIED", "PENDING", "NOT_VERIFIED", "WITHDRAWN", "SUSPENDED"]
const ACCOUNT_STATUSES: AccountStatus[] = [
  "KYC_FAILED",
  "KYC_SUBMITTED",
  "KYC_PENDING",
  "ONBOARDED",
  "DRAFT",
  "READY",
  "SUSPENDED",
  "CLOSED",
]
const CONTROL =
  "min-h-11 min-w-0 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

type Choice = { shop: Verification; decision: Decision["decision"] }

/** Vérifications des vendeurs : le badge de chaque boutique, et les comptes chez Jèko en lecture. */
export function VerificationsPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.verifications" })
  return (
    <div className="flex min-w-0 flex-col gap-10">
      <header className="flex flex-col gap-2">
        <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
        <p className="text-muted-foreground">{t("intro")}</p>
      </header>
      <Shops />
      <Accounts />
    </div>
  )
}

function useFailure() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.verifications.errors" })
  return (error: unknown) => {
    if (!(error instanceof VerificationsError)) return t("generic")
    if (error.code === "auth.reauthentication-required") return t("reauthenticate")
    if (error.status === 403) return t("forbidden")
    if (error.code === "shop.verification-not-allowed") return t("notAllowed")
    if (error.code === "shop.moderation-reason-invalid") return t("invalidReason")
    return t("generic")
  }
}

function Failure({ error }: { error: unknown }) {
  const failure = useFailure()
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{failure(error)}</AlertDescription>
    </Alert>
  )
}

function Pages({ offset, more, onChange }: { offset: number; more: boolean; onChange: (offset: number) => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.verifications.pagination" })
  return (
    <nav aria-label={t("label")} className="flex flex-wrap gap-3">
      <Button
        variant="outline"
        className="min-h-11"
        disabled={offset === 0}
        onClick={() => onChange(Math.max(0, offset - PAGE_SIZE))}
      >
        {t("previous")}
      </Button>
      <Button variant="outline" className="min-h-11" disabled={!more} onClick={() => onChange(offset + PAGE_SIZE)}>
        {t("next")}
      </Button>
    </nav>
  )
}

function Shops() {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.verifications" })
  const isAdmin = useIsAdmin()
  const [status, setStatus] = useState<VerificationState | "">("")
  const [offset, setOffset] = useState(0)
  const [choice, setChoice] = useState<Choice | null>(null)
  const list = useQuery({
    queryKey: ["admin", "verifications", status, offset],
    queryFn: () => listVerifications({ status: status || undefined, limit: PAGE_SIZE, offset }),
  })
  const date = (value?: string) => (value ? new Date(value).toLocaleDateString(i18n.language) : "")

  return (
    <div className="flex min-w-0 flex-col gap-4">
      <label className="flex min-w-0 flex-col gap-1 self-start text-sm font-medium">
        {t("filter")}
        <select
          className={CONTROL}
          value={status}
          onChange={(e) => {
            setStatus(e.target.value as VerificationState | "")
            setOffset(0)
          }}
        >
          <option value="">{t("all")}</option>
          {STATES.map((value) => (
            <option key={value} value={value}>
              {t(`state.${value}`)}
            </option>
          ))}
        </select>
      </label>
      {list.isError && <Failure error={list.error} />}
      {list.isPending && <p role="status">{t("loading")}</p>}
      {list.isSuccess && list.data.items.length === 0 && <p>{t("empty")}</p>}
      {list.isSuccess && list.data.items.length > 0 && (
        <>
          <div className="min-w-0 overflow-x-auto">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t("columns.shop")}</TableHead>
                  <TableHead>{t("columns.country")}</TableHead>
                  <TableHead>{t("columns.state")}</TableHead>
                  <TableHead>{t("columns.verified")}</TableHead>
                  <TableHead>
                    <span className="sr-only">{t("columns.actions")}</span>
                  </TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {list.data.items.map((shop) => (
                  <TableRow key={shop.shopId}>
                    <TableCell className="max-w-64 break-words whitespace-normal">
                      <span className="font-medium">{shop.name}</span>
                      <br />
                      <span className="text-sm text-muted-foreground">{shop.slug}</span>
                      {shop.sellerName && (
                        <span className="block text-sm">{t("newName", { name: shop.sellerName })}</span>
                      )}
                    </TableCell>
                    <TableCell>{shop.country}</TableCell>
                    <TableCell>{t(`state.${shop.state}`)}</TableCell>
                    <TableCell>{date(shop.verifiedAt)}</TableCell>
                    <TableCell>
                      {isAdmin && (
                        <span className="flex flex-wrap gap-2">
                          {shop.sellerName && (
                            <Button
                              variant="outline"
                              className="min-h-11"
                              aria-label={`${t("decide.CONFIRM_NAME")} ${shop.name}`}
                              onClick={() => setChoice({ shop, decision: "CONFIRM_NAME" })}
                            >
                              {t("decide.CONFIRM_NAME")}
                            </Button>
                          )}
                          {shop.verifiedAt && shop.state !== "WITHDRAWN" && (
                            <Button
                              variant="outline"
                              className="min-h-11"
                              aria-label={`${t("decide.WITHDRAW")} ${shop.name}`}
                              onClick={() => setChoice({ shop, decision: "WITHDRAW" })}
                            >
                              {t("decide.WITHDRAW")}
                            </Button>
                          )}
                        </span>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
          <Pages offset={offset} more={offset + list.data.items.length < list.data.total} onChange={setOffset} />
        </>
      )}
      {choice && (
        <DecisionForm
          key={`${choice.shop.shopId}-${choice.decision}`}
          choice={choice}
          onClose={() => setChoice(null)}
        />
      )}
    </div>
  )
}

function DecisionForm({ choice, onClose }: { choice: Choice; onClose: () => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.verifications" })
  const client = useQueryClient()
  const stepUp = useStepUp()
  const [reason, setReason] = useState("")
  const deciding = useMutation({
    mutationFn: () =>
      stepUp(() =>
        decide(choice.shop.shopId, {
          decision: choice.decision,
          reason: reason.trim(),
          // Le nom examiné : la décision est refusée s'il a changé entre-temps.
          sellerName: choice.shop.sellerName,
        }),
      ),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["admin", "verifications"] })
      onClose()
    },
  })
  const title = t("form.title", { action: t(`decide.${choice.decision}`), shop: choice.shop.name })

  return (
    <form
      aria-label={title}
      className="flex min-w-0 flex-col gap-2 rounded-xl border p-4"
      onSubmit={(e) => {
        e.preventDefault()
        deciding.mutate()
      }}
    >
      <h2 className="text-xl font-semibold break-words">{title}</h2>
      {choice.shop.sellerName && <p className="break-words">{t("newName", { name: choice.shop.sellerName })}</p>}
      <label htmlFor="verification-reason" className="text-sm font-medium">
        {t("form.reason")}
      </label>
      <Textarea id="verification-reason" value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
      <p className="text-xs text-muted-foreground">{t("form.hint")}</p>
      <div className="flex flex-wrap gap-3">
        <Button type="submit" className="min-h-11" disabled={reason.trim().length < 3 || deciding.isPending}>
          {t("form.submit")}
        </Button>
        <Button type="button" variant="outline" className="min-h-11" onClick={onClose}>
          {t("form.cancel")}
        </Button>
      </div>
      {deciding.isError && <Failure error={deciding.error} />}
    </form>
  )
}

function Accounts() {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "admin.verifications" })
  const [status, setStatus] = useState<AccountStatus | "">("KYC_FAILED")
  const [offset, setOffset] = useState(0)
  const list = useQuery({
    queryKey: ["admin", "payment-accounts", status, offset],
    queryFn: () => listAccounts({ status: status || undefined, limit: PAGE_SIZE, offset }),
  })

  return (
    <section aria-labelledby="jeko-accounts" className="flex min-w-0 flex-col gap-4">
      <h2 id="jeko-accounts" className="text-xl font-semibold">
        {t("accounts.title")}
      </h2>
      <label className="flex min-w-0 flex-col gap-1 self-start text-sm font-medium">
        {t("accounts.filter")}
        <select
          className={CONTROL}
          value={status}
          onChange={(e) => {
            setStatus(e.target.value as AccountStatus | "")
            setOffset(0)
          }}
        >
          <option value="">{t("all")}</option>
          {ACCOUNT_STATUSES.map((value) => (
            <option key={value} value={value}>
              {t(`accounts.status.${value}`)}
            </option>
          ))}
        </select>
      </label>
      {list.isError && <Failure error={list.error} />}
      {list.isSuccess && list.data.items.length === 0 && <p>{t("accounts.empty")}</p>}
      {list.isSuccess && list.data.items.length > 0 && (
        <>
          <div className="min-w-0 overflow-x-auto">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t("accounts.columns.shop")}</TableHead>
                  <TableHead>{t("columns.country")}</TableHead>
                  <TableHead>{t("columns.state")}</TableHead>
                  <TableHead>{t("columns.updated")}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {list.data.items.map((account) => (
                  <TableRow key={account.shopId}>
                    <TableCell className="break-all whitespace-normal">{account.shopId}</TableCell>
                    <TableCell>{account.country}</TableCell>
                    <TableCell>{t(`accounts.status.${account.status}`)}</TableCell>
                    <TableCell>{new Date(account.updatedAt).toLocaleDateString(i18n.language)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
          <Pages offset={offset} more={list.data.hasMore} onChange={setOffset} />
        </>
      )}
    </section>
  )
}
