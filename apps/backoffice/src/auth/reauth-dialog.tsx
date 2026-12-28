import { Button } from "@butiki/ui/components/ui/button"
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogTitle } from "@butiki/ui/components/ui/dialog"
import { Field, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { useNavigate } from "react-router"
import { AuthError, hasSecondFactor, signOut, verifySecondFactor } from "./auth-api"
import { failureMessage } from "./messages"

type Props = { onVerified: () => void; onCancel: () => void }

/**
 * Une action sensible a été refusée faute d'authentification récente. Avec la validation en deux étapes, on saisit
 * un code et l'action reprend ; sans elle, il faut se reconnecter.
 */
export function ReauthDialog({ onVerified, onCancel }: Props) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [secondFactor, setSecondFactor] = useState<boolean>()
  const [recovery, setRecovery] = useState(false)
  const [value, setValue] = useState("")
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    let active = true
    void hasSecondFactor().then((enabled) => active && setSecondFactor(enabled))
    return () => {
      active = false
    }
  }, [])

  const complete = recovery ? value.trim().length >= 8 : value.length === 6

  async function run(action: () => Promise<unknown>, then: () => void) {
    setBusy(true)
    setError(null)
    try {
      await action()
      then()
    } catch (e) {
      if (!(e instanceof AuthError)) throw e
      setValue("")
      setError(failureMessage(e.failure, t))
      setBusy(false)
    }
  }

  const verify = () =>
    run(() => verifySecondFactor(recovery ? { recoveryCode: value.trim() } : { code: value }), onVerified)
  const reconnect = () => run(signOut, () => void navigate("/connexion"))

  return (
    <Dialog open onOpenChange={(open) => !open && !busy && onCancel()}>
      <DialogContent className="sm:max-w-md">
        <DialogTitle>{t("backoffice.auth.reauth.title")}</DialogTitle>
        <DialogDescription>
          {secondFactor === undefined
            ? t("backoffice.auth.reauth.loading")
            : t(secondFactor ? "backoffice.auth.reauth.code" : "backoffice.auth.reauth.signInAgain")}
        </DialogDescription>
        <form
          noValidate
          className="flex flex-col gap-3"
          onSubmit={(e) => {
            e.preventDefault()
            if (busy || secondFactor === undefined) return
            if (!secondFactor) void reconnect()
            else if (complete) void verify()
          }}
        >
          {secondFactor && (
            <>
              <Field data-invalid={!!error || undefined}>
                <FieldLabel htmlFor="reauth-code">
                  {t(recovery ? "backoffice.auth.reauth.recoveryLabel" : "backoffice.auth.code.label")}
                </FieldLabel>
                <Input
                  // La clé vide le champ et lui rend le focus quand on change de moyen.
                  key={String(recovery)}
                  id="reauth-code"
                  className="min-h-11"
                  autoFocus
                  autoComplete={recovery ? "off" : "one-time-code"}
                  inputMode={recovery ? "text" : "numeric"}
                  maxLength={recovery ? 32 : 6}
                  value={value}
                  onChange={(e) => setValue(recovery ? e.target.value : e.target.value.replace(/\D/g, ""))}
                  aria-invalid={!!error || undefined}
                />
                {error && <FieldError>{error}</FieldError>}
              </Field>
              <Button
                type="button"
                variant="link"
                className="min-h-11"
                onClick={() => {
                  setRecovery(!recovery)
                  setValue("")
                  setError(null)
                }}
              >
                {t(recovery ? "backoffice.auth.reauth.useApp" : "backoffice.auth.reauth.useRecovery")}
              </Button>
            </>
          )}
          {!secondFactor && error && (
            <p role="alert" className="text-sm text-danger">
              {error}
            </p>
          )}
          <DialogFooter>
            <Button type="button" variant="outline" className="min-h-11" disabled={busy} onClick={onCancel}>
              {t("backoffice.auth.reauth.cancel")}
            </Button>
            {secondFactor !== undefined && (
              <Button type="submit" className="min-h-11" disabled={busy || (secondFactor && !complete)}>
                {t(secondFactor ? "backoffice.auth.reauth.verify" : "backoffice.auth.reauth.reconnect")}
              </Button>
            )}
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
