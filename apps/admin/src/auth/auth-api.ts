import { api } from "../api"

export type Channel = "sms" | "email"

/**
 * Échec d'un appel d'authentification :
 * - `offline` : la requête n'est pas partie (pas de réseau) ;
 * - `unavailable` : le serveur ne répond pas correctement (5xx, passerelle arrêtée) ;
 * - `problem` : refus métier, avec le `code` stable de l'API.
 */
export type AuthFailure =
  | { kind: "offline" }
  | { kind: "unavailable" }
  | { kind: "problem"; code: string; remainingAttempts?: number; retryAfterSeconds?: number }

export class AuthError extends Error {
  constructor(readonly failure: AuthFailure) {
    super(failure.kind === "problem" ? failure.code : failure.kind)
  }
}

type Problem = { code?: string; remainingAttempts?: number; retryAfterSeconds?: number }
type Result<T> = { data?: T; error?: unknown; response: Response }

/** Exécute un appel de l'API et traduit son échec en {@link AuthError}. */
async function call<T>(run: () => Promise<Result<T>>): Promise<T> {
  let result: Result<T>
  try {
    result = await run()
  } catch {
    throw new AuthError({ kind: "offline" })
  }
  if (result.response.ok) return result.data as T
  const problem = (result.error ?? {}) as Problem
  if (result.response.status >= 500 && problem.code !== "mfa.unavailable") {
    throw new AuthError({ kind: "unavailable" })
  }
  if (typeof problem.code !== "string") {
    throw new AuthError(
      result.response.status === 401 ? { kind: "problem", code: "session.invalid" } : { kind: "unavailable" },
    )
  }
  throw new AuthError({
    kind: "problem",
    code: problem.code,
    remainingAttempts: problem.remainingAttempts,
    retryAfterSeconds: problem.retryAfterSeconds,
  })
}

/**
 * Où en est la session :
 * - `code` : le second facteur reste à saisir ;
 * - `setup` : compte de l'équipe qui doit activer la validation en deux étapes ;
 * - `denied` : compte sans rôle d'équipe.
 */
export type Session = { status: "signed-out" | "code" | "setup" | "denied" | "ready"; admin?: boolean }

export async function loadSession(): Promise<Session> {
  const { data, response } = await api.identity.GET("/me")
  // 401 : pas de session, et le renouvellement n'a rien donné ; 403 : compte suspendu.
  if (response.status === 401 || response.status === 403) return { status: "signed-out" }
  // Panne ou limite de débit : on ne fait pas passer une session ouverte pour fermée.
  if (!response.ok || !data) throw new AuthError({ kind: "unavailable" })
  if (data.mfaRequired) return { status: "code" }
  if (!data.staff) return { status: "denied" }
  return { status: data.mfaEnabled ? "ready" : "setup", admin: data.roles?.includes("ADMIN") ?? false }
}

/** Envoie un code à 6 chiffres par SMS (numéro au format international) ou par e-mail. */
export function sendCode(channel: Channel, address: string) {
  return call(() =>
    channel === "sms"
      ? api.identity.POST("/auth/otp", { body: { phone: address } })
      : api.identity.POST("/auth/email", { body: { email: address } }),
  )
}

export function verifyCode(channel: Channel, address: string, code: string) {
  return call(() =>
    channel === "sms"
      ? api.identity.POST("/auth/otp/verify", { body: { phone: address, code } })
      : api.identity.POST("/auth/email/verify", { body: { email: address, code } }),
  )
}

/** Code de l'application ou de secours : complète la session, ou renouvelle sa dernière authentification. */
export function verifySecondFactor(proof: { code: string } | { recoveryCode: string }) {
  return call(() => api.identity.POST("/auth/2fa/verify", { body: proof }))
}

export function startSetup() {
  return call(() => api.identity.POST("/auth/2fa/setup"))
}

export function confirmSetup(code: string) {
  return call(() => api.identity.POST("/auth/2fa/setup/confirm", { body: { code } }))
}

export function signOut() {
  return call(() => api.identity.POST("/auth/logout"))
}
