import type { IdentityComponents } from "@butiki/api-client"
import { cookies, headers } from "next/headers"
import { API_URL, visitorHeaders } from "./visitor"

/**
 * Page « Mes données » d'un acheteur. Le navigateur ne parle qu'à la vitrine : le serveur appelle l'API en son nom
 * et garde les jetons dans des cookies HttpOnly propres à cette page et à cette boutique, le temps d'une visite.
 */
export type Deletion = IdentityComponents["schemas"]["AccountDeletion"]

/** Refus de l'API, avec son `code` stable ; `unavailable` : pas de réponse exploitable. */
export type Failure = { code: string; remaining?: number; wait?: number }
export type Result<T> = { ok: true; data: T } | { ok: false; failure: Failure }

const TOKENS = { butiki_access: "butiki_donnees", butiki_refresh: "butiki_donnees_suite" }
/** Durée du jeton d'accès : au-delà, la personne se reconnecte. */
const SESSION_SECONDS = 15 * 60

const cookieOptions = () => ({
  httpOnly: true,
  secure: process.env.NODE_ENV === "production",
  sameSite: "strict" as const,
  path: "/mes-donnees",
})

export async function hasSession() {
  return !!(await cookies()).get(TOKENS.butiki_access)?.value
}

export async function forgetSession() {
  const store = await cookies()
  for (const name of Object.values(TOKENS)) store.set(name, "", { ...cookieOptions(), maxAge: 0 })
}

/** Garde les jetons que l'API vient de poser. */
async function keepTokens(response: Response) {
  const store = await cookies()
  for (const line of response.headers.getSetCookie()) {
    const [pair = ""] = line.split(";")
    const separator = pair.indexOf("=")
    const name = TOKENS[pair.slice(0, separator) as keyof typeof TOKENS]
    const value = pair.slice(separator + 1)
    if (name && value) store.set(name, value, { ...cookieOptions(), maxAge: SESSION_SECONDS })
  }
}

export async function callApi<T>(
  path: string,
  { method = "GET", body, locale }: { method?: "GET" | "POST" | "DELETE"; body?: unknown; locale?: string } = {},
): Promise<Result<T>> {
  const [store, incoming] = await Promise.all([cookies(), headers()])
  const jar = Object.entries(TOKENS).flatMap(([api, own]) => {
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
    const data = text ? (JSON.parse(text) as Record<string, unknown>) : {}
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
