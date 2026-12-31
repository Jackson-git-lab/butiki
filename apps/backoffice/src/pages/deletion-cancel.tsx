import { Button } from "@butiki/ui/components/ui/button"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, useLocation } from "react-router"
import { cancelDeletionByLink, codeOf, deletionError } from "../account/deletion-api"
import { AuthLayout } from "../auth/auth-layout"

type Failure = "unknown" | "started" | "offline" | "unavailable"

function failureOf(error: unknown): Failure {
  if (codeOf(error) === "privacy.unknown-link") return "unknown"
  const reason = deletionError(error)
  return reason === "started" || reason === "offline" ? reason : "unavailable"
}

/**
 * Lien reçu avec la demande de suppression : /annuler-suppression#jeton. Le jeton est dans le fragment, qui ne part
 * pas vers le serveur ; l'annulation demande un geste, car ouvrir le lien (ou son aperçu) ne suffit pas.
 */
export function DeletionCancelPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.deletionCancel" })
  const token = useLocation().hash.slice(1)
  const [busy, setBusy] = useState(false)
  const [done, setDone] = useState(false)
  const [failure, setFailure] = useState<Failure | null>(null)
  const message = useRef<HTMLParagraphElement>(null)

  useEffect(() => {
    if (done || failure) message.current?.focus()
  }, [done, failure])

  async function cancel() {
    setBusy(true)
    setFailure(null)
    try {
      await cancelDeletionByLink(token)
      setDone(true)
    } catch (error) {
      setFailure(failureOf(error))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title={t("title")}>
      <div className="flex flex-col gap-3">
        {done ? (
          <p ref={message} role="status" tabIndex={-1}>
            {t("done")}
          </p>
        ) : token ? (
          <>
            <p>{t("description")}</p>
            <Button size="xl" className="w-full" disabled={busy} onClick={() => void cancel()}>
              {t(busy ? "sending" : "action")}
            </Button>
          </>
        ) : (
          <p role="alert">{t("missing")}</p>
        )}
        {failure && (
          <p ref={message} role="alert" tabIndex={-1} className="text-sm text-danger">
            {t(failure)}
          </p>
        )}
        <Link to="/connexion" className="inline-flex min-h-11 items-center self-center text-sm underline">
          {t("signIn")}
        </Link>
      </div>
    </AuthLayout>
  )
}
