import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Dashboard = components["schemas"]["DashboardResponse"]

/** Ventes du jour et de la semaine, commandes à traiter et produits en stock bas. */
export function getDashboard(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/dashboard", { params: { path: { shopId } } })))
}
