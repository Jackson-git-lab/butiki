import type React from "react"
import { StrictMode, useEffect, useState } from "react"
import { createRoot } from "react-dom/client"
import {
  Analytics01Icon,
  DiscountTagIcon,
  Home01Icon,
  PackageIcon,
  ShoppingBag01Icon,
  Store01Icon,
  UserGroupIcon,
  Wallet01Icon,
  DeliveryTruck01Icon,
  PaintBoardIcon,
  Invoice01Icon,
  LayoutGridIcon,
  ShieldUserIcon,
  Settings02Icon,
  Globe02Icon,
  ShoppingBasket01Icon,
  Message01Icon,
  Clock01Icon,
} from "@hugeicons/core-free-icons"

import "../src/styles/globals.css"
import { AdminShell, type ShellNavGroup, type ShellNotification } from "../src/components/admin-shell"
import { formatFCFA } from "../src/lib/utils"
import { Toaster } from "../src/components/ui/sonner"
import { TooltipProvider } from "../src/components/ui/tooltip"
import { SearchDialog } from "./pages/search"
import { HomePage } from "./pages/home"
import { OrdersPage } from "./pages/orders"
import { OrderDetailPage } from "./pages/order-detail"
import { ProductEditPage } from "./pages/product-new"
import { storefrontRoute } from "./storefront/router"
import { AdminApp, adminRoute } from "./admin/app"
import { ClientsPage } from "./pages/clients"
import { StatsPage } from "./pages/stats"
import { MarketingPage } from "./pages/marketing"
import { AppearancePage } from "./pages/appearance"
import { DeliveryPage } from "./pages/delivery"
import { SettingsPage } from "./pages/settings"
import { OrderNewPage } from "./pages/order-new"
import { LandingPage } from "./pages/landing"
import { HelpArticlePage, HelpCenterPage, helpTitle, LegalPage, PricingPage } from "./pages/site-pages"
import { ComponentsPage } from "./pages/components"
import { ExamplesPage } from "./pages/examples"
import { MessagesPage } from "./pages/messages"
import { DeliverySlipPage, PosterPage } from "./pages/printables"
import { OfflinePage } from "./storefront/errors"
import { ProductsPage } from "./pages/products"
import { NotFoundPage } from "./pages/todo"
import { PlansPage } from "./pages/plans"
import { PaymentsPage } from "./pages/payments"
import { OnboardingPage } from "./pages/onboarding"
import { LoginPage, providerLabel } from "./pages/auth"
import { NoticeBar } from "../src/components/notice-bar"
import { Button } from "../src/components/ui/button"
import { setProto, useProto } from "./store"
import { getCountry } from "../src/lib/countries"
import { startMerchantTranslation, translate } from "./storefront/i18n"
import { TRIAL_DAYS_LEFT } from "./data"
import { LOW_STOCK, orders, products, stats } from "./data"

const nav: ShellNavGroup[] = [
  {
    items: [
      { id: "accueil", label: "Accueil", href: "#/", icon: Home01Icon, tab: true },
      { id: "commandes", label: "Commandes", href: "#/commandes", icon: ShoppingBag01Icon, badge: stats.toHandle, tab: true },
      { id: "produits", label: "Produits", href: "#/produits", icon: PackageIcon, tab: true },
      { id: "clients", label: "Clients", href: "#/clients", icon: UserGroupIcon },
      { id: "statistiques", label: "Statistiques", href: "#/statistiques", icon: Analytics01Icon, tab: true },
      { id: "marketing", label: "Marketing", href: "#/marketing", icon: DiscountTagIcon },
    ],
  },
  {
    label: "Boutique",
    items: [
      { id: "apparence", label: "Apparence", href: "#/apparence", icon: PaintBoardIcon },
      { id: "livraison", label: "Livraison", href: "#/livraison", icon: DeliveryTruck01Icon },
      { id: "paiements", label: "Paiements", href: "#/paiements", icon: Wallet01Icon },
      { id: "messages", label: "Messages", href: "#/messages", icon: Message01Icon },
      { id: "offres", label: "Offre et facturation", href: "#/offres", icon: Invoice01Icon },
      { id: "parametres", label: "Paramètres", href: "#/parametres", icon: Settings02Icon },
    ],
  },
  {
    label: "Prototype",
    items: [
      { id: "site", label: "Site public", href: "#/site", icon: Globe02Icon },
      { id: "bienvenue", label: "Création de boutique", href: "#/bienvenue", icon: Store01Icon },
      { id: "vitrine", label: "Boutique côté client", href: "#/boutique", icon: ShoppingBasket01Icon },
      { id: "admin", label: "Administration Butiki", href: "#/admin", icon: ShieldUserIcon },
      { id: "composants", label: "Composants", href: "#/composants", icon: LayoutGridIcon },
    ],
  },
]

