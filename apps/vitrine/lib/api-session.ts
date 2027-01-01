import { cookies, headers } from "next/headers"
import { API_URL, visitorHeaders } from "./visitor"

/** Refus de l'API, avec son `code` stable ; `unavailable` : pas de réponse exploitable. */
export type Failure = { code: string; remaining?: number; wait?: number }
export type Result<T> = { ok: true; data: T } | { ok: false; failure: Failure }
export type CallOptions = { method?: "GET" | "POST" | "DELETE"; body?: unknown; locale?: string }

/** Marge avant l'expiration : un jeton qui expire pendant l'envoi serait refusé. */
const TOKEN_MARGIN_SECONDS = 30

interface Settings {
  /** Noms des cookies de la vitrine qui gardent les jetons d'accès et de rafraîchissement. */
  access: string
  refresh: string
  options: () => { httpOnly: boolean; secure: boolean; sameSite: "strict" | "lax"; path: string }
  maxAge: number
  /** Vrai : le jeton de rafraîchissement ne part que vers /auth, où il sert. */
  refreshUnderAuthOnly?: boolean
}

/**
 * Appels à l'API au nom d'une personne. Le navigateur ne parle qu'à la vitrine : le serveur appelle l'API en son nom
 * et garde les jetons dans des cookies HttpOnly propres à cette boutique. Les cookies ne se posent que depuis une
 * action serveur ou une route.
 */
export function apiSession({ access, refresh, options, maxAge, refreshUnderAuthOnly }: Settings) {
  const names = { butiki_access: access, butiki_refresh: refresh }

  async function forget() {
    const store = await cookies()
    for (const name of [access, refresh]) store.set(name, "", { ...options(), maxAge: 0 })
  }

  /** Garde les jetons que l'API vient de poser. */
  async function keepTokens(response: Response) {
    const store = await cookies()
    for (const line of response.headers.getSetCookie()) {
      const [pair = ""] = line.split(";")
      const separator = pair.indexOf("=")
      const name = names[pair.slice(0, separator) as keyof typeof names]
      const value = pair.slice(separator + 1)
      if (name && value) store.set(name, value, { ...options(), maxAge })
    }
  }

  async function call<T>(path: string, { method = "GET", body, locale }: CallOptions = {}): Promise<Result<T>> {
    const [store, incoming] = await Promise.all([cookies(), headers()])
    const jar = Object.entries(names).flatMap(([api, own]) => {
      if (refreshUnderAuthOnly && api === "butiki_refresh" && !path.startsWith("/auth/")) return []
      const value = store.get(own)?.value
      return value ? [`${api}=${value}`] : []
    })
    const sent: Record<string, string> = {
      Accept: "application/json",
      ...visitorHeaders(incoming.get("x-forwarded-for")),
    }
    // Le journal de sécurité du titulaire garde le navigateur qui s'est connecté.
    const agent = incoming.get("user-agent")
    if (agent) sent["User-Agent"] = agent
    if (locale) sent["Accept-Language"] = locale
    if (method !== "GET") {
      // Double envoi exigé par l'API : ici c'est le serveur qui appelle, il fournit les deux moitiés.
      const csrf = crypto.randomUUID()
      jar.push(`XSRF-TOKEN=${csrf}`)
      sent["X-XSRF-TOKEN"] = csrf
    }
    if (jar.length) sent.Cookie = jar.join("; ")
    if (body !== undefined) sent["Content-Type"] = "application/json"

    try {
      const response = await fetch(`${API_URL}${path}`, {
        method,
        headers: sent,
        body: body === undefined ? undefined : JSON.stringify(body),
        cache: "no-store",
      })
      const text = await response.text()
      const data = (text ? JSON.parse(text) : {}) as Record<string, unknown>
      if (response.ok) {
        if (method !== "GET") await keepTokens(response)
        return { ok: true, data: data as T }
      }
      if (response.status >= 500 || typeof data.code !== "string") {
        return { ok: false, failure: { code: "unavailable" } }
      }
      return {
        ok: false,
        failure: {
          code: data.code,
          remaining: data.remainingAttempts as number | undefined,
          wait: data.retryAfterSeconds as number | undefined,
        },
      }
    } catch {
      return { ok: false, failure: { code: "unavailable" } }
    }
  }

  return { call, forget }
}

/** Le jeton, s'il a la forme d'un JWT et n'est pas expiré (lecture de `exp` seulement, sans le vérifier). */
export function usableToken(value: string | undefined) {
  if (!value) return undefined
  const parts = value.split(".")
  if (parts.length !== 3) return undefined
  try {
    const payload = JSON.parse(Buffer.from(parts[1]!, "base64url").toString("utf8")) as { exp?: number }
    return typeof payload.exp === "number" && payload.exp > Date.now() / 1000 + TOKEN_MARGIN_SECONDS ? value : undefined
  } catch {
    return undefined
  }
}
