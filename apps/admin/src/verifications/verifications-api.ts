import type { CommerceComponents, PaymentsComponents } from "@butiki/api-client"
import { api } from "../api"

export type Verification = CommerceComponents["schemas"]["VerificationEntry"]
export type VerificationState = Verification["state"]
export type Decision = CommerceComponents["schemas"]["DecisionRequest"]
export type Account = PaymentsComponents["schemas"]["AdminAccount"]
export type AccountStatus = Account["status"]

/** Refus de l'API : `code` est celui du corps RFC 9457 (le texte, lui, n'est jamais affiché). */
export class VerificationsError extends Error {
  constructor(
    readonly status: number,
    readonly code?: string,
  ) {
    super(code ?? `HTTP ${status}`)
  }
}

function unwrap<T>({ data, error, response }: { data?: T; error?: unknown; response: Response }): T {
  if (!response.ok || !data) {
    const code = (error as { code?: string } | undefined)?.code
    throw new VerificationsError(response.status, code)
  }
  return data
}

export const listVerifications = async (query: { status?: VerificationState; limit: number; offset: number }) =>
  unwrap(await api.commerce.GET("/admin/shops/verifications", { params: { query } }))

export const decide = async (id: string, body: Decision) =>
  unwrap(await api.commerce.POST("/admin/shops/{id}/verification/decision", { params: { path: { id } }, body }))

export const listAccounts = async (query: { status?: AccountStatus; limit: number; offset: number }) =>
  unwrap(await api.payments.GET("/admin/payments/accounts", { params: { query } }))
