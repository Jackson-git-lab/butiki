import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useEffect, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { AuthError } from "../auth/auth-api"
import { getSubscription } from "../subscription/subscription-api"
import { publish, unpublish, type Shop } from "./settings-api"

/** Publier ou dépublier la boutique. Publier est refusé tant que les informations légales manquent. */
export function PublicationCard({ shop, onChange }: { shop: Shop; onChange: (shop: Shop) => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.settings" })
  const [busy, setBusy] = useState(false)
  const published = shop.status === "PUBLISHED"
  const [paused, setPaused] = useState(false)
  const shopId = shop.id
  useEffect(() => {
    // La pause vient de l'abonnement ; si on ne peut pas le lire, on n'affiche simplement pas l'état.
    if (!shopId) return
    let active = true
    getSubscription(shopId)
      .then((sub) => active && setPaused(sub.status === "PAUSED"))
      .catch(() => undefined)
    return () => {
      active = false
    }
  }, [shopId, shop.status])
  const blocked = shop.status === "SUSPENDED" || shop.status === "CLOSED"

  async function toggle() {
    setBusy(true)
    try {
      const updated = await (published ? unpublish(shop.id!) : publish(shop.id!))
      toast.success(t(published ? "publication.unpublishedToast" : "publication.publishedToast"))
      onChange(updated)
    } catch (e) {
      const code = e instanceof AuthError && e.failure.kind === "problem" ? e.failure.code : null
      toast.error(
        code === "shop.legal-incomplete"
          ? t("errors.legalIncomplete")
          : code === "shop.not-publishable"
            ? t("errors.notPublishable")
            : code === "shop.subscription-required"
              ? t("errors.subscriptionRequired")
              : t("errors.generic"),
      )
    } finally {
      setBusy(false)
    }
  }

  const description = blocked
    ? t("publication.suspended")
    : paused
      ? t("publication.paused")
      : published
        ? t("publication.published", { address: `${shop.slug}.butiki.ci` })
        : shop.legalComplete
          ? t("publication.draft")
          : t("publication.needsLegal")

  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex flex-wrap items-center gap-2">
          {t("publication.title")}
          {paused ? (
            <Badge variant="warning">{t("publication.statusPaused")}</Badge>
          ) : (
            <Badge variant={published ? "success" : "neutral"}>
              {t(published ? "publication.statusPublished" : "publication.statusDraft")}
            </Badge>
          )}
        </CardTitle>
        <CardDescription>{description}</CardDescription>
      </CardHeader>
      {!blocked && (
        <CardContent className="flex flex-wrap items-center gap-3">
          {paused && (
            <Button asChild>
              <Link to="/offres">{t("publication.payToReopen")}</Link>
            </Button>
          )}
          <Button
            variant={published ? "outline" : "default"}
            disabled={busy || (!published && !shop.legalComplete)}
            onClick={() => void toggle()}
          >
            {t(published ? "publication.unpublish" : "publication.publish")}
          </Button>
        </CardContent>
      )}
    </Card>
  )
}
