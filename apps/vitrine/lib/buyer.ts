import { cookies } from "next/headers"
import { apiSession, usableToken, type CallOptions, type Result } from "./api-session"
import { BUYER_WITNESS } from "./buyer-witness"

/**
 * Compte acheteur d'une boutique : une session à droits d'acheteur seulement, dans des cookies limités à l'hôte de la
 * boutique. Le jeton d'accès est renouvelé au besoin ; à n'appeler que depuis une action serveur.
 */
const ACCESS = "butiki_client"
const REFRESH = "butiki_client_suite"
const DAYS_30 = 30 * 24 * 60 * 60

const options = () => ({
  httpOnly: true,
  secure: process.env.NODE_ENV === "production",
  sameSite: "lax" as const,
  path: "/",
})

const session = apiSession({
  access: ACCESS,
  refresh: REFRESH,
  options,
  maxAge: DAYS_30,
  refreshUnderAuthOnly: true,
})

async function witness(signedIn: boolean) {
  const store = await cookies()
  store.set(BUYER_WITNESS, signedIn ? "1" : "", { ...options(), httpOnly: false, maxAge: signedIn ? DAYS_30 : 0 })
}

export const buyerSession = {
  async call<T>(path: string, init?: CallOptions): Promise<Result<T>> {
    const result = await session.call<T>(path, init)
    if (result.ok && path.endsWith("/verify")) await witness(true)
    return result
  },
  async forget() {
    await session.forget()
    await witness(false)
  },
}

/** Un autre onglet vient de renouveler la session : ses nouveaux cookies arrivent, rien à oublier. */
const KEPT = new Set(["unavailable", "session.superseded"])

/** Jeton d'accès encore valable, renouvelé s'il le faut ; `auth.required` sans session. */
export async function buyerToken(): Promise<Result<string>> {
  const store = await cookies()
  const current = usableToken(store.get(ACCESS)?.value)
  if (current) return { ok: true, data: current }
  if (!store.get(REFRESH)?.value) return { ok: false, failure: { code: "auth.required" } }
  const renewed = await buyerSession.call("/auth/refresh", { method: "POST" })
  if (!renewed.ok) {
    if (KEPT.has(renewed.failure.code)) return { ok: false, failure: { code: "unavailable" } }
    await buyerSession.forget()
    return { ok: false, failure: { code: "auth.required" } }
  }
  await witness(true)
  const token = usableToken(store.get(ACCESS)?.value)
  return token ? { ok: true, data: token } : { ok: false, failure: { code: "unavailable" } }
}

/** Appel avec la session de l'acheteur ; une session fermée entre-temps est oubliée. */
export async function callBuyer<T>(path: string, init?: CallOptions): Promise<Result<T>> {
  const token = await buyerToken()
  if (!token.ok) return token
  const result = await buyerSession.call<T>(path, init)
  if (!result.ok && result.failure.code.startsWith("auth.")) {
    await buyerSession.forget()
    return { ok: false, failure: { code: "auth.required" } }
  }
  return result
}

/** Déconnexion : la session est fermée côté serveur, puis oubliée, même sans réponse. */
export async function signOutBuyer() {
  await buyerSession.call("/auth/logout", { method: "POST" })
  await buyerSession.forget()
}
