import { afterEach, beforeEach, expect, it, vi } from "vitest"
import { createApiClient } from "./index"

// Les contrats ne décrivent pas toutes les routes : on appelle le client sans le typage des chemins.
type Untyped = (path: string) => Promise<unknown>

let cookie = ""

beforeEach(() => {
  cookie = ""
  vi.stubGlobal("document", {
    get cookie() {
      return cookie
    },
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

function setup() {
  const fetch = vi.fn(async (request: Request) => {
    if (request.url.endsWith("/auth/csrf")) {
      cookie = "autre=1; XSRF-TOKEN=jeton%2Bcsrf"
      return new Response(null, { status: 204 })
    }
    return Response.json({ ok: true })
  })
  const api = createApiClient("https://api.butiki.test", { fetch })
  const requests = () => fetch.mock.calls.map(([r]) => r).filter((r) => !r.url.endsWith("/auth/csrf"))
  return { api, fetch, requests }
}

it("recopie le cookie XSRF-TOKEN dans l'en-tête des POST", async () => {
  cookie = "XSRF-TOKEN=abc"
  const { api, fetch, requests } = setup()

  await (api.identity.POST as unknown as Untyped)("/auth/logout")

  expect(fetch).toHaveBeenCalledTimes(1)
  expect(requests()[0]!.headers.get("X-XSRF-TOKEN")).toBe("abc")
})

it("demande d'abord un jeton s'il n'y a pas encore de cookie, une seule fois", async () => {
  const { api, fetch, requests } = setup()

  await Promise.all([
    (api.identity.POST as unknown as Untyped)("/auth/otp"),
    (api.commerce.DELETE as unknown as Untyped)("/shops/1"),
  ])

  const csrfCalls = fetch.mock.calls.map(([r]) => r).filter((r) => r.url.endsWith("/auth/csrf"))
  expect(csrfCalls).toHaveLength(1)
  expect(csrfCalls[0]!.credentials).toBe("include")
  expect(requests().map((r) => r.headers.get("X-XSRF-TOKEN"))).toEqual(["jeton+csrf", "jeton+csrf"])
})

it("n'ajoute rien aux lectures", async () => {
  cookie = "XSRF-TOKEN=abc"
  const { api, requests } = setup()

  await (api.commerce.GET as unknown as Untyped)("/shops")

  expect(requests()[0]!.headers.has("X-XSRF-TOKEN")).toBe(false)
})
