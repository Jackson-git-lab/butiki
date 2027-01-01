import { Logo } from "@butiki/ui/components/logo"
import { useTranslation } from "react-i18next"
import { Link, Navigate, Outlet, useLocation, useNavigate } from "react-router"
import { signOut } from "./auth/auth-api"
import { LanguageSwitch } from "./language-switch"
import { OfflineBanner } from "./pwa"
import { SubscriptionNotice } from "./subscription/notice"
import { firstPage, mayOpen, useAccess } from "./team/access"
import { ShopSwitch } from "./team/shop-switch"

const NAV = [
  ["/commandes", "backoffice.orders.nav"],
  ["/clients", "backoffice.customers.nav"],
  ["/messages", "backoffice.messages.nav"],
  ["/produits", "backoffice.products.nav"],
  ["/apparence", "backoffice.appearance.nav"],
  ["/partager", "backoffice.share.nav"],
  ["/livraison", "backoffice.delivery.nav"],
  ["/codes-promo", "backoffice.promo.nav"],
  ["/statistiques", "backoffice.stats.nav"],
  ["/paiements", "backoffice.payments.nav"],
  ["/offres", "backoffice.plans.nav"],
  ["/parametres", "backoffice.settings.nav"],
  ["/securite", "backoffice.security.nav"],
  ["/compte", "backoffice.account.nav"],
] as const

export function Layout() {
  const { t } = useTranslation()
  const access = useAccess()
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const leave = () =>
    void signOut()
      .then(() => navigate("/connexion"))
      .catch(() => {})
  // Un employé qui arrive sur une page fermée (l'accueil, par exemple) va sur la première qui lui est ouverte.
  if (access?.staff && !mayOpen(access, pathname)) return <Navigate to={firstPage(access)} replace />
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="border-b border-border/60 bg-card">
        <div className="mx-auto flex min-h-14 max-w-5xl flex-wrap items-center justify-between gap-x-4 gap-y-1 px-4">
          <Link to="/" aria-label={t("common.homeLink")}>
            <Logo className="h-6" />
          </Link>
          <div className="flex flex-wrap items-center gap-x-4">
            {NAV.filter(([to]) => mayOpen(access, to)).map(([to, label]) => (
              <Link
                key={to}
                to={to}
                className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
              >
                {t(label)}
              </Link>
            ))}
            {access && <ShopSwitch current={access.shopId} />}
            <LanguageSwitch />
            {access ? (
              <button
                type="button"
                onClick={leave}
                className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
              >
                {t("backoffice.header.signOut")}
              </button>
            ) : (
              <Link
                to="/connexion"
                className="inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
              >
                {t("backoffice.header.signIn")}
              </Link>
            )}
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
