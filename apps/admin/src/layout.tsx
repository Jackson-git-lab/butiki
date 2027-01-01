import { HeaderMenu } from "@butiki/ui/components/header-menu"
import { Logo } from "@butiki/ui/components/logo"
import { useTranslation } from "react-i18next"
import { NavLink, Outlet } from "react-router"
import { SignOutButton } from "./auth/auth-screen"
import { useIsAdmin } from "./auth/role"

export function Layout() {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="border-b border-border/60 bg-card">
        <div className="mx-auto flex min-h-14 max-w-6xl flex-wrap items-center gap-x-3 px-4 py-1">
          <Logo className="h-6" />
          <span className="text-sm text-muted-foreground">{t("admin.header.section")}</span>
          <HeaderMenu label={t("common.menu")}>
            <nav
              aria-label={t("admin.header.navigation")}
              className="grid grid-cols-2 gap-x-1 lg:order-2 lg:flex lg:w-full lg:flex-wrap"
            >
              <NavLink
                to="/"
                end
                className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
              >
                {t("admin.nav.home")}
              </NavLink>
              <NavLink
                to="/recherche"
                className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
              >
                {t("admin.nav.search")}
              </NavLink>
              <NavLink
                to="/moderation"
                className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
              >
                {t("admin.nav.moderation")}
              </NavLink>
              <NavLink
                to="/verifications"
                className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
              >
                {t("admin.nav.verifications")}
              </NavLink>
              <NavLink
                to="/signaux"
                className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
              >
                {t("admin.nav.risk")}
              </NavLink>
              <NavLink
                to="/paiements"
                className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
              >
                {t("admin.nav.payments")}
              </NavLink>
              <NavLink
                to="/offres"
                className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
              >
                {t("admin.nav.plans")}
              </NavLink>
              {isAdmin && (
                <>
                  <NavLink
                    to="/journal"
                    className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
                  >
                    {t("admin.nav.journal")}
                  </NavLink>
                  <NavLink
                    to="/equipe"
                    className="inline-flex min-h-11 items-center px-3 text-sm font-medium underline-offset-4 aria-[current=page]:underline"
                  >
                    {t("admin.nav.team")}
                  </NavLink>
                </>
              )}
            </nav>
            <div className="flex flex-wrap items-center gap-2 lg:order-1 lg:ml-auto">
              <SignOutButton />
            </div>
          </HeaderMenu>
        </div>
      </header>
      <main className="mx-auto min-w-0 max-w-6xl px-4 py-10">
        <Outlet />
      </main>
    </div>
  )
}
