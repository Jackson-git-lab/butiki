import type { Middleware } from "openapi-fetch"

export const CSRF_COOKIE = "XSRF-TOKEN"
export const CSRF_HEADER = "X-XSRF-TOKEN"

const UNSAFE_METHODS = new Set(["POST", "PUT", "PATCH", "DELETE"])

/**
 * Recopie le cookie `XSRF-TOKEN` dans l'en-tête `X-XSRF-TOKEN` des requêtes qui modifient quelque chose.
 *
 * Un autre site peut faire envoyer nos cookies par le navigateur, mais pas les lire : lui seul ne peut pas
 * remplir l'en-tête, et l'API refuse la requête (403 `auth.csrf`). S'il n'y a pas encore de cookie, on le
 * demande d'abord à `GET /auth/csrf`.
 *
 * Côté serveur (rendu Next.js), il n'y a pas de `document` : rien à faire, ces appels ne viennent pas d'un
 * navigateur.
 */
export function csrfMiddleware(
  baseUrl: string,
  fetchImpl: (request: Request) => Promise<Response> = (request) => globalThis.fetch(request),
): Middleware {
  // Plusieurs requêtes lancées en même temps n'attendent qu'un seul appel à /auth/csrf.
  let pending: Promise<unknown> | undefined

  return {
    async onRequest({ request }) {
      if (!UNSAFE_METHODS.has(request.method) || typeof document === "undefined") {
        return
      }
      let token = readCookie(CSRF_COOKIE)
      if (!token) {
        pending ??= fetchImpl(new Request(`${baseUrl}/auth/csrf`, { credentials: "include" })).finally(() => {
          pending = undefined
        })
        await pending
        token = readCookie(CSRF_COOKIE)
      }
      if (token) {
        request.headers.set(CSRF_HEADER, token)
      }
    },
  }
}

function readCookie(name: string): string | undefined {
  for (const part of document.cookie.split(";")) {
    const [key, ...value] = part.trim().split("=")
    if (key === name) {
      return decodeURIComponent(value.join("="))
    }
  }
  return undefined
}
