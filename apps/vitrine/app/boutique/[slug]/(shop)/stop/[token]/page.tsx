import { Button } from "@butiki/ui/components/ui/button"
import type { Metadata } from "next"
import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { loadSmsSubscription } from "../../../../../../lib/sms-subscription"
import { stopSmsOffers } from "./actions"

type Props = {
  params: Promise<{ slug: string; token: string }>
  searchParams: Promise<{ echec?: string }>
}

export const dynamic = "force-dynamic"

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.unsubscribe")
  return { title: t("title"), robots: { index: false, follow: false }, referrer: "no-referrer" }
}

/**
 * Lien « STOP » d'une offre par SMS : {slug}.butiki.ci/stop/{jeton}. Le désabonnement demande un geste : ouvrir le
 * lien (ou son aperçu) ne suffit pas. Un formulaire et une action serveur, sans JavaScript propre à la page.
 */
export default async function StopPage({ params, searchParams }: Props) {
  const { slug, token } = await params
  const [subscription, t] = await Promise.all([
    loadSmsSubscription(slug, token),
    getTranslations("vitrine.unsubscribe"),
  ])
  if (!subscription) notFound()
  const shop = subscription.shopName ?? slug
  const failed = subscription.subscribed && (await searchParams).echec !== undefined

  return (
    <div className="mx-auto flex min-h-[50svh] w-full max-w-2xl flex-col justify-center gap-4 px-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {subscription.subscribed ? (
        <form action={stopSmsOffers.bind(null, slug, token)} className="flex flex-col gap-3">
          <p>{t("question", { shop })}</p>
          <p className="text-sm text-muted-foreground">{t("note")}</p>
          <Button type="submit" className="min-h-11 self-start">
            {t("confirm")}
          </Button>
          {failed && (
            <p role="alert" className="text-sm text-danger">
              {t("failed")}
            </p>
          )}
        </form>
      ) : (
        <p role="status">{t("done", { shop })}</p>
      )}
      <a href="/produits" className="self-start underline underline-offset-4">
        {t("backToShop")}
      </a>
    </div>
  )
}
