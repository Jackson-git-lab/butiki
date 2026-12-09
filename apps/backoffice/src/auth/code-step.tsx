import { ArrowLeft01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Button } from "@butiki/ui/components/ui/button"
import { Field, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { AuthError, sendCode, verifyCode, type Channel } from "./auth-api"
import { failureMessage, lockedMessage } from "./messages"

/**
 * Saisie du code à 6 chiffres. Le serveur compte les essais : après 5 codes faux, le numéro ou l'adresse est
 * bloqué (15 min, puis de plus en plus longtemps) et on l'affiche à la place du champ.
 */
export function CodeStep({
  channel,
  address,
  display,
  resendInSeconds,
  onBack,
  onSignedIn,
}: {
  channel: Channel
  /** Ce qui part à l'API : numéro international ou adresse e-mail. */
  address: string
  /** Ce qu'on montre : numéro mis en forme ou adresse. */
  display: string
  resendInSeconds: number
  onBack: () => void
  onSignedIn: (result: { newAccount: boolean }) => void
}) {
  const { t } = useTranslation()
  const [code, setCode] = useState("")
  const [error, setError] = useState<string | null>(null)
  const [locked, setLocked] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [resendIn, setResendIn] = useState(resendInSeconds)

  useEffect(() => {
    if (resendIn <= 0) return
    const timer = window.setTimeout(() => setResendIn((s) => s - 1), 1000)
    return () => window.clearTimeout(timer)
  }, [resendIn])

  function handleFailure(e: unknown) {
    if (!(e instanceof AuthError)) throw e
    const failure = e.failure
    if (failure.kind === "problem" && failure.code === "otp.locked") {
      setLocked(lockedMessage(failure.retryAfterSeconds ?? 15 * 60, t))
      return
    }
    if (failure.kind === "problem" && failure.code === "otp.resend-too-soon" && failure.retryAfterSeconds) {
      setResendIn(failure.retryAfterSeconds)
      return
    }
    setError(failureMessage(failure, t))
  }

  async function submit() {
    if (locked || busy) return
    if (code.length !== 6) {
      setError(t("backoffice.auth.errors.codeLength"))
      return
    }
    setBusy(true)
    try {
      const result = await verifyCode(channel, address, code)
      onSignedIn({ newAccount: result.newAccount ?? false })
    } catch (e) {
      setCode("")
      handleFailure(e)
    } finally {
      setBusy(false)
    }
  }

  async function resend() {
    setError(null)
    try {
      const sent = await sendCode(channel, address)
      setResendIn(sent.resendInSeconds ?? 60)
      toast(t("backoffice.auth.code.resent"))
    } catch (e) {
      handleFailure(e)
    }
  }

  return (
    <form
      noValidate
      className="flex flex-col gap-4"
      onSubmit={(e) => {
        e.preventDefault()
        void submit()
      }}
    >
      <p className="text-[15px] text-muted-foreground">
        {t(channel === "sms" ? "backoffice.auth.code.sentBySms" : "backoffice.auth.code.sentByEmail")}{" "}
        <span className="font-medium text-foreground tabular">{display}</span>.
      </p>
      {locked ? (
        <p role="alert" className="rounded-xl bg-danger-soft px-4 py-3 text-sm text-danger">
          {locked}
        </p>
      ) : (
        <Field data-invalid={!!error || undefined}>
          <FieldLabel htmlFor="auth-code">{t("backoffice.auth.code.label")}</FieldLabel>
          <Input
            id="auth-code"
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            autoFocus
            className="h-14 text-center text-2xl tracking-[0.5em] tabular"
            value={code}
            onChange={(e) => {
              setCode(e.target.value.replace(/\D/g, "").slice(0, 6))
              setError(null)
            }}
            aria-invalid={!!error || undefined}
          />
          {error && <FieldError>{error}</FieldError>}
        </Field>
      )}
      <Button type="submit" size="xl" className="w-full" disabled={!!locked || busy}>
        {t("backoffice.auth.code.submit")}
      </Button>
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 text-sm">
        <Button type="button" variant="link" className="h-auto px-0" onClick={onBack}>
          <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
          {t("backoffice.auth.code.change")}
        </Button>
        {!locked &&
          (resendIn > 0 ? (
            <span className="text-muted-foreground tabular" aria-live="polite">
              {t("backoffice.auth.code.resendIn", { seconds: resendIn })}
            </span>
          ) : (
            <Button type="button" variant="link" className="h-auto px-0" onClick={() => void resend()}>
              {t("backoffice.auth.code.resend")}
            </Button>
          ))}
      </div>
    </form>
  )
}
