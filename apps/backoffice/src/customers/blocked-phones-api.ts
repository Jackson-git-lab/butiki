import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call, type Result } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"
import { errorKey, PAGE_SIZE, type ErrorKey } from "./customers-api"

export type BlockedPhone = components["schemas"]["BlockedPhoneResponse"]
export type BlockedPhonePage = components["schemas"]["BlockedPhonePage"]

export function listBlockedPhones(shopId: string, page: number) {
  return call(() =>
    withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/blocked-phones", {
        params: { path: { shopId }, query: { page, size: PAGE_SIZE } },
      }),
    ),
  )
}

export function blockPhone(shopId: string, phone: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/blocked-phones", { params: { path: { shopId } }, body: { phone } }),
    ),
  )
}

export async function unblockPhone(shopId: string, blockedPhoneId: string) {
  await call(async () => {
    const result = await withRefresh(() =>
      api.commerce.DELETE("/shops/{shopId}/blocked-phones/{blockedPhoneId}", {
        params: { path: { shopId, blockedPhoneId } },
      }),
    )
    // 204 : pas de corps, mais c'est un succès.
    return { ...result, data: result.response.ok ? true : undefined } as Result<true>
  })
}

export type BlockedErrorKey = ErrorKey | "blocked.errors.invalid" | "blocked.errors.forbidden"

/** Un employé sans la gestion des clients reçoit 403 : ce n'est pas réservé au seul propriétaire. */
export function blockedErrorKey(error: unknown): BlockedErrorKey {
  if (error instanceof AuthError && error.failure.kind === "problem") {
    if (error.failure.code === "blocked-phone.invalid") return "blocked.errors.invalid"
    if (error.failure.code === "auth.forbidden") return "blocked.errors.forbidden"
  }
  return errorKey(error)
}
