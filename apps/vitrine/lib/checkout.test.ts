import { beforeEach, describe, expect, it } from "vitest"
import {
  checkPhone,
  displayPhone,
  emptyDraft,
  finishOrder,
  idempotencyKey,
  loadDraft,
  loadReceipt,
  renewIdempotencyKey,
  storeDraft,
  validateDraft,
  type PlacedOrder,
} from "./checkout"

/** Mêmes cas que CustomerPhonesTest, côté Commerce. */
const valid: Array<[string, string]> = [
  ["07 12 34 56 78", "+2250712345678"],
  ["07.12.34.56.78", "+2250712345678"],
  ["07-12-34-56-78", "+2250712345678"],
  ["0712345678", "+2250712345678"],
  ["0512345678", "+2250512345678"],
  ["0112345678", "+2250112345678"],
  ["+225 07 12 34 56 78", "+2250712345678"],
  ["+2250712345678", "+2250712345678"],
  ["00225 07 12 34 56 78", "+2250712345678"],
  ["0022507 12 34 56 78", "+2250712345678"],
  ["+33 6 12 34 56 78", "+33612345678"],
  ["0033612345678", "+33612345678"],
]

const invalid = [
  "",
  "   ",
  "abc",
  "071234567",
  "07123456789",
  "0612345678",
  "0812345678",
  "0212345678",
  "2721234567",
  "+225 27 21 23 45 67",
  "+225 21 21 23 45 67",
  "+2250612345678",
  "+22507123456",
  "+0123456789",
  "+33123",
]

describe("téléphone", () => {
  it.each(valid)("accepte « %s »", (input, expected) => {
    expect(checkPhone(input)).toEqual({ phone: expected })
  })

  it.each(invalid)("refuse « %s »", (input) => {
    expect(checkPhone(input).phone).toBeUndefined()
  })

  it("distingue un mauvais format d'un numéro qui n'est pas un mobile", () => {
    expect(checkPhone("0612345678").problem).toBe("mobile")
    expect(checkPhone("+2250612345678").problem).toBe("mobile")
    expect(checkPhone("2721234567").problem).toBe("format")
    expect(checkPhone("07123").problem).toBe("format")
  })

  it("affiche un numéro ivoirien groupé par deux", () => {
    expect(displayPhone("+2250712345678").replace(/\u00a0/g, " ")).toBe("+225 07 12 34 56 78")
    expect(displayPhone("+33612345678")).toBe("+33612345678")
  })
})

describe("étape Livraison", () => {
  const filled = { ...emptyDraft(), name: "Awa K.", phone: "07 12 34 56 78", area: "Cocody", district: "Riviera 2" }

  it("est complète quand tout est renseigné", () => {
    expect(validateDraft(filled)).toEqual({})
  })

  it("dit quels champs corriger", () => {
    expect(validateDraft({ ...filled, name: "A", phone: "27 21 23 45 67", area: " ", district: "" })).toEqual({
      name: true,
      phone: "format",
      area: true,
      district: true,
    })
  })

  it("n'exige ni commune ni quartier pour un retrait", () => {
    expect(validateDraft({ ...filled, method: "PICKUP", area: "", district: "" })).toEqual({})
  })

  it("limite le quartier à 80 caractères", () => {
    expect(validateDraft({ ...filled, district: "x".repeat(81) }).district).toBe(true)
  })
})

describe("brouillon, clé d'idempotence et accusé", () => {
  beforeEach(() => window.sessionStorage.clear())

  it("garde le brouillon le temps de la visite", () => {
    expect(loadDraft("chez-awa")).toEqual(emptyDraft())
    storeDraft("chez-awa", { ...emptyDraft(), name: "Awa" })
    expect(loadDraft("chez-awa").name).toBe("Awa")
    expect(loadDraft("autre-boutique").name).toBe("")
  })

  it("garde la même clé tant que la commande n'est pas passée", () => {
    const key = idempotencyKey("chez-awa")
    expect(key).toMatch(/^[0-9a-f-]{36}$/)
    expect(idempotencyKey("chez-awa")).toBe(key)
    renewIdempotencyKey("chez-awa")
    expect(idempotencyKey("chez-awa")).not.toBe(key)
  })

  it("renouvelle la clé et efface le brouillon après une commande, en gardant l'accusé", () => {
    const key = idempotencyKey("chez-awa")
    storeDraft("chez-awa", { ...emptyDraft(), name: "Awa" })
    const order = { id: "o1", number: "1049", totalAmount: 11500 } as PlacedOrder

    finishOrder("chez-awa", order)

    expect(idempotencyKey("chez-awa")).not.toBe(key)
    expect(loadDraft("chez-awa").name).toBe("")
    expect(loadReceipt("chez-awa")).toEqual(order)
    expect(loadReceipt("autre-boutique")).toBeNull()
  })
})
