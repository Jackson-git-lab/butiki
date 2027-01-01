import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"
import type { Target } from "./ad-dialog"

/** Les 100 produits en vente les plus récents, proposés comme cible d'une publicité. */
export async function listTargetProducts(shopId: string): Promise<Target[]> {
  const page = await call(() =>
    withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/products", {
        params: { path: { shopId }, query: { status: "ACTIVE", page: 0, size: 100 } },
      }),
    ),
  )
  return (page.items ?? []).map((p) => ({ id: p.id!, name: p.name! }))
}
