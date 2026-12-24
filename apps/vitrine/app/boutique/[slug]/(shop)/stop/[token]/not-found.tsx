import { getTranslations } from "next-intl/server"

export default async function StopNotFound() {
  const t = await getTranslations("vitrine.unsubscribe")
  return (
    <div className="mx-auto flex min-h-[50svh] w-full max-w-2xl flex-col justify-center gap-4 px-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t("notFoundTitle")}</h1>
      <p className="text-muted-foreground">{t("notFoundDescription")}</p>
    </div>
  )
}
