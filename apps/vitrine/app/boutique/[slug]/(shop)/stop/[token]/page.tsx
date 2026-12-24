import type { Metadata } from "next"
import { getTranslations } from "next-intl/server"
import { notFound } from "next/navigation"
import { loadSmsSubscription } from "../../../../../../lib/sms-subscription"
import { StopForm } from "./stop-form"

type Props = { params: Promise<{ slug: string; token: string }> }

export const dynamic = "force-dynamic"

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("vitrine.unsubscribe")
  return { title: t("title"), robots: { index: false, follow: false }, referrer: "no-referrer" }
}

/** Lien « STOP » d'une offre par SMS : {slug}.butiki.ci/stop/{jeton}. */
export default async function StopPage({ params }: Props) {
  const { slug, token } = await params
  const [subscription, t] = await Promise.all([
    loadSmsSubscription(slug, token),
    getTranslations("vitrine.unsubscribe"),
  ])
  if (!subscription) notFound()

  return (
    <div className="mx-auto flex min-h-[50svh] w-full max-w-2xl flex-col justify-center gap-4 px-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      <StopForm slug={slug} token={token} shop={subscription.shopName ?? slug} subscribed={subscription.subscribed} />
      <a href="/produits" className="self-start underline underline-offset-4">
        {t("backToShop")}
      </a>
    </div>
  )
}
