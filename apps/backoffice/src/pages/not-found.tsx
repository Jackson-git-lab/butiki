import { Button } from "@butiki/ui/components/ui/button"
import { Link } from "react-router"

export function NotFoundPage() {
  return (
    <div className="flex flex-col items-start gap-4">
      <h1 className="text-3xl font-semibold tracking-tight">Page introuvable</h1>
      <p className="text-muted-foreground">Cette adresse ne correspond à aucune page de votre espace.</p>
      <Button asChild>
        <Link to="/">Retour au tableau de bord</Link>
      </Button>
    </div>
  )
}
