import { useTranslations } from "next-intl"

/** Boutique pas encore en ligne (ou suspendue) : rien n'est vendu, aucune donnée du commerçant n'est montrée. */
export function ComingSoon({ name }: { name: string }) {
  const t = useTranslations("vitrine.home")
  return (
    <div className="mx-auto flex min-h-[60svh] max-w-2xl flex-col items-start justify-center gap-4 px-6">
      <p className="text-sm font-semibold text-muted-foreground">{name}</p>
      <h1 className="text-4xl font-semibold tracking-tight text-balance">{t("title")}</h1>
      <p className="text-lg text-muted-foreground">{t("description")}</p>
    </div>
  )
}
