import { SecondFactorForm } from "@butiki/ui/components/second-factor-form"
import { RecoveryCodeList, TotpEnrollment } from "@butiki/ui/components/totp-setup"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Field, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { AuthError } from "../auth/auth-api"
import { failureMessage } from "../auth/messages"
import { ReauthDialog } from "../auth/reauth-dialog"
import { formatDay } from "../subscription/dates"
import {
  codeOf,
  confirmSetup,
  disableTwoStep,
  newRecoveryCodes,
  startSetup,
  twoStepStatus,
  type TwoStepStatus,
} from "./security-api"

const STALE = "auth.reauthentication-required"

type Step =
  | { kind: "idle" }
  | { kind: "setup"; secret: string; otpauthUri: string }
  | { kind: "codes"; codes: string[] }
  | { kind: "regenerate" }
  | { kind: "disable" }

/**
 * Activation, codes de secours et désactivation. Le secret et les codes restent dans l'état de l'écran : ils ne
 * passent ni par un cache ni par le stockage du navigateur.
 */
export function TwoStepCard() {
  const { t: translate, i18n } = useTranslation()
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.security.twoStep" })
  const [status, setStatus] = useState<TwoStepStatus>()
  const [loadFailed, setLoadFailed] = useState(false)
  const [step, setStep] = useState<Step>({ kind: "idle" })
  const [failure, setFailure] = useState<unknown>(null)
  const [notice, setNotice] = useState<"activated" | "deactivated" | "newCode" | null>(null)
  const [busy, setBusy] = useState(false)
  // Action à reprendre une fois l'identité confirmée.
  const [reauth, setReauth] = useState<{ resume: () => void } | null>(null)
  const announce = useRef<HTMLParagraphElement>(null)

  async function load() {
    try {
      setStatus(await twoStepStatus())
      setLoadFailed(false)
    } catch {
      setLoadFailed(true)
    }
  }

  useEffect(() => {
    let active = true
    twoStepStatus().then(
      (result) => active && setStatus(result),
      () => active && setLoadFailed(true),
    )
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    if (notice && !reauth) announce.current?.focus()
  }, [notice, reauth])

  function open(next: Step) {
    setFailure(null)
    setNotice(null)
    setStep(next)
  }

  const message = (error: unknown) => {
    if (codeOf(error) === "mfa.setup-expired") return t("setupExpired")
    return error instanceof AuthError
      ? failureMessage(error.failure, translate)
      : translate("backoffice.auth.errors.unavailable")
  }

  /**
   * Une connexion trop ancienne ouvre la confirmation d'identité. Un code déjà saisi ne se rejoue pas : il a pu servir
   * à confirmer l'identité, et un code ne vaut qu'une fois.
   */
  function refused(error: unknown, resume: () => void = () => setNotice("newCode")) {
    const code = codeOf(error)
    if (code === STALE) {
      setReauth({ resume })
      return
    }
    // Changée depuis un autre appareil, ou activation trop vieille : l'état du serveur dit quoi montrer.
    if (code === "mfa.already-enabled" || code === "mfa.not-enabled" || code === "mfa.setup-expired") {
      setStep({ kind: "idle" })
      void load()
    }
    setFailure(error)
  }

  async function run(action: () => Promise<void>, resume?: () => void) {
    setBusy(true)
    setFailure(null)
    setNotice(null)
    try {
      await action()
    } catch (error) {
      refused(error, resume)
    } finally {
      setBusy(false)
    }
  }

  const start = (): Promise<void> =>
    run(
      async () => {
        const data = await startSetup()
        setStep({ kind: "setup", secret: data.secret!, otpauthUri: data.otpauthUri! })
      },
      () => void start(),
    )

  const confirm = (code: string) =>
    run(async () => {
      const data = await confirmSetup(code)
      setStep({ kind: "codes", codes: data.recoveryCodes! })
    })

  const regenerate = (code: string) =>
    run(async () => {
      const data = await newRecoveryCodes(code)
      setStep({ kind: "codes", codes: data.recoveryCodes! })
    })

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>{t("title")}</h2>
        </CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex max-w-md flex-col gap-3 text-sm">
        {!status && !loadFailed && <p className="text-muted-foreground">{t("loading")}</p>}
        {!status && loadFailed && (
          <>
            <p role="alert">{t("loadFailed")}</p>
            <Button variant="outline" className="min-h-11 self-start" onClick={() => void load()}>
              {t("retry")}
            </Button>
          </>
        )}

        {status && step.kind === "idle" && !status.enabled && (
          <>
            <p className="font-medium">{t("disabled")}</p>
            <Button className="min-h-11 self-start" disabled={busy} onClick={() => void start()}>
              {t("start")}
            </Button>
          </>
        )}

        {status && step.kind === "idle" && status.enabled && (
          <>
            <p className="font-medium">
              {status.confirmedAt
                ? t("enabledSince", { date: formatDay(status.confirmedAt, i18n.language) })
                : t("enabled")}
            </p>
            <p>{t("remaining", { count: status.recoveryCodesRemaining ?? 0 })}</p>
            <div className="flex flex-wrap gap-3">
              <Button variant="outline" className="min-h-11" onClick={() => open({ kind: "regenerate" })}>
                {t("regenerate")}
              </Button>
              <Button variant="destructive" className="min-h-11" onClick={() => open({ kind: "disable" })}>
                {t("disable")}
              </Button>
            </div>
          </>
        )}

        {step.kind === "setup" && (
          <TotpEnrollment
            otpauthUri={step.otpauthUri}
            secret={step.secret}
            busy={busy}
            labels={{
              scan: t("scan"),
              qr: t("qrLabel"),
              manual: t("manual"),
              code: t("codeLabel"),
              submit: t("confirm"),
            }}
            onSubmit={confirm}
          />
        )}

        {step.kind === "codes" && (
          <>
            <h3 className="font-medium">{t("codesTitle")}</h3>
            <RecoveryCodeList
              codes={step.codes}
              labels={{ list: t("codesTitle"), hint: t("codesHint"), saved: t("codesSaved") }}
              onSaved={() => {
                const activated = !status?.enabled
                setStep({ kind: "idle" })
                void load().then(() => activated && setNotice("activated"))
              }}
            />
          </>
        )}

        {step.kind === "regenerate" && <RegenerateForm busy={busy} onSubmit={regenerate} />}

        {step.kind === "disable" && (
          <>
            <p>{t("disableHint")}</p>
            <SecondFactorForm
              labels={{
                code: translate("common.secondFactor.codeLabel"),
                recovery: translate("common.secondFactor.recoveryLabel"),
                submit: t("disableSubmit"),
                useRecovery: translate("common.secondFactor.useRecovery"),
                useApp: translate("common.secondFactor.useApp"),
              }}
              onSubmit={async (proof) => {
                setNotice(null)
                try {
                  await disableTwoStep(proof)
                } catch (error) {
                  // Le formulaire affiche les codes refusés ; le reste se traite ici.
                  if (codeOf(error) !== "mfa.invalid-code" && codeOf(error) !== "mfa.locked") refused(error)
                  throw error
                }
              }}
              onVerified={async () => {
                setStep({ kind: "idle" })
                await load()
                setNotice("deactivated")
              }}
              errorMessage={(error) => (codeOf(error) === STALE ? "" : message(error))}
              isLocked={(error) => codeOf(error) === "mfa.locked"}
            />
          </>
        )}

        {(step.kind === "setup" || step.kind === "regenerate" || step.kind === "disable") && (
          <Button variant="outline" className="min-h-11" disabled={busy} onClick={() => open({ kind: "idle" })}>
            {t("cancel")}
          </Button>
        )}

        <p ref={announce} role="status" tabIndex={-1} className="font-medium">
          {notice ? t(notice) : ""}
        </p>
        {!!failure && (
          <p role="alert" className="text-danger">
            {message(failure)}
          </p>
        )}
      </CardContent>
      {reauth && (
        <ReauthDialog
          onVerified={() => {
            setReauth(null)
            reauth.resume()
          }}
          onCancel={() => setReauth(null)}
        />
      )}
    </Card>
  )
}

/** Les nouveaux codes de secours exigent un code de l'application, pas un code de secours. */
function RegenerateForm({ busy, onSubmit }: { busy: boolean; onSubmit: (code: string) => Promise<unknown> }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.security.twoStep" })
  const [code, setCode] = useState("")
  return (
    <form
      noValidate
      className="flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (code.length === 6 && !busy) void onSubmit(code).finally(() => setCode(""))
      }}
    >
      <p>{t("regenerateHint")}</p>
      <Field>
        <FieldLabel htmlFor="regenerate-code">{t("codeLabel")}</FieldLabel>
        <Input
          id="regenerate-code"
          className="min-h-11 text-base"
          autoFocus
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          value={code}
          onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
        />
      </Field>
      <Button type="submit" className="min-h-11" disabled={code.length !== 6 || busy}>
        {t("regenerateSubmit")}
      </Button>
    </form>
  )
}
