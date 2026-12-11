import { describe, expect, it } from "vitest"
import referential from "../../../../contracts/countries.json"
import { COUNTRIES } from "./countries"

describe("countries", () => {
  it("contient exactement les pays du référentiel, dans le même ordre", () => {
    expect(COUNTRIES.map((c) => c.code)).toEqual(referential.map((r) => r.code))
  })

  it("reprend les champs du référentiel", () => {
    for (const r of referential) {
      const c = COUNTRIES.find((x) => x.code === r.code)!
      expect(c.name).toBe(r.name)
      expect(c.dial).toBe(r.dial)
      expect(c.currency).toBe(r.currency)
      expect(c.currencyExponent).toBe(r.currencyExponent)
      expect(c.timeZone).toBe(r.timeZone)
      expect(c.open).toBe(r.open)
      expect(c.lang ?? "fr").toBe(r.language)
    }
  })
})
