// @vitest-environment node
import { describe, expect, it, vi } from "vitest"
import { createDomainResolver, FOUND_TTL_MS, MAX_ENTRIES, MISSING_TTL_MS } from "./domains"

const shop = { slug: "chez-awa", primaryHost: "www.chez-awa.com" }
const found = () => Promise.resolve(Response.json(shop))
const missing = () => Promise.resolve(new Response(null, { status: 404 }))

describe("boutique d'un domaine personnalisé", () => {
  it("garde la réponse 60 s, et l'absence 30 s", async () => {
    let time = 0
    const fetcher = vi.fn(found)
    const resolve = createDomainResolver(fetcher, () => time)

    expect(await resolve("www.chez-awa.com")).toEqual({ kind: "shop", shop })
    time = FOUND_TTL_MS - 1
    await resolve("www.chez-awa.com")
    expect(fetcher).toHaveBeenCalledTimes(1)
    fetcher.mockImplementation(missing)
    time = FOUND_TTL_MS
    expect(await resolve("www.chez-awa.com")).toEqual({ kind: "unknown" })
    time += MISSING_TTL_MS - 1
    await resolve("www.chez-awa.com")
    expect(fetcher).toHaveBeenCalledTimes(2)
  })

  it("sert la dernière réponse connue quand l'API est en panne, sinon le dit indisponible", async () => {
    let time = 0
    const fetcher = vi.fn(found)
    const resolve = createDomainResolver(fetcher, () => time)
    await resolve("www.chez-awa.com")

    fetcher.mockImplementation(() => Promise.reject(new Error("délai")))
    time = FOUND_TTL_MS * 10
    expect(await resolve("www.chez-awa.com")).toEqual({ kind: "shop", shop })
    expect(await resolve("autre.com")).toEqual({ kind: "unavailable" })
    fetcher.mockImplementation(() => Promise.resolve(new Response(null, { status: 500 })))
    expect(await resolve("autre.com")).toEqual({ kind: "unavailable" })
  })

  it("n'interroge pas l'API pour un nom mal formé et borne le cache", async () => {
    const fetcher = vi.fn(missing)
    const resolve = createDomainResolver(fetcher, () => 0)
    for (const host of ["a/b.com", "..", "chez_awa.com", "a.com?x=1"]) {
      expect(await resolve(host)).toEqual({ kind: "unknown" })
    }
    expect(fetcher).not.toHaveBeenCalled()

    for (let i = 0; i <= MAX_ENTRIES; i++) await resolve(`d${i}.com`)
    fetcher.mockClear()
    await resolve(`d${MAX_ENTRIES}.com`)
    expect(fetcher).not.toHaveBeenCalled()
    await resolve("d0.com")
    expect(fetcher).toHaveBeenCalledTimes(1)
  })
})
