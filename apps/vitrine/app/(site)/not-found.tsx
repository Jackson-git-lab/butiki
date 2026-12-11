import { useTranslations } from "next-intl"

export default function NotFound() {
  const t = useTranslations()
  return (
    <main className="mx-auto flex min-h-svh max-w-2xl flex-col justify-center gap-4 px-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("common.notFound")}</h1>
      <p className="text-muted-foreground">{t("vitrine.notFound.description")}</p>
      <a href="/" className="underline underline-offset-4">
        {t("vitrine.notFound.back")}
      </a>
    </main>
  )
}
