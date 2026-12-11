import { describe, expect, it } from "vitest"
import { formatAmount, parseAmount } from "./amount"

describe("montants", () => {
  it("sans décimale : garde les chiffres", () => {
    expect(parseAmount("15 000", 0)).toBe(15000)
    expect(parseAmount("", 0)).toBeNull()
    expect(formatAmount(15000, 0)).toBe("15 000")
  })

  it("avec 2 décimales : renvoie des unités mineures", () => {
    expect(parseAmount("15", 2)).toBe(1500)
    expect(parseAmount("15,5", 2)).toBe(1550)
    expect(parseAmount("15.05", 2)).toBe(1505)
    expect(parseAmount("1 500,257", 2)).toBe(150025)
    expect(parseAmount(",5", 2)).toBe(50)
    expect(parseAmount("", 2)).toBeNull()
    expect(formatAmount(1550, 2)).toBe("15,50")
    expect(formatAmount(150000, 2)).toBe("1 500,00")
  })
})
