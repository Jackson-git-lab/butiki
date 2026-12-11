import { beforeEach, describe, expect, it } from "vitest"
import {
  checkPhone,
  displayPhone,
  emptyDraft,
  finishOrder,
  idempotencyKey,
  loadDraft,
  loadReceipt,
  phoneHint,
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
    expect(checkPhone(input, "CI")).toEqual({ phone: expected })
  })

  it.each(invalid)("refuse « %s »", (input) => {
    expect(checkPhone(input, "CI").phone).toBeUndefined()
  })

  it("distingue un mauvais format d'un numéro qui n'est pas un mobile", () => {
    expect(checkPhone("0612345678", "CI").problem).toBe("mobile")
    expect(checkPhone("+2250612345678", "CI").problem).toBe("mobile")
    expect(checkPhone("2721234567", "CI").problem).toBe("format")
    expect(checkPhone("07123", "CI").problem).toBe("format")
  })

  it("affiche un numéro ivoirien groupé par deux", () => {
    expect(displayPhone("+2250712345678", "CI").replace(/\u00a0/g, " ")).toBe("+225 07 12 34 56 78")
    expect(displayPhone("+33612345678", "CI")).toBe("+33612345678")
  })
})

describe("téléphone des autres pays", () => {
  it.each([
    ["SN", "77 123 45 67", "+221771234567"],
    ["SN", "+221 77 123 45 67", "+221771234567"],
    ["SN", "00221771234567", "+221771234567"],
    ["SN", "+225 07 12 34 56 78", "+2250712345678"],
    ["GM", "301 2345", "+2203012345"],
    ["GM", "+220 301 2345", "+2203012345"],
    ["SL", "076 123 456", "+23276123456"],
    ["SL", "76 123 456", "+23276123456"],
    ["SL", "+232 76 123456", "+23276123456"],
  ])("%s : accepte « %s »", (country, input, expected) => {
    expect(checkPhone(input, country)).toEqual({ phone: expected })
  })

  it.each([
    ["SN", "0712345678"],
    ["SN", "7712345"],
    ["SN", "+221 77 123 45"],
    ["GM", "3012345678"],
    ["SL", "07612345"],
    ["SL", "+232 076 123456"],
  ])("%s : refuse « %s »", (country, input) => {
    expect(checkPhone(input, country)).toEqual({ problem: "format" })
  })

  it("groupe le numéro comme dans le pays de la boutique", () => {
    const shown = (phone: string, country: string) => displayPhone(phone, country).replace(/\u00a0/g, " ")
    expect(shown("+221771234567", "SN")).toBe("+221 77 123 45 67")
    expect(shown("+2203012345", "GM")).toBe("+220 301 2345")
    expect(shown("+23276123456", "SL")).toBe("+232 76 123 456")
    expect(shown("+2250712345678", "SN")).toBe("+2250712345678")
  })

  it("donne la longueur et un exemple pour le message d'erreur", () => {
    expect(phoneHint("CI")).toEqual({ digits: 10, example: "07 12 34 56 78" })
    expect(phoneHint("SN")).toEqual({ digits: 9, example: "77 123 45 67" })
  })
})

describe("étape Livraison", () => {
  const filled = { ...emptyDraft(), name: "Awa K.", phone: "07 12 34 56 78", area: "Cocody", district: "Riviera 2" }

  it("est complète quand tout est renseigné", () => {
    expect(validateDraft(filled, "CI")).toEqual({})
  })

  it("dit quels champs corriger", () => {
    expect(validateDraft({ ...filled, name: "A", phone: "27 21 23 45 67", area: " ", district: "" }, "CI")).toEqual({
      name: true,
      phone: "format",
      area: true,
      district: true,
    })
  })

  it("n'exige ni commune ni quartier pour un retrait", () => {
    expect(validateDraft({ ...filled, method: "PICKUP", area: "", district: "" }, "CI")).toEqual({})
  })

  it("limite le quartier à 80 caractères", () => {
    expect(validateDraft({ ...filled, district: "x".repeat(81) }, "CI").district).toBe(true)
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
