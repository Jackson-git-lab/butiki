import { Logo } from "@butiki/ui/components/logo"
import { useTranslation } from "react-i18next"
import { Link, Outlet } from "react-router"
import { LanguageSwitch } from "./language-switch"
import { OfflineBanner } from "./pwa"
import { SubscriptionNotice } from "./subscription/notice"

export function Layout() {
  const { t } = useTranslation()
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="border-b border-border/60 bg-card">
        <div className="mx-auto flex min-h-14 max-w-5xl flex-wrap items-center justify-between gap-x-4 gap-y-1 px-4">
          <Link to="/" aria-label={t("common.homeLink")}>
            <Logo className="h-6" />
          </Link>
          <div className="flex flex-wrap items-center gap-x-4">
            <Link
              to="/commandes"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.orders.nav")}
            </Link>
            <Link
              to="/clients"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.customers.nav")}
            </Link>
            <Link
              to="/messages"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.messages.nav")}
            </Link>
            <Link
              to="/produits"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.products.nav")}
            </Link>
            <Link
              to="/apparence"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.appearance.nav")}
            </Link>
            <Link
              to="/partager"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.share.nav")}
            </Link>
            <Link
              to="/livraison"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.delivery.nav")}
            </Link>
            <Link
              to="/codes-promo"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.promo.nav")}
            </Link>
            <Link
              to="/statistiques"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.stats.nav")}
            </Link>
            <Link
              to="/paiements"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.payments.nav")}
            </Link>
            <Link
              to="/offres"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.plans.nav")}
            </Link>
            <Link
              to="/parametres"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.settings.nav")}
            </Link>
            <Link
              to="/compte"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.account.nav")}
            </Link>
            <LanguageSwitch />
            <Link
              to="/connexion"
              className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
            >
              {t("backoffice.header.signIn")}
            </Link>
          </div>
        </div>
      </header>
      <OfflineBanner />
      <SubscriptionNotice />
      <main className="mx-auto max-w-5xl px-4 py-10">
        <Outlet />
      </main>
    </div>
  )
}
