import type { CommerceComponents } from "@butiki/api-client"
import { api } from "../api"

/** Les trois services tiennent chacun leur journal ; Identité ne rattache aucune ligne à une boutique. */
export type Entry = CommerceComponents["schemas"]["AuditEntry"]
export type Page = { items: Entry[]; hasMore: boolean }
export type Cursor = { before: string; beforeId: string } | undefined

export class JournalError extends Error {
  constructor(readonly status: number) {
    super(`HTTP ${status}`)
  }
}

function unwrap({ data, response }: { data?: Page; response: Response }): Page {
  if (!response.ok || !data) throw new JournalError(response.status)
  return data
}

export const SOURCES = {
  commerce: async (cursor: Cursor) =>
    unwrap(await api.commerce.GET("/admin/audit", { params: { query: { ...cursor } } })),
  payments: async (cursor: Cursor) =>
    unwrap(await api.payments.GET("/admin/payments/audit", { params: { query: { ...cursor } } })),
  identity: async (cursor: Cursor) =>
    unwrap(await api.identity.GET("/admin/accounts/audit", { params: { query: { ...cursor } } })),
}
export type Service = keyof typeof SOURCES
