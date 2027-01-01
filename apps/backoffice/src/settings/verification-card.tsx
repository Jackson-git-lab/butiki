import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import type { Shop } from "./settings-api"
import { loadVerification, type DisplayedState } from "./verification-api"

type Loaded = { state: DisplayedState; badge: boolean }

/** Où en est la vérification du vendeur par Jèko ; relue quand la boutique change (nom du vendeur compris). */
export function VerificationCard({ shop }: { shop: Shop }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.settings.verification" })
  const [result, setResult] = useState<Loaded | "error" | null>(null)

  useEffect(() => {
    let active = true
    loadVerification(shop.id!)
      .then((loaded) => active && setResult(loaded))
      .catch(() => active && setResult("error"))
    return () => {
      active = false
    }
  }, [shop])

  const loaded = result !== "error" ? result : null
  const hint = loaded?.state === "VERIFIED" && !loaded.badge ? "NAME_MISSING" : loaded?.state

  return (
    <Card>
      <CardHeader>
        <CardTitle>{t("title")}</CardTitle>
        <CardDescription>{t("description")}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col items-start gap-2">
        {result === null && <p className="text-sm text-muted-foreground">{t("loading")}</p>}
        {result === "error" && (
          <p role="alert" className="text-sm text-danger">
            {t("error")}
          </p>
        )}
        {loaded && (
          <>
            <p className="font-semibold">{t(`state.${loaded.state}`)}</p>
            <p className="text-sm text-muted-foreground">{t(`hint.${hint!}`)}</p>
            {(loaded.state === "NOT_VERIFIED" || loaded.state === "REFUSED") && (
              <Button asChild variant="outline" className="min-h-11">
                <Link to="/paiements">{t("payments")}</Link>
              </Button>
            )}
          </>
        )}
      </CardContent>
    </Card>
  )
}
