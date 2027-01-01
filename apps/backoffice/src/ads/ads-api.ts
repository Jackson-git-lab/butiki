import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call, type Result } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Ad = components["schemas"]["AdResponse"]
export type Ads = components["schemas"]["AdsResponse"]
export type AdRequest = components["schemas"]["AdRequest"]
export type AdKind = NonNullable<Ad["kind"]>

export const LIMITS: Record<AdKind, number> = { SLIDE: 5, TILE: 4 }
export const TICKER_MAX = 5
export const MESSAGE_MAX = 70

export function listAds(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/ads", { params: { path: { shopId } } })))
}

export function createAd(shopId: string, body: AdRequest) {
  return call(() => withRefresh(() => api.commerce.POST("/shops/{shopId}/ads", { params: { path: { shopId } }, body })))
}

/** `If-Match` porte la version lue : l'API refuse (ad.conflict) si la publicité a changé. */
export function updateAd(shopId: string, adId: string, version: number, body: AdRequest) {
  return call(() =>
    withRefresh(() =>
      api.commerce.PUT("/shops/{shopId}/ads/{adId}", {
        params: { path: { shopId, adId }, header: { "If-Match": `"${version}"` } },
        body,
      }),
    ),
  )
}

/** L'API répond 204 sans corps. */
export async function deleteAd(shopId: string, adId: string) {
  await call(async () => {
    const result = await withRefresh(() =>
      api.commerce.DELETE("/shops/{shopId}/ads/{adId}", { params: { path: { shopId, adId } } }),
    )
    return { ...result, data: result.response.ok ? true : undefined } as Result<true>
  })
}

export function reorderAds(shopId: string, kind: AdKind, ids: string[]) {
  return call(() =>
    withRefresh(() =>
      api.commerce.PUT("/shops/{shopId}/ads/order", { params: { path: { shopId } }, body: { kind, ids } }),
    ),
  )
}

export function saveAdSettings(shopId: string, ticker: string[], flashSaleEndsAt?: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.PUT("/shops/{shopId}/ads/settings", {
        params: { path: { shopId } },
        body: { ticker, flashSaleEndsAt },
      }),
    ),
  )
}

/** Code de refus de l'API, ou null (réseau, serveur). */
export function problemCode(error: unknown) {
  return error instanceof AuthError && error.failure.kind === "problem" ? error.failure.code : null
}
