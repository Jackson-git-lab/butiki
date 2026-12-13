import { expect, it } from "vitest"
import {
  countdown,
  forgetOpening,
  nextPollDelay,
  openingRequested,
  PAYMENT_TOKEN,
  paymentScreen,
  requestOpening,
  trustedPaymentUrl,
  type PaymentState,
} from "./payment"

const state = (overrides: Partial<PaymentState> = {}): PaymentState => ({
  status: "REQUESTED",
  redirectUrl: "https://pay.wave.com/c/abc",
  expiresAt: "2026-12-12T10:15:00Z",
  grossAmount: 10_411,
  feeAmount: 411,
  currency: "XOF",
  retryable: false,
  ...overrides,
})

it("n'accepte qu'une page de paiement en HTTPS sur un hôte connu", () => {
  expect(trustedPaymentUrl("https://pay.wave.com/c/abc")).toBe("https://pay.wave.com/c/abc")
  expect(trustedPaymentUrl("https://jeko.africa/pay")).not.toBeNull()
  for (const url of [
    "http://pay.wave.com/c/abc",
    "https://wave.com.exemple.net/",
    "https://fauxwave.com/",
    "https://pay.wave.com@exemple.net/",
    "https://a:b@pay.wave.com/",
    "javascript:alert(1)",
    "//pay.wave.com",
    "http://localhost:8090/sim/pay/1",
  ]) {
    expect(trustedPaymentUrl(url), url).toBeNull()
  }
})

it("n'accepte localhost qu'avec le faux prestataire", () => {
  expect(trustedPaymentUrl("http://localhost:8090/sim/pay/1", true)).not.toBeNull()
  expect(trustedPaymentUrl("http://exemple.net/", true)).toBeNull()
})

it.each([
  [null, 0, true, "opening"],
  [null, 11_000, true, "unavailable"],
  [null, 11_000, false, "missing"],
  [state({ status: "CREATED" }), 0, true, "opening"],
  [state({ status: "CREATED" }), 11_000, true, "unavailable"],
  [state(), 0, true, "waiting"],
  [state({ redirectUrl: undefined }), 0, true, "timeout"],
  [state({ redirectUrl: undefined, untrusted: true }), 0, true, "unavailable"],
  [state({ status: "SUCCEEDED" }), 0, true, "success"],
  [state({ status: "FAILED" }), 0, true, "failed"],
  [state({ status: "REQUEST_FAILED" }), 0, true, "unavailable"],
  [state({ status: "AMOUNT_MISMATCH" }), 0, true, "mismatch"],
  [state({ status: "EXPIRED" }), 0, true, "timeout"],
  [state({ status: "ABANDONED" }), 0, true, "timeout"],
] as const)("choisit l'écran d'après l'état (%o, %i ms)", (payment, elapsed, ordered, screen) => {
  expect(paymentScreen(payment, elapsed, ordered)).toBe(screen)
})

it("cesse de relire un paiement terminé, et espace les autres lectures", () => {
  expect(nextPollDelay(null, 0, true)).toBe(1_000)
  expect(nextPollDelay(state(), 0, true)).toBe(3_000)
  expect(nextPollDelay(state(), 90_000, true)).toBe(5_000)
  expect(nextPollDelay(state({ status: "EXPIRED" }), 0, true)).toBe(15_000)
  for (const status of ["SUCCEEDED", "FAILED", "REQUEST_FAILED", "AMOUNT_MISMATCH", "ABANDONED"] as const) {
    expect(nextPollDelay(state({ status }), 0, true), status).toBeNull()
  }
})

it("compte à rebours sans valeur négative", () => {
  expect(countdown(14 * 60_000 + 5_000)).toBe("14:05")
  expect(countdown(-3_000)).toBe("0:00")
})

it("reconnaît un jeton de paiement", () => {
  expect(PAYMENT_TOKEN.test("AAAAAAAAQACAAAAAAAAAAQ.abcdefghij-_ABCDEFGHIg")).toBe(true)
  expect(PAYMENT_TOKEN.test("../../orders")).toBe(false)
})

it("ne demande l'ouverture que pour le paiement visé, une fois", () => {
  requestOpening("a")
  expect(openingRequested("a")).toBe(true)
  expect(openingRequested("b")).toBe(false)
  forgetOpening()
  expect(openingRequested("a")).toBe(false)
})
