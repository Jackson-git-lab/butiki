import { getTranslations } from "next-intl/server"
import { RetryButton } from "../../../../../components/pwa-client"

export const revalidate = 3600

export function generateStaticParams() {
  return []
}

export async function generateMetadata() {
  const t = await getTranslations("vitrine.offline")
  return { title: t("title"), robots: { index: false, follow: false } }
}

/** Affichée par le service worker quand une page n'est pas disponible sans réseau. */
export default async function OfflinePage() {
  const t = await getTranslations("vitrine.offline")
  return (
    <div className="mx-auto flex w-full max-w-xl flex-col items-start gap-4 px-5 pt-16">
      <h1 className="text-[1.75rem] leading-tight font-semibold tracking-tight">{t("title")}</h1>
      <p className="text-lg text-muted-foreground">{t("description")}</p>
      <div className="flex items-center gap-4">
        <RetryButton>{t("retry")}</RetryButton>
        <a href="/" className="underline underline-offset-4">
          {t("home")}
        </a>
      </div>
    </div>
  )
}
