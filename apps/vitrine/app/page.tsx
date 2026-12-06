import { Logo } from "@butiki/ui/components/logo"
import { Button } from "@butiki/ui/components/ui/button"

/** Accueil d'une boutique. Le catalogue sera chargé côté serveur depuis l'API Commerce. */
export default function HomePage() {
  return (
    <main className="mx-auto flex min-h-svh max-w-2xl flex-col items-start justify-center gap-6 px-6">
      <Logo className="h-7" />
      <h1 className="text-4xl font-semibold tracking-tight text-balance">Cette boutique ouvre bientôt</h1>
      <p className="text-lg text-muted-foreground">
        Le commerçant prépare ses produits. Revenez dans quelques jours pour découvrir la boutique.
      </p>
      <Button asChild size="lg">
        <a href="https://butiki.ci">Créer ma boutique avec Butiki</a>
      </Button>
    </main>
  )
}
