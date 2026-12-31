import { createApiClient, CSRF_COOKIE, CSRF_HEADER } from "@butiki/api-client"

/** Adresse de l'API ; en dev, /api passe par le proxy de Vite jusqu'à la passerelle. */
export const API_URL: string = import.meta.env.VITE_API_URL ?? "/api"

/** Appels qui échangent le jeton de rafraîchissement : jamais en même temps qu'un renouvellement. */
const ROTATING = /\/auth\/(2fa\/verify|2fa\/setup\/confirm|logout)$/
/** Un 401 ne se rattrape pas sur les routes de connexion, sauf celles qui demandent déjà un jeton d'accès. */
const REFRESHABLE = /^(?!.*\/auth\/)|\/auth\/2fa(\/setup(\/confirm)?)?$/

/** Change à chaque nouveau jeton : une requête partie avant se rejoue sans renouveler une deuxième fois. */
let generation = 0
let pending: Promise<boolean> | null = null
let queue: Promise<unknown> = Promise.resolve()
const listeners = new Set<() => void>()

/** Prévient quand la session est perdue : renouvellement refusé. */
export function onSessionLost(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

/** Un seul échange de jeton à la fois, entre les onglets aussi : un jeton présenté deux fois ferme la session. */
function exclusive<T>(run: () => Promise<T>): Promise<T> {
  if (typeof navigator !== "undefined" && "locks" in navigator) {
    return navigator.locks.request("butiki.session", run) as Promise<T>
  }
  const next = queue.then(run, run)
  queue = next.catch(() => undefined)
  return next
}

/** `POST /auth/refresh`, partagé entre tous les appels qui l'attendent. */
function refresh(): Promise<boolean> {
  pending ??= exclusive(async () => {
    const { response, error } = await api.identity.POST("/auth/refresh")
    const code = (error as { code?: string } | undefined)?.code
    // « superseded » : le navigateur a déjà reçu le jeton suivant.
    if (response.ok || code === "session.superseded") {
      generation++
      return true
    }
    if (response.status === 401 || code === "account.suspended" || code === "account.erasing")
      listeners.forEach((listener) => listener())
    return false
  })
    .catch(() => false)
    .finally(() => {
      pending = null
    })
  return pending
}

function send(request: Request, path: string): Promise<Response> {
  // fetch est relu à chaque appel : les tests peuvent le remplacer.
  if (!ROTATING.test(path)) return globalThis.fetch(request)
  return exclusive(async () => {
    const response = await globalThis.fetch(request)
    if (response.ok) generation++
    return response
  })
}

/** Jeton d'accès expiré (401) : un renouvellement, puis la requête est rejouée une fois. */
async function sessionFetch(request: Request): Promise<Response> {
  const path = new URL(request.url).pathname
  const retry = REFRESHABLE.test(path) ? request.clone() : null
  const sentAt = generation
  const response = await send(request, path)
  if (response.status !== 401 || !retry) return response
  if (sentAt === generation && !(await refresh())) return response
  // Le jeton CSRF a pu changer avec la session.
  const csrf = document.cookie.split("; ").find((part) => part.startsWith(`${CSRF_COOKIE}=`))
  if (csrf && retry.headers.has(CSRF_HEADER)) {
    retry.headers.set(CSRF_HEADER, decodeURIComponent(csrf.slice(CSRF_COOKIE.length + 1)))
  }
  return send(retry, path)
}

export const api = createApiClient(API_URL, { fetch: sessionFetch })