/** Pages annexes du site public. */
function sitePage(path: string): { title: string; page: React.ReactElement } {
  if (path === "/site/tarifs") return { title: "Tarifs", page: <PricingPage /> }
  if (path === "/site/exemples") return { title: "Boutiques d’exemple", page: <ExamplesPage /> }
  if (path === "/site/aide") return { title: "Centre d’aide", page: <HelpCenterPage /> }
  if (path.startsWith("/site/aide/")) return { title: helpTitle(path.split("/")[3] ?? "") ?? "Page introuvable", page: <HelpArticlePage key={path} slug={path.split("/")[3] ?? ""} /> }
  if (path === "/site/cgu") return { title: "Conditions d’utilisation", page: <LegalPage kind="cgu" /> }
  if (path === "/site/confidentialite") return { title: "Politique de confidentialité", page: <LegalPage kind="confidentialite" /> }
  if (path === "/site/mentions") return { title: "Mentions légales", page: <LegalPage kind="mentions" /> }
  return { title: "Page introuvable", page: <HelpArticlePage slug="" /> }
}

function useHashRoute() {
  const [route, setRoute] = useState(() => window.location.hash.slice(1) || "/")
  useEffect(() => {
    const on = () => {
      setRoute(window.location.hash.slice(1) || "/")
      window.scrollTo({ top: 0 })
    }
    window.addEventListener("hashchange", on)
    return () => window.removeEventListener("hashchange", on)
  }, [])
  return route
}

/** Notifications du commerçant, déduites des données (jamais des textes figés sans fondement). */
function useNotifications(proto: ReturnType<typeof useProto>): ShellNotification[] {
  const fresh = orders.filter((o) => o.today)
  const low = products.filter((p) => p.status === "actif" && p.stock > 0 && p.stock <= LOW_STOCK)
  const list: Array<Omit<ShellNotification, "unread">> = [
    ...fresh.map((o) => ({
      id: `o-${o.id}`,
      icon: o.payment === "reussi" ? Wallet01Icon : o.payment === "en_attente" ? Clock01Icon : ShoppingBag01Icon,
      tone: o.payment === "reussi" ? "text-success" : undefined,
      title: o.payment === "reussi" ? `Paiement reçu, commande n°\u00a0${o.id}` : o.payment === "en_attente" ? `Paiement en attente, n°\u00a0${o.id}` : `Nouvelle commande n°\u00a0${o.id}`,
      text: `${o.customer}, ${formatFCFA(o.total)}, ${o.method === "À la livraison" ? "à la livraison" : o.method}.`,
      when: o.time,
      href: `#/commandes/${o.id}`,
    })),
    ...(low.length ? [{ id: "stock", icon: PackageIcon, tone: "text-warning", title: "Stock bas", text: `${low.length} produit${low.length > 1 ? "s" : ""} presque épuisé${low.length > 1 ? "s" : ""}, dont ${low[0]!.name}.`, when: "Aujourd’hui", href: "#/produits" }] : []),
    ...(proto.kyc === "verifiee" ? [{ id: "kyc-ok", icon: ShieldUserIcon, tone: "text-success", title: "Identité vérifiée", text: "Vous pouvez encaisser en ligne. Vos clients voient « Vendeur vérifié par Butiki ».", when: "Aujourd’hui", href: "#/parametres?onglet=securite" }] : []),
    ...(proto.kyc === "refusee" ? [{ id: "kyc-ko", icon: ShieldUserIcon, tone: "text-danger", title: "Identité refusée", text: "Envoyez de nouveaux documents pour réactiver le paiement en ligne.", when: "Aujourd’hui", href: "#/parametres?onglet=securite" }] : []),
    ...(!proto.legal ? [{ id: "legal", icon: Settings02Icon, title: "Informations légales à compléter", text: "Obligatoires pour publier votre boutique (loi n°\u00a02013-546, art.\u00a05).", when: "Hier", href: "#/parametres?onglet=legal" }] : []),
    { id: "device", icon: ShieldUserIcon, title: "Nouvelle connexion", text: "Chrome sur Windows. Si ce n’est pas vous, déconnectez cet appareil.", when: "Hier", href: "#/parametres?onglet=securite" },
    ...(!proto.published ? [{ id: "trial", icon: Clock01Icon, title: `Essai\u00a0: ${TRIAL_DAYS_LEFT}\u00a0jours restants`, text: "Choisissez une offre pour ouvrir votre boutique au public.", when: "Lundi", href: "#/offres" }] : []),
  ]
  return list.map((n) => ({ ...n, unread: !proto.notifRead.includes(n.id) }))
}

