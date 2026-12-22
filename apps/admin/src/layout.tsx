import { Logo } from "@butiki/ui/components/logo"
import { useTranslation } from "react-i18next"
import { NavLink, Outlet } from "react-router"

export function Layout() {
  const { t } = useTranslation()
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="border-b border-border/60 bg-card">
        <div className="mx-auto flex h-14 max-w-6xl items-center gap-3 px-4">
          <Logo className="h-6" />
          <span className="text-sm text-muted-foreground">{t("admin.header.section")}</span>
          <nav aria-label={t("admin.header.navigation")} className="ml-6 flex gap-2">
            <NavLink
              to="/"
              end
              className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
            >
              {t("admin.nav.shops")}
            </NavLink>
            <NavLink
              to="/signaux"
              className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
            >
              {t("admin.nav.risk")}
            </NavLink>
          </nav>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-10">
        <Outlet />
      </main>
    </div>
  )
}
