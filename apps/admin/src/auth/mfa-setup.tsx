import { Button } from "@butiki/ui/components/ui/button"
import QRCode from "qrcode"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { confirmSetup, startSetup } from "./auth-api"
import { AuthScreen, CONTROL, Failure, SignOutButton } from "./auth-screen"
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
  const [code, setCode] = useState("")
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
      setCode("")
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

  const confirm = () =>
    run(async () => {
      const data = await confirmSetup(code)
      setCodes(data.recoveryCodes!)
      setSetup(null)
    })

  if (codes) {
    return (
      <AuthScreen title={t("codesTitle")}>
        <p className="text-sm">{t("codesHint")}</p>
        <ul aria-label={t("codesTitle")} className="grid grid-cols-2 gap-2 font-mono text-sm select-all">
          {codes.map((value) => (
            <li key={value}>{value}</li>
          ))}
        </ul>
        <Button className="min-h-11" onClick={() => void reload()}>
          {t("codesSaved")}
        </Button>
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
        <form
          className="flex flex-col gap-3"
          onSubmit={(e) => {
            e.preventDefault()
            if (code.length === 6) void confirm()
          }}
        >
          <p className="text-sm">{t("scan")}</p>
          <Qr value={setup.otpauthUri} label={t("qrLabel")} />
          <p className="text-sm">
            {t("manual")} <code className="break-all select-all">{setup.secret}</code>
          </p>
          <label className="flex flex-col gap-1 text-sm font-medium">
            {t("codeLabel")}
            <input
              className={CONTROL}
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
            />
          </label>
          <Button type="submit" className="min-h-11" disabled={code.length !== 6 || busy}>
            {t("confirm")}
          </Button>
        </form>
      )}
      <SignOutButton />
    </AuthScreen>
  )
}

/** QR code généré dans le navigateur : le secret ne part vers aucun service. */
function Qr({ value, label }: { value: string; label: string }) {
  const [svg, setSvg] = useState("")
  useEffect(() => {
    let active = true
    void QRCode.toString(value, { type: "svg", errorCorrectionLevel: "M", margin: 2 }).then(
      (result) => active && setSvg(result),
    )
    return () => {
      active = false
    }
  }, [value])
  return (
    <div
      role="img"
      aria-label={label}
      className="mx-auto size-52 bg-white [&>svg]:size-full"
      dangerouslySetInnerHTML={{ __html: svg }}
    />
  )
}
