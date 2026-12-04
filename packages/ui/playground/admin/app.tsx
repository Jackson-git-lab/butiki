import type React from "react"
import {
  Analytics01Icon,
  IdentityCardIcon,
  Invoice01Icon,
  LeftToRightListBulletIcon,
  Search01Icon,
  ShieldUserIcon,
  Store01Icon,
  UserGroupIcon,
  Wallet01Icon,
} from "@hugeicons/core-free-icons"

import { AdminShell, type ShellNavGroup } from "../../src/components/admin-shell"
import { NoticeBar } from "../../src/components/notice-bar"
import { NotFoundPage } from "../pages/todo"
import { adminShops, useAdmin } from "./data"
import { useShopKyc, VerificationsPage } from "./trust"
import {
  AdminDashboard,
  AdminPaymentsPage,
  InternalUsersPage,
  LogPage,
  ModerationPage,
  PlansAdminPage,
  ShopDetailPage,
  ShopsPage,
  SupportSearchPage,
  type Role,
} from "./pages"

/** Adresses de l'administration (#/admin/…) et de la vue support (#/support/…). */
export function adminRoute(path: string, query: string): { title: string; role: Role; current: string; page: React.ReactElement } {
  const role: Role = path.startsWith("/support") ? "support" : "admin"
  const rest = path.replace(/^\/(admin|support)\/?/, "")
  const [section = "", id] = rest.split("/")
  const q = new URLSearchParams(query)
  if (role === "support") {
    if (section === "") return { title: "Rechercher", role, current: "recherche", page: <SupportSearchPage /> }
    if (section === "boutiques" && id) return { title: adminShops.find((s) => s.id === id)?.name ?? "Page introuvable", role, current: "boutiques", page: <ShopDetailPage id={id} role={role} /> }
    if (section === "boutiques") return { title: "Boutiques", role, current: "boutiques", page: <ShopsPage role={role} initial={q.get("statut")} /> }
  } else {
    if (section === "") return { title: "Tableau de bord", role, current: "tableau", page: <AdminDashboard /> }
    if (section === "boutiques" && id) return { title: adminShops.find((s) => s.id === id)?.name ?? "Page introuvable", role, current: "boutiques", page: <ShopDetailPage id={id} role={role} /> }
    if (section === "boutiques") return { title: "Boutiques", role, current: "boutiques", page: <ShopsPage key={query} role={role} initial={q.get("statut")} /> }
    if (section === "verifications") return { title: "Vérifications d’identité", role, current: "verifications", page: <VerificationsPage /> }
    if (section === "moderation") return { title: "Modération", role, current: "moderation", page: <ModerationPage /> }
    if (section === "paiements") return { title: "Paiements", role, current: "paiements", page: <AdminPaymentsPage role={role} /> }
    if (section === "offres") return { title: "Offres et tarifs", role, current: "offres", page: <PlansAdminPage /> }
    if (section === "equipe") return { title: "Utilisateurs internes", role, current: "equipe", page: <InternalUsersPage /> }
    if (section === "journal") return { title: "Journal", role, current: "journal", page: <LogPage /> }
  }
  return { title: "Page introuvable", role, current: "", page: <NotFoundPage /> }
}

export function AdminApp({ route }: { route: ReturnType<typeof adminRoute> }) {
  const a = useAdmin()
  const kycOf = useShopKyc()
  const openReports = a.reports.filter((r) => r.status === "ouvert").length + a.shopReports.filter((r) => r.status === "ouvert").length
  const kycPending = a.shops.filter((s) => kycOf(s) === "examen").length
  const nav: ShellNavGroup[] =
    route.role === "admin"
      ? [
          {
            items: [
              { id: "tableau", label: "Tableau de bord", href: "#/admin", icon: Analytics01Icon, tab: true },
              { id: "boutiques", label: "Boutiques", href: "#/admin/boutiques", icon: Store01Icon, tab: true },
              { id: "moderation", label: "Modération", href: "#/admin/moderation", icon: ShieldUserIcon, badge: openReports, tab: true },
              { id: "verifications", label: "Vérifications", href: "#/admin/verifications", icon: IdentityCardIcon, badge: kycPending },
              { id: "paiements", label: "Paiements", href: "#/admin/paiements", icon: Wallet01Icon },
            ],
          },
          {
            label: "Plateforme",
            items: [
              { id: "offres", label: "Offres et tarifs", href: "#/admin/offres", icon: Invoice01Icon },
              { id: "equipe", label: "Utilisateurs internes", href: "#/admin/equipe", icon: UserGroupIcon },
              { id: "journal", label: "Journal", href: "#/admin/journal", icon: LeftToRightListBulletIcon },
            ],
          },
          {
            label: "Prototype",
            items: [
              { id: "vue-support", label: "Voir comme le support", href: "#/support", icon: Search01Icon },
              { id: "retour", label: "Espace commerçant", href: "#/", icon: Store01Icon },
            ],
          },
        ]
      : [
          {
            items: [
              { id: "recherche", label: "Rechercher", href: "#/support", icon: Search01Icon, tab: true },
              { id: "boutiques", label: "Boutiques", href: "#/support/boutiques", icon: Store01Icon, tab: true },
            ],
          },
          {
            label: "Prototype",
            items: [{ id: "vue-admin", label: "Voir comme l’administrateur", href: "#/admin", icon: Analytics01Icon }],
          },
        ]
  return (
    <AdminShell
      nav={nav}
      navLabel="Menu de l’administration"
      current={route.current}
      shop={{ name: "Butiki", url: route.role === "admin" ? "Administration" : "Support", color: "#3a2fa8" }}
      user={route.role === "admin" ? { name: "Administrateur exemple", initials: "AE" } : { name: "Support exemple 1", initials: "SE" }}
      banner={route.role === "support" ? <NoticeBar>Lecture seule. Le support consulte les boutiques et les commandes, sans aucune action financière.</NoticeBar> : undefined}
    >
      {route.page}
    </AdminShell>
  )
}
