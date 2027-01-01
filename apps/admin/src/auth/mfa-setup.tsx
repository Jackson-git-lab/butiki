import { RecoveryCodeList, TotpEnrollment } from "@butiki/ui/components/totp-setup"
import { Button } from "@butiki/ui/components/ui/button"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { confirmSetup, startSetup } from "./auth-api"
import { AuthScreen, Failure, SignOutButton } from "./auth-screen"
import { isProblem } from "./messages"
import { useReloadSession } from "./session"

/**
 * Première activation de la validation en deux étapes. Le secret et les codes de secours restent dans l'état de
 * l'écran : ils ne passent ni par le cache des requêtes ni par le stockage du navigateur.
 */
export function MfaSetup() {
  const { t } = useTranslation(undefined, { keyPrefix: "admin.auth.setup" })
  const reload = useReloadSession()
  const [setup, setSetup] = useState<{ secret: string; otpauthUri: string } | null>(null)
  const [codes, setCodes] = useState<string[] | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [busy, setBusy] = useState(false)

  async function run(action: () => Promise<void>) {
    if (busy) return
    setBusy(true)
    setError(null)
    try {
      await action()
    } catch (e) {
      // Activée entre-temps, ou session à compléter : l'état de la session dit quoi montrer.
      if (isProblem(e, "mfa.already-enabled") || isProblem(e, "mfa.required")) void reload()
      if (isProblem(e, "mfa.setup-expired")) setSetup(null)
      setError(e)
    } finally {
      setBusy(false)
    }
  }

  const start = () =>
    run(async () => {
      const data = await startSetup()
      setSetup({ secret: data.secret!, otpauthUri: data.otpauthUri! })
    })

  const confirm = (code: string) =>
    run(async () => {
      const data = await confirmSetup(code)
      setCodes(data.recoveryCodes!)
      setSetup(null)
    })

  if (codes) {
    return (
      <AuthScreen title={t("codesTitle")}>
        <RecoveryCodeList
          codes={codes}
          labels={{ list: t("codesTitle"), hint: t("codesHint"), saved: t("codesSaved") }}
          onSaved={() => void reload()}
        />
      </AuthScreen>
    )
  }

  // L'activation demande une connexion de moins de 10 minutes : sans second facteur, il faut se reconnecter.
  const stale = isProblem(error, "auth.reauthentication-required")

  return (
    <AuthScreen title={t("title")}>
      <p className="text-sm">{t("intro")}</p>
      {stale ? (
        <p role="alert" className="text-sm font-medium">
          {t("signInAgain")}
        </p>
      ) : (
        error !== null && <Failure error={error} />
      )}
      {!stale && !setup && (
        <Button className="min-h-11" disabled={busy} onClick={() => void start()}>
          {t("start")}
        </Button>
      )}
      {setup && (
        <TotpEnrollment
          otpauthUri={setup.otpauthUri}
          secret={setup.secret}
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
      <SignOutButton />
    </AuthScreen>
  )
}
