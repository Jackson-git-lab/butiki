import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { formatMoney } from "@butiki/ui/lib/utils"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { formatDay } from "./dates"
import { invoicePdfUrl, listInvoices, type InvoiceSummary } from "./subscription-api"

type State = { kind: "loading" } | { kind: "error" } | { kind: "ready"; invoices: InvoiceSummary[] }

/** Factures d'abonnement, réservées au propriétaire. Une route absente (404) donne une liste vide. */
export function Invoices({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.plans.invoices" })
  const [state, setState] = useState<State>({ kind: "loading" })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    listInvoices(shopId)
      .then((invoices): State => ({ kind: "ready", invoices: invoices ?? [] }))
      .catch((): State => ({ kind: "error" }))
      .then((next) => active && setState(next))
    return () => {
      active = false
    }
  }, [shopId, attempt])

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
      </CardHeader>
      <CardContent>
        {state.kind === "loading" && <p className="text-sm text-muted-foreground">{t("loading")}</p>}
        {state.kind === "error" && (
          <div role="alert" className="flex flex-col items-start gap-2 text-sm">
            <p>{t("error")}</p>
            <Button variant="outline" size="sm" onClick={() => setAttempt((a) => a + 1)}>
              {t("retry")}
            </Button>
          </div>
        )}
        {state.kind === "ready" && state.invoices.length === 0 && (
          <p className="text-sm text-muted-foreground">{t("empty")}</p>
        )}
        {state.kind === "ready" && state.invoices.length > 0 && (
          <ul className="divide-y text-sm">
            {state.invoices.map((invoice) => (
              <li key={invoice.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div className="flex flex-col">
                  <span className="font-medium">{invoice.number}</span>
                  <span className="text-muted-foreground">
                    {formatDay(invoice.periodStart, i18n.language)} – {formatDay(invoice.periodEnd, i18n.language)}
                  </span>
                </div>
                <span className="tabular">{formatMoney(invoice.totalAmount, invoice.currency)}</span>
                {invoice.pdfAvailable ? (
                  <Button asChild variant="outline" size="sm">
                    <a
                      href={invoicePdfUrl(shopId, invoice.id)}
                      download
                      aria-label={t("downloadNumber", { number: invoice.number })}
                    >
                      {t("download")}
                    </a>
                  </Button>
                ) : (
                  <span className="text-muted-foreground">{t("pending")}</span>
                )}
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}
