import { randomUUID } from "node:crypto"
import { request, type APIRequestContext, type APIResponse } from "@playwright/test"
import { env } from "./env"
import { signInCodeFor } from "./mailbox"

type Json = Record<string, unknown>

/** Client de l'API de Butiki pour la préparation des données et les contrôles, comme le ferait le front. */
export class Api {
  private constructor(private readonly context: APIRequestContext) {}

  static async create(): Promise<Api> {
    return new Api(await request.newContext({ baseURL: env.api }))
  }

  dispose() {
    return this.context.dispose()
  }

  private async csrfHeaders(): Promise<Record<string, string>> {
    let cookies = (await this.context.storageState()).cookies
    if (!cookies.some((c) => c.name === "XSRF-TOKEN")) {
      await this.context.get("/auth/csrf")
      cookies = (await this.context.storageState()).cookies
    }
    const token = cookies.find((c) => c.name === "XSRF-TOKEN")?.value
    return token ? { "X-XSRF-TOKEN": decodeURIComponent(token) } : {}
  }

  /** Lit le corps JSON d'une réponse attendue réussie, avec le corps dans le message en cas d'échec. */
  private static async json<T>(response: APIResponse, what: string): Promise<T> {
    if (!response.ok()) throw new Error(`${what} : HTTP ${response.status()} ${await response.text()}`)
    return (await response.json()) as T
  }

  async get<T>(path: string, what = `GET ${path}`): Promise<T> {
    return Api.json<T>(await this.context.get(path), what)
  }

  async send<T = unknown>(method: "POST" | "PUT", path: string, data?: Json, headers: Record<string, string> = {}) {
    const response = await this.context.fetch(path, {
      method,
      data,
      headers: { ...(await this.csrfHeaders()), ...headers },
    })
    const what = `${method} ${path}`
    if (!response.ok()) throw new Error(`${what} : HTTP ${response.status()} ${await response.text()}`)
    const text = await response.text()
    return (text ? JSON.parse(text) : undefined) as T
  }

  /** Connexion du commerçant par code reçu par e-mail ; crée le compte à la première fois. */
  async signInWithEmail(email: string) {
    await this.send("POST", "/auth/email", { email })
    const code = await signInCodeFor(email)
    await this.send("POST", "/auth/email/verify", { email, code })
  }

  /** Le jeton d'accès ne connaît une boutique qu'après un renouvellement. */
  async refreshSession() {
    await this.send("POST", "/auth/refresh")
  }
}

/** Appels publics (client de la boutique), sans session ni jeton CSRF. */
export async function publicApi() {
  const context = await request.newContext({ baseURL: env.api })
  const read = async <T>(response: APIResponse, what: string): Promise<T> => {
    if (!response.ok()) throw new Error(`${what} : HTTP ${response.status()} ${await response.text()}`)
    return (await response.json()) as T
  }
  return {
    dispose: () => context.dispose(),
    get: async <T>(path: string) => read<T>(await context.get(path), `GET ${path}`),
    send: async <T>(method: "POST" | "PUT", path: string, data: Json, headers: Record<string, string> = {}) =>
      read<T>(
        await context.fetch(path, { method, data, headers: { "Content-Type": "application/json", ...headers } }),
        `${method} ${path}`,
      ),
    newKey: () => randomUUID(),
  }
}

export interface MerchantOrder {
  id: string
  number: string
  status: string
  history: { to: string }[]
}

/** Commande vue par le commerçant (back-office). */
export function merchantOrder(api: Api, shopId: string, orderId: string) {
  return api.get<MerchantOrder>(`/shops/${shopId}/orders/${orderId}`)
}
