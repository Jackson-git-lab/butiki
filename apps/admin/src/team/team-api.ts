import type { IdentityComponents } from "@butiki/api-client"
import { api } from "../api"

export type Account = IdentityComponents["schemas"]["FoundAccount"]
export type PlatformRole = "SUPPORT" | "ADMIN"

/** Refus de l'API : `code` est celui du corps RFC 9457 (le texte, lui, n'est jamais affiché). */
export class TeamError extends Error {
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
    throw new TeamError(response.status, typeof code === "string" ? code : undefined)
  }
  return data
}

export const findAccount = async (email: string) =>
  unwrap(await api.identity.POST("/admin/accounts/search", { body: { email } })).items[0] ?? null

export const changeRole = async (id: string, role: PlatformRole | null, reason: string) =>
  unwrap(
    await api.identity.PUT("/admin/accounts/{id}/platform-role", {
      params: { path: { id } },
      body: { role: role ?? undefined, reason },
    }),
  )
