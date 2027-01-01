import { HeaderMenu } from "@butiki/ui/components/header-menu"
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
] as const

/** Ce qui concerne la personne, et non la boutique : à côté de la langue et de la déconnexion. */
const ACCOUNT_NAV = [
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
  const link = "inline-flex min-h-11 items-center text-sm text-muted-foreground hover:text-foreground"
  const links = (entries: typeof NAV | typeof ACCOUNT_NAV) =>
    entries
      .filter(([to]) => mayOpen(access, to))
      .map(([to, label]) => (
        <Link key={to} to={to} className={link}>
          {t(label)}
        </Link>
      ))
  return (
    <div className="min-h-svh bg-background text-foreground">
      <header className="border-b border-border/60 bg-card">
        <div className="mx-auto flex min-h-14 max-w-5xl flex-wrap items-center gap-x-4 px-4 py-1">
          <Link to="/" aria-label={t("common.homeLink")}>
            <Logo className="h-6" />
          </Link>
          <HeaderMenu label={t("common.menu")}>
            <nav className="grid grid-cols-2 gap-x-4 lg:order-2 lg:flex lg:w-full lg:flex-wrap lg:gap-x-3">
              {links(NAV)}
            </nav>
            <div className="flex flex-wrap items-center gap-x-4 border-t border-border/60 pt-2 lg:order-1 lg:ml-auto lg:border-0 lg:pt-0">
              {links(ACCOUNT_NAV)}
              {access && <ShopSwitch current={access.shopId} />}
              <LanguageSwitch />
              {access && (
                <button type="button" onClick={leave} className={link}>
                  {t("backoffice.header.signOut")}
                </button>
              )}
              {access === null && (
                <Link to="/connexion" className={link}>
                  {t("backoffice.header.signIn")}
                </Link>
              )}
            </div>
          </HeaderMenu>
        </div>
      </header>
      <OfflineBanner />
      <SubscriptionNotice />
      <main className="mx-auto max-w-5xl px-4 py-10">
        {/* Rien avant de connaître les droits : une page fermée à un employé appellerait l'API pour un refus. */}
        {access !== undefined && <Outlet />}
      </main>
    </div>
  )
}
