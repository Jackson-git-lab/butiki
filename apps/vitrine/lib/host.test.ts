import { describe, expect, it } from "vitest"
import { isPlatformHost, shopSlugFromHost } from "./host"

describe("boutique d'après le nom d'hôte", () => {
  it("lit le sous-domaine d'une boutique", () => {
    expect(shopSlugFromHost("chez-awa.butiki.ci", "butiki.ci")).toBe("chez-awa")
    expect(shopSlugFromHost("Chez-Awa.Butiki.CI.", "butiki.ci")).toBe("chez-awa")
    expect(shopSlugFromHost("chez-awa.localhost:3000", "localhost")).toBe("chez-awa")
  })

  it("ignore le site principal, les sous-domaines réservés et les autres domaines", () => {
    expect(shopSlugFromHost("butiki.ci", "butiki.ci")).toBeNull()
    expect(shopSlugFromHost("www.butiki.ci", "butiki.ci")).toBeNull()
    expect(shopSlugFromHost("api.butiki.ci", "butiki.ci")).toBeNull()
    expect(shopSlugFromHost("a.b.butiki.ci", "butiki.ci")).toBeNull()
    expect(shopSlugFromHost("chez-awa.exemple.com", "butiki.ci")).toBeNull()
    expect(shopSlugFromHost("-awa.butiki.ci", "butiki.ci")).toBeNull()
    expect(shopSlugFromHost(null, "butiki.ci")).toBeNull()
  })

  it("distingue les hôtes de la plateforme des domaines des boutiques", () => {
    for (const host of [null, "butiki.ci", "www.butiki.ci", "a.b.butiki.ci", "127.0.0.1:3000", "[::1]:3000"]) {
      expect(isPlatformHost(host, "butiki.ci")).toBe(true)
    }
    for (const host of ["localhost:3000", "vitrine-bleu:3000", "chez-awa.localhost"]) {
      expect(isPlatformHost(host, "butiki.ci")).toBe(true)
    }
    expect(isPlatformHost("www.chez-awa.com", "butiki.ci")).toBe(false)
    expect(isPlatformHost("butiki.ci.exemple.com", "butiki.ci")).toBe(false)
  })
})
