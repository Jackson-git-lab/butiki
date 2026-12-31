import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { useEffect, useRef, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { DeletionCard } from "../account/deletion-card"
import { collectMyData, exportFailure, type ExportFailure } from "../account/account-api"
import { ReauthDialog } from "../auth/reauth-dialog"
import { downloadJson } from "../customers/customers-api"

/** Compte et données, pour le propriétaire comme pour les employés : télécharger ou supprimer son compte. */
export function AccountPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.account" })
  const [busy, setBusy] = useState(false)
  const [done, setDone] = useState(false)
  const [failure, setFailure] = useState<ExportFailure | null>(null)
  const [reauth, setReauth] = useState(false)
  const alert = useRef<HTMLParagraphElement>(null)

  useEffect(() => {
    if (failure && !reauth) alert.current?.focus()
  }, [failure, reauth])

  async function download() {
    setBusy(true)
    setDone(false)
    setFailure(null)
    try {
      const data = await collectMyData()
      downloadJson(data, `butiki-data-${data.exportedAt.slice(0, 10)}.json`)
      setDone(true)
    } catch (error) {
      const reason = exportFailure(error)
      setFailure(reason)
      setReauth(reason.key === "reauthentication")
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <Card>
        <CardHeader>
          <CardTitle>
            <h2>{t("export.title")}</h2>
          </CardTitle>
          <CardDescription>{t("export.description")}</CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col items-start gap-3">
          <p className="text-sm text-muted-foreground">{t("export.care")}</p>
          <Button className="min-h-11" disabled={busy} onClick={() => void download()}>
            {t(busy ? "export.preparing" : "export.action")}
          </Button>
          <p role="status" className="text-sm">
            {done ? t("export.done") : ""}
          </p>
          {failure && (
            <p ref={alert} role="alert" tabIndex={-1} className="text-sm text-danger">
              {failure.key === "limit" ? t("errors.limit", { hours: failure.hours }) : t(`errors.${failure.key}`)}
            </p>
          )}
          {failure?.key === "signedOut" && (
            <Link to="/connexion" className="inline-flex min-h-11 items-center text-sm underline">
              {t("signIn")}
            </Link>
          )}
        </CardContent>
      </Card>
      <DeletionCard />
      {reauth && (
        <ReauthDialog
          onVerified={() => {
            setReauth(false)
            void download()
          }}
          onCancel={() => setReauth(false)}
        />
      )}
    </div>
  )
}
