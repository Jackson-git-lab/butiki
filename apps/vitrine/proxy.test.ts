// @vitest-environment node
import { NextRequest } from "next/server"
import { afterEach, describe, expect, it, vi } from "vitest"
import { proxy } from "./proxy"

const request = (host: string, path = "/produits?page=2") =>
  new NextRequest(`http://${host}${path}`, { headers: { host } })

/** La réponse de l'API selon le domaine demandé. */
function api(answers: Record<string, object>) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string) => {
      const body = answers[url.split("/public/domains/")[1]!]
      return body ? Response.json(body) : new Response(null, { status: 404 })
    }),
  )
}

afterEach(() => vi.unstubAllGlobals())

describe("proxy de la vitrine", () => {
  it("réécrit un sous-domaine et laisse passer le site principal", async () => {
    const rewritten = await proxy(request("chez-awa.butiki.ci"))
    expect(rewritten.headers.get("x-middleware-rewrite")).toContain("/boutique/chez-awa/produits?page=2")
    expect((await proxy(request("butiki.ci"))).headers.get("x-middleware-next")).toBe("1")
  })

  it("répond 404 à un hôte inconnu", async () => {
    api({})
    expect((await proxy(request("inconnu.com"))).status).toBe(404)
  })

  it("sert le domaine principal, renvoie le secondaire et, sans offre, vers le sous-domaine", async () => {
    api({
      "www.chez-awa.com": { slug: "chez-awa", primaryHost: "www.chez-awa.com" },
      "chez-awa.com": { slug: "chez-awa", primaryHost: "www.chez-awa.com" },
      "ancien.com": { slug: "chez-awa" },
    })

    const served = await proxy(request("www.chez-awa.com"))
    expect(served.headers.get("x-middleware-rewrite")).toContain("/boutique/chez-awa/produits?page=2")

    const secondary = await proxy(request("chez-awa.com"))
    expect(secondary.status).toBe(308)
    expect(secondary.headers.get("location")).toBe("https://www.chez-awa.com/produits?page=2")

    const lost = await proxy(request("ancien.com"))
    expect(lost.status).toBe(302)
    expect(lost.headers.get("location")).toBe("https://chez-awa.butiki.ci/produits?page=2")
  })
})
