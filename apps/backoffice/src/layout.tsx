import { Logo } from "@butiki/ui/components/logo"
import { Link, Outlet } from "react-router"

export function Layout() {
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="border-b border-border/60 bg-card">
        <div className="mx-auto flex h-14 max-w-5xl items-center justify-between px-4">
          <Link to="/" aria-label="Butiki, accueil">
            <Logo className="h-6" />
          </Link>
          <Link to="/connexion" className="text-sm text-muted-foreground hover:text-foreground">
            Se connecter
          </Link>
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-4 py-10">
        <Outlet />
      </main>
    </div>
  )
}
