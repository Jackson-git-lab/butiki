import { useEffect, useState } from "react"
import { currentAccount } from "../onboarding/shop-api"

export type Permission = "ORDERS" | "CATALOG" | "CUSTOMERS" | "DELIVERY" | "PROMOTIONS" | "STATS"

export type Access = {
  /** Employé de la boutique du jeton : son menu suit ses permissions. */
  staff: boolean
  permissions: string[]
  shopId?: string
}

/**
 * Ce que le compte peut ouvrir, pour l'affichage seulement : l'API décide. `undefined` tant que la réponse n'est pas
 * là, `null` sans session ou si elle ne vient pas ; le menu reste alors complet.
 */
export function useAccess() {
  const [access, setAccess] = useState<Access | null>()
  useEffect(() => {
    let active = true
    currentAccount()
      .then((me) => {
        if (!active) return
        if (!me) return setAccess(null)
        const roles: string[] = me.roles ?? []
        setAccess({
          staff: roles.includes("SHOP_STAFF") && !roles.includes("SHOP_OWNER"),
          permissions: me.shopPermissions ?? [],
          shopId: me.shopId,
        })
      })
      .catch(() => active && setAccess(null))
    return () => {
      active = false
    }
  }, [])
  return access
}

/** Pages ouvertes à un employé : la permission qu'elles demandent, ou aucune. */
const STAFF_PAGES: [path: string, permission: Permission | null][] = [
  ["/commandes", "ORDERS"],
  ["/produits", "CATALOG"],
  ["/clients", "CUSTOMERS"],
  ["/messages", "CUSTOMERS"],
  ["/livraison", "DELIVERY"],
  ["/codes-promo", "PROMOTIONS"],
  ["/statistiques", "STATS"],
  ["/partager", null],
  ["/securite", null],
  ["/compte", null],
]

/** La page est-elle proposée à ce compte ? Le propriétaire voit tout. */
export function mayOpen(access: Access | null | undefined, pathname: string) {
  if (!access?.staff) return true
  if (pathname === "/") return access.permissions.includes("STATS")
  // L'import de produits reste au propriétaire.
  if (pathname.startsWith("/produits/import")) return false
  const page = STAFF_PAGES.find(([path]) => pathname === path || pathname.startsWith(`${path}/`))
  return !!page && (page[1] === null || access.permissions.includes(page[1]))
}

/** Première page d'un employé, quand l'accueil ne lui est pas ouvert. */
export const firstPage = (access: Access) =>
  STAFF_PAGES.find(([, permission]) => permission === null || access.permissions.includes(permission))![0]
