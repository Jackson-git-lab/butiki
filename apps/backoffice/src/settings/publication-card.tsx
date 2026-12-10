import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { AuthError } from "../auth/auth-api"
import { publish, unpublish, type Shop } from "./settings-api"

/** Publier ou dépublier la boutique. Publier est refusé tant que les informations légales manquent. */
export function PublicationCard({ shop, onChange }: { shop: Shop; onChange: (shop: Shop) => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.settings" })
  const [busy, setBusy] = useState(false)
  const published = shop.status === "PUBLISHED"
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
            : t("errors.generic"),
      )
    } finally {
      setBusy(false)
    }
  }

  const description = blocked
    ? t("publication.suspended")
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
          <Badge variant={published ? "success" : "neutral"}>
            {t(published ? "publication.statusPublished" : "publication.statusDraft")}
          </Badge>
        </CardTitle>
        <CardDescription>{description}</CardDescription>
      </CardHeader>
      {!blocked && (
        <CardContent>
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
