import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Stats = components["schemas"]["StatsResponse"]

/** Durées proposées d'un clic, ou deux jours choisis (inclus, `YYYY-MM-DD`, dans le fuseau de la boutique). */
export type Range = { days: 7 | 30 | 90 } | { from: string; to: string }

/** Chiffres de la période choisie, comparés à la période précédente de même durée. */
export function getStats(shopId: string, range: Range) {
  return call(() =>
    withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/stats/overview", { params: { path: { shopId }, query: range } }),
    ),
  )
}

/** Au plus 366 jours, première date avant la seconde, rien dans le futur (aujourd'hui compris). */
export function isValidRange(from: string, to: string, today: string) {
  if (!from || !to || from > to || to > today) return false
  const days = (Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000 + 1
  return days <= 366
}