function App() {
  const route = useHashRoute()
  const proto = useProto()
  const [search, setSearch] = useState(false)
  const notifs = useNotifications(proto)

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key.toLowerCase() === "k" && (e.metaKey || e.ctrlKey)) {
        e.preventDefault()
        setSearch((s) => !s)
      }
    }
    window.addEventListener("keydown", onKey)
    return () => window.removeEventListener("keydown", onKey)
  }, [])

  const [path = "/", query = ""] = route.split("?")
  const screens: Record<string, [current: string, title: string, page: () => React.ReactElement]> = {
    "/clients": ["clients", "Clients", () => <ClientsPage />],
    "/statistiques": ["statistiques", "Statistiques", () => <StatsPage />],
    "/marketing": ["marketing", "Marketing", () => <MarketingPage />],
    "/apparence": ["apparence", "Apparence", () => <AppearancePage />],
    "/livraison": ["livraison", "Livraison", () => <DeliveryPage />],
    "/parametres": ["parametres", "Paramètres", () => <SettingsPage />],
    "/messages": ["messages", "Messages", () => <MessagesPage />],
    "/commandes/nouvelle": ["commandes", "Créer une commande", () => <OrderNewPage />],
  }
  let store: ReturnType<typeof storefrontRoute> | null = null
  let admin: ReturnType<typeof adminRoute> | null = null
  let current = "accueil"
  let title = "Accueil"
  let page = <HomePage />
  if (path === "/commandes") { current = "commandes"; title = "Commandes"; page = <OrdersPage key={query} initialView={new URLSearchParams(query).get("vue") ?? "toutes"} /> }
  else if (path in screens) { const [c, t, P] = screens[path]!; current = c; title = t; page = P() }
  else if (/^\/commandes\/\w+\/bon$/.test(path)) { title = "Bon de livraison" }
  else if (path === "/affiche") { title = "Affiche QR" }
  else if (path === "/hors-ligne") { title = "Pas de connexion" }
  else if (path.startsWith("/commandes/")) {
    const id = path.split("/")[2] ?? ""
    current = "commandes"
    title = orders.some((o) => o.id === id) ? `Commande n°\u00a0${id}` : "Page introuvable"
    page = <OrderDetailPage id={id} />
  }
  else if (path === "/produits") { current = "produits"; title = "Produits"; page = <ProductsPage /> }
  else if (path === "/produits/nouveau") { current = "produits"; title = "Ajouter un produit"; page = <ProductEditPage /> }
  else if (path.startsWith("/produits/")) {
    const id = path.split("/")[2] ?? ""
    current = "produits"
    title = products.find((p) => p.id === id)?.name ?? "Page introuvable"
    page = <ProductEditPage id={id} />
  }
  else if (path === "/admin" || path.startsWith("/admin/") || path === "/support" || path.startsWith("/support/")) { admin = adminRoute(path, query); title = admin.title }
  else if (path === "/site") { title = "Butiki, votre boutique en ligne" }
  else if (path.startsWith("/site/")) { title = sitePage(path).title }
  else if (path === "/boutique" || path.startsWith("/boutique/")) {
    store = storefrontRoute(path, query, proto.shopName)
    title = store.title
  }
  else if (path === "/bienvenue" || path === "/inscription") { title = "Créer ma boutique" }
  else if (path === "/connexion") { title = "Se connecter" }
  else if (path === "/offres") { current = "offres"; title = "Offre et facturation"; page = <PlansPage /> }
  else if (path === "/paiements") { current = "paiements"; title = "Paiements"; page = <PaymentsPage /> }
  else if (path === "/composants") { current = "composants"; title = "Composants"; page = <ComponentsPage /> }
  else if (path !== "/") { current = ""; title = "Page introuvable"; page = <NotFoundPage /> }

  // Dans la boutique, l'onglet porte le nom du commerçant, pas celui de Butiki.
  const tabTitle = admin ? `${title} · Butiki ${admin.role === "admin" ? "Administration" : "Support"}` : path === "/site" ? title : store ? (title === proto.shopName ? title : `${title} · ${proto.shopName}`) : `${title} · Butiki`
  // Espace commerçant en anglais : langue du pays par défaut, ou celle choisie dans Paramètres.
  const merchantEn = !admin && !store && !path.startsWith("/site") && (proto.adminLang ?? getCountry().lang ?? "fr") === "en"
  useEffect(() => (merchantEn ? startMerchantTranslation() : undefined), [merchantEn])
  useEffect(() => {
    document.title = merchantEn ? translate(title, "merchant") + " · Butiki" : tabTitle
  }, [tabTitle, merchantEn, title])

  if (admin) {
    return (
      <TooltipProvider delayDuration={300}>
        <AdminApp route={admin} />
        <Toaster position="top-center" />
      </TooltipProvider>
    )
  }

  if (path === "/site" || path.startsWith("/site/")) {
    return (
      <TooltipProvider delayDuration={300}>
        {path === "/site" ? <LandingPage section={new URLSearchParams(query).get("section")} /> : sitePage(path).page}
      </TooltipProvider>
    )
  }

  if (store) {
    return (
      <TooltipProvider delayDuration={300}>
        {store.page}
        <Toaster position="top-center" />
      </TooltipProvider>
    )
  }

  // Imprimés : pleine page, sans le cadre de l'administration.
  const slip = path.match(/^\/commandes\/(\w+)\/bon$/)
  if (path === "/hors-ligne") return <OfflinePage />
  if (slip || path === "/affiche") {
    return (
      <TooltipProvider delayDuration={300}>
        {slip ? <DeliverySlipPage id={slip[1]!} /> : <PosterPage />}
        <Toaster position="top-center" />
      </TooltipProvider>
    )
  }

  if (path === "/connexion") {
    return (
      <TooltipProvider delayDuration={300}>
        <LoginPage />
        <Toaster position="top-center" />
      </TooltipProvider>
    )
  }

  // Sans session, l'espace commerçant renvoie vers la connexion (comme Shopify).
  if (!proto.session && path !== "/bienvenue" && path !== "/inscription") {
    window.location.hash = "/connexion"
    return null
  }

  if (path === "/bienvenue" || path === "/inscription") {
    return (
      <TooltipProvider delayDuration={300}>
        <OnboardingPage />
        <Toaster position="top-center" />
      </TooltipProvider>
    )
  }

  return (
    <TooltipProvider delayDuration={300}>
      <AdminShell
        banner={
          proto.published ? undefined : (
            <NoticeBar
              icon={Clock01Icon}
              action={
                current !== "offres" && (
                  <Button asChild size="sm" className="h-8">
                    <a href="#/offres">Choisir une offre</a>
                  </Button>
                )
              }
            >
              <span className="sm:hidden">Essai{"\u00a0"}: {TRIAL_DAYS_LEFT}{"\u00a0"}jours restants</span>
              <span className="hidden sm:inline">
                Essai gratuit{"\u00a0"}: {TRIAL_DAYS_LEFT}{"\u00a0"}jours restants. Votre boutique n’est pas encore visible par vos clients.
              </span>
            </NoticeBar>
          )
        }
        nav={nav}
        current={current}
        shop={{ name: proto.shopName, url: proto.published ? "exemple.butiki.ci" : "Pas encore en ligne", color: proto.shopColor, href: "#/boutique", live: proto.published }}
        user={{
          name: proto.session?.name || "Commerçant exemple",
          initials: (proto.session?.name || "Commerçant exemple").split(" ").map((x) => x[0]).join("").slice(0, 2).toUpperCase(),
          email: proto.session?.email ?? null,
          via: proto.session ? providerLabel(proto.session) : undefined,
        }}
        notifications={{
          items: notifs,
          onOpen: (id) => setProto({ notifRead: [...new Set([...proto.notifRead, id])] }),
          onReadAll: () => setProto({ notifRead: notifs.map((n) => n.id) }),
        }}
        account={{ securityHref: "#/parametres?onglet=securite", onSignOut: () => { setProto({ session: null }); window.location.hash = "/connexion" } }}
        onSearch={() => setSearch(true)}
      >
        {page}
      </AdminShell>
      <SearchDialog open={search} onOpenChange={setSearch} />
      <Toaster position="top-center" />
    </TooltipProvider>
  )
}

/** Changer la langue de l'espace commerçant reconstruit l'écran (retour propre au français). */
function Root() {
  const proto = useProto()
  return <App key={proto.adminLang ?? getCountry().lang ?? "fr"} />
}

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <Root />
  </StrictMode>,
)
