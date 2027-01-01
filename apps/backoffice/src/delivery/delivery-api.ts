import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Delivery = components["schemas"]["DeliveryResponse"]
export type Zone = components["schemas"]["Zone"]
export type ZoneRequest = components["schemas"]["ZoneRequest"]
export type DeliveryOptions = components["schemas"]["DeliveryOptionsRequest"]

const forShop = (shopId: string) => ({ params: { path: { shopId } } })

export function getDelivery(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/delivery", forShop(shopId))))
}

export function saveOptions(shopId: string, body: DeliveryOptions) {
  return call(() =>
    withRefresh(() => api.commerce.PUT("/shops/{shopId}/delivery/options", { ...forShop(shopId), body })),
  )
}

export function createZone(shopId: string, body: ZoneRequest) {
  return call(() =>
    withRefresh(() => api.commerce.POST("/shops/{shopId}/delivery/zones", { ...forShop(shopId), body })),
  )
}

export function updateZone(shopId: string, zoneId: string, body: ZoneRequest) {
  return call(() =>
    withRefresh(() =>
      api.commerce.PUT("/shops/{shopId}/delivery/zones/{zoneId}", { params: { path: { shopId, zoneId } }, body }),
    ),
  )
}

/** Supprime une zone ; l'API répond 204 sans corps. */
export async function deleteZone(shopId: string, zoneId: string) {
  await call(async () => {
    const result = await withRefresh(() =>
      api.commerce.DELETE("/shops/{shopId}/delivery/zones/{zoneId}", { params: { path: { shopId, zoneId } } }),
    )
    return { ...result, data: result.response.ok ? true : undefined }
  })
}

export type PickupPoint = components["schemas"]["PickupPointResponse"]
export type PickupPointRequest = components["schemas"]["PickupPointRequest"]

export function listPickupPoints(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/delivery/pickup-points", forShop(shopId))))
}

export function createPickupPoint(shopId: string, body: PickupPointRequest) {
  return call(() =>
    withRefresh(() => api.commerce.POST("/shops/{shopId}/delivery/pickup-points", { ...forShop(shopId), body })),
  )
}

export function updatePickupPoint(shopId: string, pointId: string, body: PickupPointRequest) {
  return call(() =>
    withRefresh(() =>
      api.commerce.PUT("/shops/{shopId}/delivery/pickup-points/{pointId}", {
        params: { path: { shopId, pointId } },
        body,
      }),
    ),
  )
}

export async function deletePickupPoint(shopId: string, pointId: string) {
  await call(async () => {
    const result = await withRefresh(() =>
      api.commerce.DELETE("/shops/{shopId}/delivery/pickup-points/{pointId}", {
        params: { path: { shopId, pointId } },
      }),
    )
    return { ...result, data: result.response.ok ? true : undefined }
  })
}

/** Communes saisies séparées par des virgules, sans vides. */
export function splitAreas(input: string) {
  return input
    .split(",")
    .map((area) => area.trim().replace(/\s+/g, " "))
    .filter(Boolean)
}

/** Même comparaison que l'API : sans casse, accents, tirets ni apostrophes. */
export function areaKey(area: string) {
  return area.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replace(/[-'’]/g, " ").replace(/\s+/g, " ").trim()
}
