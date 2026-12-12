import { useTranslations } from "next-intl"

/** Lien de suivi inconnu, malformé ou d'une autre boutique : un seul message pour tous les cas. */
export default function TrackingNotFound() {
  const t = useTranslations("vitrine.tracking")
  return (
    <div className="mx-auto flex min-h-[50svh] max-w-2xl flex-col justify-center gap-4 px-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("notFoundTitle")}</h1>
      <p className="text-muted-foreground">{t("notFoundDescription")}</p>
      <a href="/produits" className="self-start underline underline-offset-4">
        {t("backToShop")}
      </a>
    </div>
  )
}
