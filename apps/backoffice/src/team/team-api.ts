import type { CommerceComponents, IdentityComponents } from "@butiki/api-client"
import { api } from "../api"
import { AuthError, call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Team = IdentityComponents["schemas"]["Team"]
export type TeamMember = IdentityComponents["schemas"]["TeamMember"]
export type TeamInvitation = IdentityComponents["schemas"]["TeamInvitation"]
export type Profile = TeamInvitation["profile"]
export type InvitationSent = CommerceComponents["schemas"]["TeamInvitationSent"]
export type InvitationPreview = IdentityComponents["schemas"]["InvitationPreview"]
export type MyShop = IdentityComponents["schemas"]["MyShop"]

export const PROFILES: Profile[] = ["SELLER", "ORDER_PREPARER", "MANAGER"]

const forShop = (shopId: string) => ({ params: { path: { shopId } } })

/** Réponse sans corps : c'est le statut qui compte. */
function empty(run: () => Promise<{ error?: unknown; response: Response }>) {
  return call(async () => {
    const result = await run()
    return result.response.ok ? { ...result, data: true } : result
  })
}

export function getTeam(shopId: string) {
  return call(() => withRefresh(() => api.identity.GET("/shops/{shopId}/team", forShop(shopId))))
}

export function invite(
  shopId: string,
  body: { email?: string; phone?: string; displayName: string; profile: Profile },
) {
  return call(() =>
    withRefresh(() => api.commerce.POST("/shops/{shopId}/team-invitations", { ...forShop(shopId), body })),
  )
}

const forInvitation = (shopId: string, invitationId: string) => ({ params: { path: { shopId, invitationId } } })

export function resendInvitation(shopId: string, invitationId: string) {
  return call(() =>
    withRefresh(() =>
      api.identity.POST("/shops/{shopId}/team/invitations/{invitationId}/resend", forInvitation(shopId, invitationId)),
    ),
  )
}

export function cancelInvitation(shopId: string, invitationId: string) {
  return empty(() =>
    withRefresh(() =>
      api.identity.DELETE("/shops/{shopId}/team/invitations/{invitationId}", forInvitation(shopId, invitationId)),
    ),
  )
}

const forMember = (shopId: string, accountId: string) => ({ params: { path: { shopId, accountId } } })

export function changeProfile(shopId: string, accountId: string, profile: Profile) {
  return call(() =>
    withRefresh(() =>
      api.identity.PATCH("/shops/{shopId}/team/members/{accountId}", {
        ...forMember(shopId, accountId),
        body: { profile },
      }),
    ),
  )
}

export function removeMember(shopId: string, accountId: string) {
  return call(() =>
    withRefresh(() => api.identity.DELETE("/shops/{shopId}/team/members/{accountId}", forMember(shopId, accountId))),
  )
}

export function previewInvitation(token: string) {
  return call(() => api.identity.POST("/auth/invitations/preview", { body: { token } }))
}

export function acceptInvitation(token: string) {
  return call(() => withRefresh(() => api.identity.POST("/me/invitations/accept", { body: { token } })))
}

export function myShops() {
  return call(() => api.identity.GET("/me/shops"))
}

/** Passe la session sur une autre boutique du compte. */
export function switchShop(shopId: string) {
  return call(() => api.identity.POST("/auth/shop", { body: { shopId } }))
}

export const codeOf = (error: unknown) =>
  error instanceof AuthError && error.failure.kind === "problem" ? error.failure.code : null

const ERRORS = {
  "team.not-in-plan": "notInPlan",
  "team.limit-reached": "limitReached",
  "team.already-invited": "alreadyInvited",
  "team.already-member": "alreadyMember",
  "team.contact-invalid": "contactInvalid",
  "team.name-invalid": "nameInvalid",
  "team.too-many": "tooMany",
  "team.resend-too-soon": "resendTooSoon",
  "team.resend-limit": "resendLimit",
  "team.unavailable": "unavailable",
  "team.unknown-member": "gone",
  "invitation.unknown": "unknownInvitation",
  "invitation.wrong-account": "wrongAccount",
  "account.suspended": "suspended",
} as const

export type TeamError = (typeof ERRORS)[keyof typeof ERRORS] | "offline" | "generic"

/** Clé de message (`backoffice.team.errors.*`) d'un refus. */
export function teamError(error: unknown): TeamError {
  if (error instanceof AuthError && error.failure.kind === "offline") return "offline"
  const code = codeOf(error)
  return (code && ERRORS[code as keyof typeof ERRORS]) || "generic"
}
