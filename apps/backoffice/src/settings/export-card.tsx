import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { ReauthDialog } from "../auth/reauth-dialog"
import { isValidRange } from "../stats/stats-api"
import { downloadExport, saveFile, type ExportFailure, type ExportKind } from "./export-api"

/** Aujourd'hui dans le fuseau du navigateur : le serveur refuse un jour que la boutique n'a pas encore commencé. */
const today = () => new Date().toLocaleDateString("sv-SE")

/** Export comptable : les ventes ou les factures d'abonnement d'une période, en CSV pour un tableur. */
export function ExportCard({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.settings.export" })
  const [range, setRange] = useState(() => ({ from: `${today().slice(0, 8)}01`, to: today() }))
  const [busy, setBusy] = useState<ExportKind | null>(null)
  const [failure, setFailure] = useState<ExportFailure | null>(null)
  // Fichier à redemander une fois l'identité confirmée.
  const [retry, setRetry] = useState<ExportKind | null>(null)
  const valid = isValidRange(range.from, range.to, today())

  async function run(kind: ExportKind) {
    setBusy(kind)
    setFailure(null)
    const result = await downloadExport(shopId, kind, { ...range, lang: i18n.language.startsWith("en") ? "en" : "fr" })
    setBusy(null)
    if (result.kind === "ok") {
      saveFile(result.blob, `${t(`file.${kind}`)}-${range.from}_${range.to}.csv`)
      return
    }
    if (result.message === "errors.reauthentication") setRetry(kind)
    setFailure(result.message)
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col items-start gap-3">
        <div className="flex flex-wrap gap-3">
          {(["from", "to"] as const).map((field) => (
            <label key={field} className="flex flex-col gap-1 text-sm">
              {t(field)}
              <input
                type="date"
                required
                max={today()}
                value={range[field]}
                onChange={(event) => setRange({ ...range, [field]: event.target.value })}
                className="min-h-11 rounded-lg border border-input bg-card px-3"
              />
            </label>
          ))}
        </div>
        {!valid && (
          <p role="alert" className="text-sm text-danger">
            {t("errors.period")}
          </p>
        )}
        <div className="flex flex-wrap gap-2">
          {(["sales", "invoices"] as const).map((kind) => (
            <Button
              key={kind}
              type="button"
              variant="outline"
              className="min-h-11"
              disabled={!valid || busy !== null}
              onClick={() => void run(kind)}
            >
              {t(busy === kind ? "downloading" : `download.${kind}`)}
            </Button>
          ))}
        </div>
        {failure && (
          <p role="alert" className="text-sm text-danger">
            {t(failure)}
          </p>
        )}
        {failure === "errors.plan" && (
          <Button asChild variant="ghost" className="min-h-11 px-0">
            <Link to="/offres">{t("seePlans")}</Link>
          </Button>
        )}
      </CardContent>
      {retry && (
        <ReauthDialog
          onVerified={() => {
            const kind = retry
            setRetry(null)
            void run(kind)
          }}
          onCancel={() => setRetry(null)}
        />
      )}
    </Card>
  )
}
