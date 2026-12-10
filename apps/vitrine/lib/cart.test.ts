import { describe, expect, it } from "vitest"
import { acceptPrice, addLine, itemCount, loadSaved, MAX_QUANTITY, setQuantity, storeSaved } from "./cart"

describe("panier du navigateur", () => {
  it("regroupe un même article, plafonne les quantités et retire une ligne à zéro", () => {
    let lines = addLine([], { productId: "p1", quantity: 2, seenPriceAmount: 1000 })
    lines = addLine(lines, { productId: "p1", quantity: 1, seenPriceAmount: 1200 })
    lines = addLine(lines, { productId: "p2", variantId: "m", quantity: 150 })

    expect(lines).toEqual([
      { productId: "p1", quantity: 3, seenPriceAmount: 1200 },
      { productId: "p2", variantId: "m", quantity: MAX_QUANTITY },
    ])
    expect(itemCount(lines)).toBe(3 + MAX_QUANTITY)
    expect(setQuantity(lines, "p2", "m", 0)).toHaveLength(1)
    expect(acceptPrice(lines, "p1", undefined, 1500)[0]?.seenPriceAmount).toBe(1500)
  })

  it("garde le panier de chaque boutique dans le navigateur", () => {
    const fresh = loadSaved("chez-awa")
    expect(fresh.lines).toEqual([])
    storeSaved("chez-awa", { ...fresh, lines: [{ productId: "p1", quantity: 1 }] })

    expect(loadSaved("chez-awa")).toEqual({ cartId: fresh.cartId, lines: [{ productId: "p1", quantity: 1 }] })
    expect(loadSaved("autre").lines).toEqual([])
    window.localStorage.setItem("butiki.panier.casse", "{pas du json")
    expect(loadSaved("casse").lines).toEqual([])
  })
})
