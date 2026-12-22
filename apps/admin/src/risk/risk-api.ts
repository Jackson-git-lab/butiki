import { api } from "../api"

export type RiskLevel = "LOG" | "MERCHANT" | "REVIEW"
export type RiskStatus = "OPEN" | "FALSE_POSITIVE" | "CONFIRMED" | "CLOSED"

/** Le document OpenAPI marque tous les champs facultatifs : on décrit ici ce que l'API renvoie toujours. */
export type RiskSummary = {
  id: string
  shopId: string
  subjectType: "ORDER" | "SHOP"
  subjectId: string
  score: number
  level: RiskLevel
  status: RiskStatus
  shadow: boolean
  createdAt: string
  updatedAt: string
}
export type RiskCaseDetail = {
  summary: RiskSummary
  signals: { rule: string; points: number; details: Record<string, unknown>; triggeredAt: string }[]
  decisions: {
    id: string
    actorId: string
    action: "NOTE" | "FALSE_POSITIVE" | "CONFIRMED"
    reason: string
    createdAt: string
  }[]
}

/** Refus de l'API : `code` est celui du corps RFC 9457 (le texte, lui, n'est jamais affiché). */
export class RiskError extends Error {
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

export async function listCases(filters: { status?: RiskStatus; level?: RiskLevel }): Promise<RiskSummary[]> {
  const { data, error, response } = await api.payments.GET("/admin/risk/cases", { params: { query: filters } })
  if (!response.ok || !data) throw new RiskError(response.status, code(error))
  return data as never
}

export async function getCase(id: string): Promise<RiskCaseDetail> {
  const { data, error, response } = await api.payments.GET("/admin/risk/cases/{id}", { params: { path: { id } } })
  if (!response.ok || !data) throw new RiskError(response.status, code(error))
  return data as never
}

export async function addNote(id: string, text: string): Promise<RiskCaseDetail> {
  const { data, error, response } = await api.payments.POST("/admin/risk/cases/{id}/notes", {
    params: { path: { id } },
    body: { text },
  })
  if (!response.ok || !data) throw new RiskError(response.status, code(error))
  return data as never
}

export async function decide(
  id: string,
  decision: "FALSE_POSITIVE" | "CONFIRMED",
  reason: string,
): Promise<RiskCaseDetail> {
  const { data, error, response } = await api.payments.POST("/admin/risk/cases/{id}/decision", {
    params: { path: { id } },
    body: { decision, reason },
  })
  if (!response.ok || !data) throw new RiskError(response.status, code(error))
  return data as never
}
