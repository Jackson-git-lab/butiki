import { messages, resolveLocale } from "@butiki/i18n"
import { formatMoney, majorAmount } from "@butiki/ui/lib/utils"
import { describe, expect, it } from "vitest"
import { shopMarket } from "./market"

const text = (value: string) => value.replace(/[\u00a0\u202f]/g, " ")

describe("montants", () => {
  it.each([
    [15_000, "XOF", "15 000 FCFA"],
    [150_000, "GNF", "150 000 GNF"],
    [150_000, "GMD", "1,500 GMD"],
    [150_050, "GMD", "1,500.50 GMD"],
    [5, "SLE", "0.05 SLE"],
    [30_000, "UGX", "30,000 UGX"],
  ])("%i %s → « %s »", (amount, currency, expected) => {
    expect(text(formatMoney(amount, currency))).toBe(expected)
  })

  it("ne dépend pas d'un appel précédent (serveur partagé entre boutiques)", () => {
    formatMoney(1, "GMD")
    expect(text(formatMoney(15_000, "XOF"))).toBe("15 000 FCFA")
  })

  it("ramène les unités mineures à l'unité de la devise (données structurées)", () => {
    expect(majorAmount(150_050, "GMD")).toBe(1500.5)
    expect(majorAmount(2_500, "SLE")).toBe(25)
    expect(majorAmount(15_000, "XOF")).toBe(15_000)
  })
})

describe("boutique", () => {
  it("donne son pays et sa devise", () => {
    expect(shopMarket({ country: "SL", currency: "SLE" })).toEqual({ country: "SL", currency: "SLE" })
    expect(shopMarket({})).toEqual({ country: "CI", currency: "XOF" })
  })

  it.each([
    ["SN", "fr", "Épuisé"],
    ["GM", "en", "Sold out"],
    ["SL", "en", "Sold out"],
  ])("%s : textes en %s", (country, locale, soldOut) => {
    const resolved = resolveLocale({ country })
    expect(resolved).toBe(locale)
    expect(messages[resolved].vitrine.shop.soldOut).toBe(soldOut)
  })
})
