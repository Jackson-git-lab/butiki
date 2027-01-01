import { api } from "../api"

export type Moderation = "ACTIVE" | "SUSPENDED" | "BANNED"
export type Publication = "DRAFT" | "PUBLISHED" | "SUSPENDED" | "CLOSED"
export type ModerationAction = "SUSPEND" | "BAN" | "REACTIVATE"

/** Le document OpenAPI marque tous les champs facultatifs : on décrit ici ce que l'API renvoie toujours. */
export type ShopSummary = {
  id: string
  slug: string
  name: string
  country: string
  status: Publication
  paused: boolean
  moderation: Moderation
  moderatedAt?: string
  createdAt: string
}
export type ShopPage = { items: ShopSummary[]; total: number; limit: number; offset: number }
export type ModerationEntry = {
  id: string
  action: ModerationAction
  previousStatus: Moderation
  newStatus: Moderation
  reason: string
  actorAccountId: string
  createdAt: string
}
export type ShopDetail = {
  summary: ShopSummary
  category: string
  template: string
  ownerAccountId: string
  publishedAt?: string
  moderationReason?: string
  history: ModerationEntry[]
  contacts?: { sellerName: string; address: string; email: string; phone: string }
}
export type ShopFilters = {
  q?: string
  moderationStatus?: Moderation
  status?: Publication
  country?: string
  limit: number
  offset: number
}

/** Refus de l'API : `code` est celui du corps RFC 9457 (le texte, lui, n'est jamais affiché). */
export class ShopsError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
  ) {
    super(code ?? `HTTP ${status}`)
  }
}

function code(error: unknown): string | undefined {
  return typeof error === "object" && error !== null && "code" in error
    ? String((error as { code: unknown }).code)
    : undefined
}

export async function listShops(filters: ShopFilters): Promise<ShopPage> {
  const { data, error, response } = await api.commerce.GET("/admin/shops", { params: { query: filters } })
  if (!response.ok || !data) throw new ShopsError(response.status, code(error))
  return data as never
}

export async function getShop(id: string): Promise<ShopDetail> {
  const { data, error, response } = await api.commerce.GET("/admin/shops/{id}", { params: { path: { id } } })
  if (!response.ok || !data) throw new ShopsError(response.status, code(error))
  return data as never
}

export async function moderateShop(id: string, action: ModerationAction, reason: string): Promise<ShopDetail> {
  const { data, error, response } = await api.commerce.POST("/admin/shops/{id}/moderation", {
    params: { path: { id } },
    body: { action, reason },
  })
  if (!response.ok || !data) throw new ShopsError(response.status, code(error))
  return data as never
}
