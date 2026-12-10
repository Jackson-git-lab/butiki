import { describe, expect, it } from "vitest"
import { shopSlugFromHost } from "./host"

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
})
