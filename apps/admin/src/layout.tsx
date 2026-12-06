import { Logo } from "@butiki/ui/components/logo"
import { Outlet } from "react-router"

export function Layout() {
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="border-b border-border/60 bg-card">
        <div className="mx-auto flex h-14 max-w-6xl items-center gap-3 px-4">
          <Logo className="h-6" />
          <span className="text-sm text-muted-foreground">Administration</span>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-10">
        <Outlet />
      </main>
    </div>
  )
}
