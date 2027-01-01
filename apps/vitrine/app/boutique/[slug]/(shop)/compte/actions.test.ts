import { afterEach, beforeEach, expect, it, vi } from "vitest"

const jar = new Map<string, string>()
const set = vi.fn((name: string, value: string, options: { maxAge?: number }) => {
  if (options.maxAge === 0) jar.delete(name)
  else jar.set(name, value)
})
vi.mock("next/headers", () => ({
  cookies: async () => ({
    get: (name: string) => (jar.has(name) ? { value: jar.get(name)! } : undefined),
    set,
  }),
  headers: async () => new Headers({ "x-forwarded-for": "41.202.0.7" }),
}))

const { loadOrders, signOut, startAccount, verifyCode } = await import("./actions")

type Call = { key: string; headers: Record<string, string>; body?: string }

function fakeApi(handlers: Record<string, () => Response>) {
  const calls: Call[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string, init: RequestInit) => {
      const key = `${init.method} ${new URL(url).pathname}`
      calls.push({ key, headers: init.headers as Record<string, string>, body: init.body as string })
      return handlers[key]?.() ?? Response.json({ code: "auth.required" }, { status: 401 })
    }),
  )
  return calls
}

const token = (exp: number) => `e30.${Buffer.from(JSON.stringify({ exp })).toString("base64url")}.signature`
const valid = () => token(Math.floor(Date.now() / 1000) + 900)
const expired = () => token(Math.floor(Date.now() / 1000) - 10)
const cookiesSet = (access: string) => ({
  headers: [
    ["Set-Cookie", `butiki_access=${access}; Path=/; HttpOnly`],
    ["Set-Cookie", "butiki_refresh=suivant; Path=/auth; HttpOnly"],
  ] as [string, string][],
})

beforeEach(() => {
  jar.clear()
  set.mockClear()
})
afterEach(() => vi.unstubAllGlobals())

it("ouvre une session d'acheteur, dans des cookies limités à l'hôte pour 30 jours", async () => {
  const access = valid()
  const calls = fakeApi({
    "POST /auth/email/verify": () => new Response("{}", cookiesSet(access)),
    "GET /me": () => Response.json({ mfaRequired: false }),
  })

  expect(await verifyCode("email", "awa@exemple.ci", "123456")).toEqual({ ok: true, data: { factor: false } })

  expect(JSON.parse(calls[0]!.body!)).toEqual({ email: "awa@exemple.ci", code: "123456", scope: "STOREFRONT" })
  const options = { httpOnly: true, sameSite: "lax", path: "/", maxAge: 30 * 24 * 60 * 60 }
  expect(set).toHaveBeenCalledWith("butiki_client", access, expect.objectContaining(options))
  expect(set).toHaveBeenCalledWith("butiki_client_suite", "suivant", expect.objectContaining(options))
  expect(jar.get("butiki_client_connu")).toBe("1")
  expect(set.mock.calls.every(([, , o]) => !("domain" in o))).toBe(true)
})

it("renouvelle un jeton expiré, sans envoyer le jeton de renouvellement à Commerce", async () => {
  jar.set("butiki_client", expired())
  jar.set("butiki_client_suite", "ancien")
  const access = valid()
  const calls = fakeApi({
    "POST /auth/refresh": () => new Response("{}", cookiesSet(access)),
    "GET /orders/mine": () => Response.json({ items: [], page: 0, totalPages: 0 }),
  })

  expect((await loadOrders("chez-awa", 0)).ok).toBe(true)

  expect(calls.map((c) => c.key)).toEqual(["POST /auth/refresh", "GET /orders/mine"])
  expect(calls[0]!.headers.Cookie).toContain("butiki_refresh=ancien")
  expect(calls[1]!.headers.Cookie).toBe(`butiki_access=${access}`)
})

it("oublie une session refusée, mais pas celle qu'un autre onglet renouvelle", async () => {
  jar.set("butiki_client_suite", "ancien")
  fakeApi({ "POST /auth/refresh": () => Response.json({ code: "session.superseded" }, { status: 401 }) })
  expect(await loadOrders("chez-awa", 0)).toEqual({ ok: false, failure: { code: "unavailable" } })
  expect(jar.has("butiki_client_suite")).toBe(true)

  fakeApi({ "POST /auth/refresh": () => Response.json({ code: "session.invalid" }, { status: 401 }) })
  expect(await loadOrders("chez-awa", 0)).toMatchObject({ ok: false, failure: { code: "auth.required" } })
  expect(jar.size).toBe(0)
})

it("sans session, demande de se connecter sans appeler Commerce", async () => {
  const calls = fakeApi({ "GET /auth/methods": () => Response.json({ phone: false }) })

  expect(await startAccount()).toEqual({ ok: true, data: { step: "identify", phoneOpen: false } })
  expect(calls.map((c) => c.key)).toEqual(["GET /auth/methods"])
})

it("refuse une adresse de boutique mal formée, et oublie tout à la déconnexion", async () => {
  const calls = fakeApi({})
  expect((await loadOrders("../admin", 0)).ok).toBe(false)
  expect(calls).toHaveLength(0)

  jar.set("butiki_client", valid())
  jar.set("butiki_client_suite", "suite")
  jar.set("butiki_client_connu", "1")
  await signOut()

  expect(calls[0]!.key).toBe("POST /auth/logout")
  expect(jar.size).toBe(0)
})
