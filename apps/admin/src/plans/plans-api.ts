import type { CommerceComponents } from "@butiki/api-client"
import { api } from "../api"

type Schemas = CommerceComponents["schemas"]
export type PlanList = Schemas["AdminPlanList"]
export type Plan = Schemas["AdminPlan"]
export type Currency = Schemas["AdminPlanCurrency"]
export type PriceRequest = Schemas["AdminPriceRequest"]

/** Refus de l'API : `code` est celui du corps RFC 9457 (le texte, lui, n'est jamais affiché). */
export class PlansError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
  ) {
    super(code ?? `HTTP ${status}`)
  }
}

function unwrap<T>({ data, error, response }: { data?: T; error?: unknown; response: Response }): T {
  if (!response.ok || !data) {
    const code = (error as { code?: unknown } | undefined)?.code
    throw new PlansError(response.status, typeof code === "string" ? code : undefined)
  }
  return data
}

export const listPlans = async () => unwrap(await api.commerce.GET("/admin/plans"))

export const addPrice = async (code: string, body: PriceRequest) =>
  unwrap(await api.commerce.POST("/admin/plans/{code}/prices", { params: { path: { code } }, body }))

export const setAvailability = async (code: string, active: boolean, reason: string) =>
  unwrap(
    await api.commerce.PUT("/admin/plans/{code}/availability", {
      params: { path: { code } },
      body: { active, reason },
    }),
  )
