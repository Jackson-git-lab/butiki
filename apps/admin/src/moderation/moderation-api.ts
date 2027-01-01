import type { CommerceComponents } from "@butiki/api-client"
import { api } from "../api"

type Schemas = CommerceComponents["schemas"]
export type Report = Schemas["AdminReport"]
export type ReportPage = Schemas["AdminReportPage"]
export type ReportStatus = NonNullable<Report["status"]>
export type Decision = Schemas["ReportDecisionRequest"]["decision"]

export const PAGE_SIZE = 50

/** Refus de l'API : `code` est celui du corps RFC 9457 (le texte, lui, n'est jamais affiché). */
export class ModerationError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
  ) {
    super(code ?? `HTTP ${status}`)
  }
}

function check(error: unknown, response: Response) {
  if (response.ok) return
  const code =
    typeof error === "object" && error !== null && "code" in error
      ? String((error as { code: unknown }).code)
      : undefined
  throw new ModerationError(response.status, code)
}

export async function listReports(status: ReportStatus, offset: number): Promise<ReportPage> {
  const { data, error, response } = await api.commerce.GET("/admin/reports", {
    params: { query: { status, limit: PAGE_SIZE, offset } },
  })
  check(error, response)
  return data!
}

export async function decide(id: string, decision: Decision, reason: string) {
  const { data, error, response } = await api.commerce.POST("/admin/reports/{id}/decision", {
    params: { path: { id } },
    body: { decision, reason },
  })
  check(error, response)
  return data!
}

export async function erase(id: string, reason: string) {
  const { data, error, response } = await api.commerce.POST("/admin/reports/{id}/erasure", {
    params: { path: { id } },
    body: { reason },
  })
  check(error, response)
  return data!
}

export async function restore(shopId: string, productId: string, reason: string) {
  const { error, response } = await api.commerce.POST("/admin/reports/products/{shopId}/{productId}/restore", {
    params: { path: { shopId, productId } },
    body: { reason },
  })
  check(error, response)
}
