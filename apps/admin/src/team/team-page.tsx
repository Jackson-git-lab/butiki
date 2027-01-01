import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { useMutation } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { useIsAdmin } from "../auth/role"
import { useStepUp } from "../auth/use-step-up"
import { changeRole, findAccount, TeamError, type Account, type PlatformRole } from "./team-api"

const CONTROL =
  "min-h-11 min-w-0 rounded-lg border border-input bg-card px-3 text-base text-foreground focus-visible:outline-2 focus-visible:outline-ring"

const ERRORS = {
  "auth.reauthentication-required": "reauthenticate",
  "email.invalid": "email",
  "admin.search-limit": "limit",
  "admin.self-change": "self",
  "admin.last-admin": "lastAdmin",
  "account.not-found": "notFound",
  "account.not-active": "notActive",
  "role.reason-invalid": "reason",
} as const

function Failure({ error }: { error: unknown }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.team.errors" })
  const code = error instanceof TeamError ? (error.code ?? "") : ""
  const known = code in ERRORS ? ERRORS[code as keyof typeof ERRORS] : undefined
  const key = known ?? (error instanceof TeamError && error.status === 403 ? "forbidden" : "generic")
  return (
    <Alert variant="destructive" role="alert">
      <AlertDescription>{t(key)}</AlertDescription>
    </Alert>
  )
}

/** Équipe interne : retrouver un compte par son adresse exacte, puis lui donner ou retirer un rôle. */
export function TeamPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.team" })
  const isAdmin = useIsAdmin()
  const stepUp = useStepUp()
  const [email, setEmail] = useState("")
  const search = useMutation({ mutationFn: (value: string) => stepUp(() => findAccount(value)) })

  return (
    <div className="flex min-w-0 flex-col gap-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {!isAdmin ? (
        <p className="text-sm">{t("adminOnly")}</p>
      ) : (
        <>
          <p className="max-w-3xl text-sm text-muted-foreground">{t("intro")}</p>
          <form
            className="flex min-w-0 flex-wrap items-end gap-3"
            onSubmit={(e) => {
              e.preventDefault()
              search.mutate(email.trim())
            }}
          >
            <label className="flex min-w-0 grow flex-col gap-1 text-sm font-medium">
              {t("email")}
              <input
                type="email"
                required
                autoComplete="off"
                className={CONTROL}
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value)
                  search.reset()
                }}
              />
            </label>
            <Button type="submit" variant="outline" className="min-h-11" disabled={search.isPending}>
              {t("search")}
            </Button>
          </form>
          {search.isError && <Failure error={search.error} />}
          {search.isSuccess && search.data === null && <p role="status">{t("none")}</p>}
          {search.isSuccess && search.data && <AccountCard key={search.data.id} account={search.data} />}
        </>
      )}
    </div>
  )
}

function AccountCard({ account }: { account: Account }) {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.team" })
  const stepUp = useStepUp()
  const [current, setCurrent] = useState<PlatformRole | "">(toChoice(account.role))
  const [choice, setChoice] = useState<PlatformRole | "">(current)
  const [reason, setReason] = useState("")
  const [confirming, setConfirming] = useState(false)
  const changing = useMutation({
    mutationFn: () => stepUp(() => changeRole(account.id, choice || null, reason.trim())),
    onSuccess: (result) => {
      setCurrent(toChoice(result.role))
      setReason("")
    },
    onSettled: () => setConfirming(false),
  })
  const label = (role: PlatformRole | "") => t(`role.${role || "NONE"}`)

  return (
    <section aria-labelledby="team-account" className="flex min-w-0 flex-col gap-4 rounded-xl border p-4">
      <h2 id="team-account" className="text-xl font-semibold break-all">
        {account.email}
      </h2>
      <dl className="grid w-fit grid-cols-[auto_auto] gap-x-4 gap-y-1 text-sm">
        {account.displayName && (
          <>
            <dt className="text-muted-foreground">{t("name")}</dt>
            <dd className="min-w-0 break-words">{account.displayName}</dd>
          </>
        )}
        <dt className="text-muted-foreground">{t("status")}</dt>
        <dd>{t(`accountStatus.${account.status}`)}</dd>
        <dt className="text-muted-foreground">{t("currentRole")}</dt>
        <dd>{label(current)}</dd>
      </dl>
      <form
        className="flex min-w-0 flex-col gap-3"
        onSubmit={(e) => {
          e.preventDefault()
          if (confirming) changing.mutate()
          else setConfirming(true)
        }}
      >
        <label className="flex w-fit flex-col gap-1 text-sm font-medium">
          {t("newRole")}
          <select
            className={CONTROL}
            value={choice}
            onChange={(e) => {
              setChoice(e.target.value as PlatformRole | "")
              setConfirming(false)
            }}
          >
            {(["", "SUPPORT", "ADMIN"] as const).map((role) => (
              <option key={role} value={role}>
                {label(role)}
              </option>
            ))}
          </select>
        </label>
        <label className="flex min-w-0 flex-col gap-1 text-sm font-medium">
          {t("reason")}
          <input
            type="text"
            className={CONTROL}
            maxLength={500}
            value={reason}
            onChange={(e) => {
              setReason(e.target.value)
              setConfirming(false)
            }}
          />
        </label>
        <p className="text-xs text-muted-foreground">{t("hint")}</p>
        {confirming && (
          <p role="status" className="text-sm">
            {t("confirm", { email: account.email, role: label(choice) })}
          </p>
        )}
        <Button
          type="submit"
          className="min-h-11 self-start"
          disabled={choice === current || reason.trim().length < 3 || changing.isPending}
        >
          {confirming ? t("confirmSubmit") : t("submit")}
        </Button>
        {changing.isError && <Failure error={changing.error} />}
      </form>
    </section>
  )
}

const toChoice = (role: Account["role"]): PlatformRole | "" => (role === "SUPPORT" || role === "ADMIN" ? role : "")
