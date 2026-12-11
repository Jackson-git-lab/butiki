import { Logo } from "@butiki/ui/components/logo"
import { Button } from "@butiki/ui/components/ui/button"
import { useTranslations } from "next-intl"

/** Accueil d'une boutique. Le catalogue sera chargé côté serveur depuis l'API Commerce. */
export default function HomePage() {
  const t = useTranslations("vitrine.home")
  return (
    <main className="mx-auto flex min-h-svh max-w-2xl flex-col items-start justify-center gap-6 px-6">
      <Logo className="h-7" />
      <h1 className="text-4xl font-semibold tracking-tight text-balance">{t("title")}</h1>
      <p className="text-lg text-muted-foreground">{t("description")}</p>
      <Button asChild size="lg">
        <a href="https://butiki.ci">{t("cta")}</a>
      </Button>
    </main>
  )
}
