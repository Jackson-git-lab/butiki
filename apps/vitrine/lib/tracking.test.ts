import { describe, expect, it } from "vitest"
import { statusLabelKey, trackingSteps } from "./tracking"
import { TRACKING_TOKEN } from "./storefront"

const at = (hour: number) => `2026-12-10T${String(hour).padStart(2, "0")}:00:00Z`

describe("trackingSteps", () => {
  it("annonce les étapes à venir après celle en cours", () => {
    const steps = trackingSteps({
      status: "PREPARING",
      history: [
        { status: "PENDING_PAYMENT", at: at(10) },
        { status: "PREPARING", at: at(11) },
      ],
    })

    expect(steps).toEqual([
      { status: "PENDING_PAYMENT", at: at(10), state: "done" },
      { status: "PREPARING", at: at(11), state: "current" },
      { status: "SHIPPED", at: undefined, state: "todo" },
      { status: "DELIVERED", at: undefined, state: "todo" },
    ])
  })

  it("n'invente pas de paiement pour une commande payée à la livraison", () => {
    const steps = trackingSteps({ status: "PENDING_PAYMENT", history: [{ status: "PENDING_PAYMENT", at: at(10) }] })

    expect(steps.map((s) => s.status)).toEqual(["PENDING_PAYMENT", "PREPARING", "SHIPPED", "DELIVERED"])
  })

  it("garde le paiement reçu quand la commande y est passée", () => {
    const steps = trackingSteps({
      status: "PAID",
      history: [
        { status: "PENDING_PAYMENT", at: at(10) },
        { status: "PAID", at: at(11) },
      ],
    })

    expect(steps.map((s) => s.status)).toEqual(["PENDING_PAYMENT", "PAID", "PREPARING", "SHIPPED", "DELIVERED"])
  })

  it.each(["DELIVERED", "CANCELLED", "REFUNDED"] as const)("%s : rien n'est annoncé après", (status) => {
    const steps = trackingSteps({
      status,
      history: [
        { status: "PENDING_PAYMENT", at: at(10) },
        { status, at: at(12) },
      ],
    })

    expect(steps.map((s) => s.status)).toEqual(["PENDING_PAYMENT", status])
    expect(steps.at(-1)?.state).toBe("current")
  })
})

describe("statusLabelKey", () => {
  it("distingue le retrait à la boutique de la livraison", () => {
    expect(statusLabelKey("SHIPPED", "PICKUP")).toBe("SHIPPED_PICKUP")
    expect(statusLabelKey("DELIVERED", "PICKUP")).toBe("DELIVERED_PICKUP")
    expect(statusLabelKey("SHIPPED", "HOME")).toBe("SHIPPED")
    expect(statusLabelKey("PREPARING", "PICKUP")).toBe("PREPARING")
  })
})

describe("adresse de suivi", () => {
  it("accepte le jeton de la commande et le code court reçu par message", () => {
    expect(TRACKING_TOKEN.test("A".repeat(43))).toBe(true)
    expect(TRACKING_TOKEN.test("2y2UrlunwBAe")).toBe(true)
    expect(TRACKING_TOKEN.test("2y2UrlunwBA")).toBe(false)
    expect(TRACKING_TOKEN.test("2y2Urlun/BAe")).toBe(false)
  })
})
