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
  | { kind: "problem"; code: string; remainingAttempts?: number; retryAfterSeconds?: number; fields?: string[] }

export class AuthError extends Error {
  constructor(readonly failure: AuthFailure) {
    super(failure.kind === "problem" ? failure.code : failure.kind)
  }
}

type Problem = { code?: string; remainingAttempts?: number; retryAfterSeconds?: number; fields?: string[] }
export type Result<T> = { data?: T; error?: unknown; response: Response }

/** Exécute un appel de l'API et traduit son échec en {@link AuthError}. */
export async function call<T>(run: () => Promise<Result<T>>): Promise<T> {
  let result: Result<T>
  try {
    result = await run()
  } catch {
    // fetch ne rejette que si la requête n'a pas pu partir : réseau coupé, le plus souvent.
    throw new AuthError({ kind: "offline" })
  }
  if (result.response.ok && result.data !== undefined) {
    return result.data
  }
  const problem = (result.error ?? {}) as Problem
  if (result.response.status >= 500 || typeof problem.code !== "string") {
    throw new AuthError({ kind: "unavailable" })
  }
  throw new AuthError({
    kind: "problem",
    code: problem.code,
    remainingAttempts: problem.remainingAttempts,
    retryAfterSeconds: problem.retryAfterSeconds,
    fields: problem.fields,
  })
}

/** Envoie un code à 6 chiffres par SMS (numéro au format international) ou par e-mail. */
export function sendCode(channel: Channel, address: string) {
  return call(() =>
    channel === "sms"
      ? api.identity.POST("/auth/otp", { body: { phone: address } })
      : api.identity.POST("/auth/email", { body: { email: address } }),
  )
}

/** Vérifie le code ; en cas de succès, l'API dépose les cookies de session. */
export function verifyCode(channel: Channel, address: string, code: string) {
  return call(() =>
    channel === "sms"
      ? api.identity.POST("/auth/otp/verify", { body: { phone: address, code } })
      : api.identity.POST("/auth/email/verify", { body: { email: address, code } }),
  )
}

/** Vrai si une session est déjà ouverte (retour de Google, onglet déjà connecté). */
export async function isSignedIn() {
  try {
    const { response } = await api.identity.GET("/me")
    return response.ok
  } catch {
    return false
  }
}

/** Vrai si la validation en deux étapes est active ; dans le doute, on proposera de se reconnecter. */
export async function hasSecondFactor() {
  try {
    const { data } = await api.identity.GET("/me")
    return data?.mfaEnabled === true
  } catch {
    return false
  }
}

/** Code de l'application ou de secours : renouvelle la dernière authentification de la session. */
export function verifySecondFactor(proof: { code: string } | { recoveryCode: string }) {
  return call(() => api.identity.POST("/auth/2fa/verify", { body: proof }))
}

/** Ferme la session de cet appareil ; la réponse est vide. */
export async function signOut() {
  await call(async () => {
    const { response, error } = await api.identity.POST("/auth/logout")
    return { response, error, data: true }
  })
}

/** Adresse qui lance la connexion avec Google ; on revient ensuite sur `returnPath`. */
export const googleSignInUrl = (apiUrl: string, returnPath: string) =>
  `${apiUrl}/auth/google?redirect=${encodeURIComponent(returnPath)}`
