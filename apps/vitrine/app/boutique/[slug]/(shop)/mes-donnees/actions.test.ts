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
  headers: async () => new Headers({ "x-forwarded-for": "10.0.0.1, 41.202.0.7", "user-agent": "Mobile" }),
}))

const { exportData, signOut, verifyCode } = await import("./actions")

type Call = { key: string; headers: Record<string, string> }

function fakeApi(handlers: Record<string, () => Response>) {
  const calls: Call[] = []
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string, init: RequestInit) => {
      const key = `${init.method} ${new URL(url).pathname}`
      calls.push({ key, headers: init.headers as Record<string, string> })
      return handlers[key]?.() ?? Response.json({ code: "auth.required" }, { status: 401 })
    }),
  )
  return calls
}

beforeEach(() => jar.clear())
afterEach(() => vi.unstubAllGlobals())

it("garde les jetons dans les cookies de la page, avec le double envoi et l'adresse du visiteur", async () => {
  const calls = fakeApi({
    "POST /auth/email/verify": () =>
      new Response("{}", {
        headers: [
          ["Set-Cookie", "butiki_access=acces; Path=/; HttpOnly"],
          ["Set-Cookie", "butiki_refresh=suite; Path=/auth; HttpOnly"],
        ],
      }),
    "GET /me": () => Response.json({ mfaRequired: true }),
  })

  const result = await verifyCode("email", "awa@exemple.ci", "123456")

  expect(result).toEqual({ ok: true, data: { factor: true } })
  expect(set).toHaveBeenCalledWith(
    "butiki_donnees",
    "acces",
    expect.objectContaining({ httpOnly: true, sameSite: "strict", path: "/mes-donnees" }),
  )
  const [verify, me] = calls
  expect(verify!.headers["X-Forwarded-For"]).toBe("41.202.0.7")
  expect(verify!.headers.Cookie).toBe(`XSRF-TOKEN=${verify!.headers["X-XSRF-TOKEN"]}`)
  expect(me!.headers.Cookie).toBe("butiki_access=acces; butiki_refresh=suite")
})

it("ne rend pas de fichier incomplet", async () => {
  fakeApi({
    "GET /me/export": () => Response.json({ exportedAt: "2026-12-31T10:00:00Z" }),
    "GET /orders/mine/export": () => new Response("panne", { status: 502 }),
  })

  expect(await exportData()).toEqual({ ok: false, failure: { code: "unavailable" } })
})

it("oublie la session à la déconnexion, même sans réponse", async () => {
  jar.set("butiki_donnees", "acces")
  vi.stubGlobal(
    "fetch",
    vi.fn(async () => Promise.reject(new TypeError("réseau"))),
  )

  await signOut()

  expect(jar.size).toBe(0)
})
