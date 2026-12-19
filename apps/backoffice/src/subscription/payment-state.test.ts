import { describe, expect, it } from "vitest"
import { nextPollDelay, paymentScreen, trustedPaymentUrl, OPENING_MILLIS } from "./payment-state"
import type { PaymentState } from "./subscription-api"

const payment = (extra: Partial<PaymentState>): PaymentState => ({
  status: "REQUESTED",
  currency: "XOF",
  expiresAt: "2026-12-18T12:00:00Z",
  feeAmount: 153,
  grossAmount: 5153,
  retryable: false,
  ...extra,
})

describe("adresse de paiement", () => {
  it("n'accepte que https vers un hôte connu, sous-domaines compris", () => {
    expect(trustedPaymentUrl("https://pay.wave.com/m/abc")).toBe("https://pay.wave.com/m/abc")
    expect(trustedPaymentUrl("https://jeko.africa/pay")).toBe("https://jeko.africa/pay")
    expect(trustedPaymentUrl("http://pay.wave.com/m/abc")).toBeNull()
    expect(trustedPaymentUrl("https://wave.com.evil.example/")).toBeNull()
    expect(trustedPaymentUrl("https://user:pass@wave.com/")).toBeNull()
    expect(trustedPaymentUrl("javascript:alert(1)")).toBeNull()
    expect(trustedPaymentUrl("pas une adresse")).toBeNull()
  })
})

describe("écran de paiement", () => {
  it("suit le statut donné par Paiements", () => {
    expect(paymentScreen(null, 0)).toBe("opening")
    expect(paymentScreen(null, OPENING_MILLIS)).toBe("unavailable")
    expect(paymentScreen(payment({ status: "CREATED" }), 1_000)).toBe("opening")
    expect(paymentScreen(payment({ redirectUrl: "https://pay.wave.com/x" }), 1_000)).toBe("waiting")
    expect(paymentScreen(payment({}), 1_000)).toBe("timeout")
    expect(paymentScreen(payment({ redirectUrl: "https://evil.example/x" }), 1_000)).toBe("unavailable")
    expect(paymentScreen(payment({ status: "SUCCEEDED" }), 1_000)).toBe("success")
    expect(paymentScreen(payment({ status: "FAILED" }), 1_000)).toBe("failed")
    expect(paymentScreen(payment({ status: "REQUEST_FAILED" }), 1_000)).toBe("unavailable")
    expect(paymentScreen(payment({ status: "AMOUNT_MISMATCH" }), 1_000)).toBe("mismatch")
    expect(paymentScreen(payment({ status: "EXPIRED" }), 1_000)).toBe("timeout")
  })

  it("arrête de relire quand le résultat est connu", () => {
    expect(nextPollDelay(payment({ status: "SUCCEEDED" }), 1_000)).toBeNull()
    expect(nextPollDelay(payment({ status: "FAILED" }), 1_000)).toBeNull()
    expect(nextPollDelay(payment({ status: "REQUEST_FAILED" }), 1_000)).toBeNull()
    expect(nextPollDelay(payment({ status: "ABANDONED" }), 1_000)).toBeNull()
    expect(nextPollDelay(payment({ redirectUrl: "https://pay.wave.com/x" }), 1_000)).toBe(3_000)
  })
})
