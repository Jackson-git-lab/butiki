import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { formatDay } from "../subscription/dates"
import { getClosure, type Closure } from "./closure-api"

/** Boutique fermée : la date d'effacement, et l'argent qui reste à solder depuis les paiements. */
export function ClosedCard({ shopId }: { shopId: string }) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.settings.closed" })
  const [closure, setClosure] = useState<Closure | "error">()

  useEffect(() => {
    let active = true
    getClosure(shopId)
      .then((value) => active && setClosure(value))
      .catch(() => active && setClosure("error"))
    return () => {
      active = false
    }
  }, [shopId])

  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex flex-wrap items-center gap-2">
          {t("title")}
          <Badge variant="warning">{t("badge")}</Badge>
        </CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col items-start gap-3 text-sm">
        {closure === "error" && (
          <p role="alert" className="text-danger">
            {t("unavailable")}
          </p>
        )}
        {closure && closure !== "error" && (
          <>
            <p>{closure.purged ? t("purged") : t("purgeAt", { date: formatDay(closure.purgeAt, i18n.language) })}</p>
            {!closure.paymentsSettled && <p>{t("moneyPending")}</p>}
          </>
        )}
        <Button asChild variant="outline" className="min-h-11">
          <Link to="/paiements">{t("payments")}</Link>
        </Button>
      </CardContent>
    </Card>
  )
}
