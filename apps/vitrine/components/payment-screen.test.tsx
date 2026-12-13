import { messages } from "@butiki/i18n"
import { act, fireEvent, render, screen } from "@testing-library/react"
import { afterEach, beforeEach, expect, it, vi } from "vitest"
import { finishOrder, loadDraft, type PlacedOrder } from "../lib/checkout"
import { requestOpening, type PaymentState } from "../lib/payment"

const readPayment = vi.fn()
const retryPayment = vi.fn()
vi.mock("../app/boutique/[slug]/(shop)/paiement/[token]/actions", () => ({
  readPayment: (...args: unknown[]) => readPayment(...args),
  retryPayment: (...args: unknown[]) => retryPayment(...args),
}))
const saveCart = vi.fn()
vi.mock("../app/boutique/[slug]/(shop)/panier/actions", () => ({
  saveCart: (...args: unknown[]) => saveCart(...args),
  validateCart: vi.fn(),
}))
const assign = vi.fn()
vi.mock("../lib/leave", () => ({ leaveFor: (url: string) => assign(url) }))
const push = vi.fn()
vi.mock("next/navigation", () => ({ useRouter: () => ({ push }) }))

const { CartProvider } = await import("./cart-provider")
const { PaymentScreen } = await import("./payment-screen")

const labels = messages.fr.vitrine.checkout
const t = labels.online
const TOKEN = "AAAAAAAAQACAAAAAAAAAAQ.abcdefghij-_ABCDEFGHIg"
const WAVE = "https://pay.wave.com/c/abc"

const state = (overrides: Partial<PaymentState> = {}): PaymentState => ({
  status: "REQUESTED",
  redirectUrl: WAVE,
  expiresAt: new Date(Date.now() + 14 * 60_000).toISOString(),
  grossAmount: 10_411,
  feeAmount: 411,
  currency: "XOF",
  retryable: false,
  ...overrides,
})
const answers = (payment: PaymentState | null) => readPayment.mockResolvedValue({ ok: true, payment })

beforeEach(() => {
  vi.useFakeTimers()
  window.localStorage.clear()
  window.sessionStorage.clear()
  for (const mock of [readPayment, retryPayment, saveCart, push, assign]) mock.mockReset()
  saveCart.mockResolvedValue({ ok: true })
  finishOrder("chez-awa", {
    id: "o1",
    number: "1049",
    currency: "XOF",
    nextAction: "PAY",
    paymentToken: TOKEN,
    trackingToken: "suivi",
    lines: [{ productId: "p1", name: "Pagne wax", quantity: 2, unitPriceAmount: 5000, totalAmount: 10_000 }],
  } as PlacedOrder)
})
afterEach(() => vi.useRealTimers())

const pass = (milliseconds: number) => act(() => vi.advanceTimersByTimeAsync(milliseconds))

async function open(cashOnDelivery = true) {
  render(
    <CartProvider
      slug="chez-awa"
      locale="fr"
      country="CI"
      currency="XOF"
      labels={{ cart: messages.fr.vitrine.cart, product: messages.fr.vitrine.product }}
    >
      <PaymentScreen
        slug="chez-awa"
        token={TOKEN}
        shopName="Chez Awa"
        locale="fr"
        labels={labels}
        cashOnDelivery={cashOnDelivery}
      />
    </CartProvider>,
  )
  await pass(10)
}

const title = () => screen.getByRole("heading", { level: 1 }).textContent

it("juste après la commande, attend la demande puis ouvre Wave une seule fois", async () => {
  requestOpening(TOKEN)
  answers(null)
  await open()
  expect(title()).toBe(t.openingTitle)

  answers(state())
  await pass(1_100)
  await pass(10)
  expect(assign).toHaveBeenCalledExactlyOnceWith(WAVE)

  // Application non ouverte : la page reprend son attente, sans rouvrir.
  await pass(9_000)
  expect(title()).toBe(t.waitingTitle)
  expect(assign).toHaveBeenCalledTimes(1)
})

it("au retour de Wave, attend avec un compte à rebours, sans rediriger, puis confirme", async () => {
  answers(state())
  await open()

  expect(title()).toBe(t.waitingTitle)
  expect(screen.getByRole("link", { name: t.openWave })).toHaveAttribute("href", WAVE)
  expect(screen.getByText(/^1[34]:\d\d$/)).toBeInTheDocument()
  expect(assign).not.toHaveBeenCalled()

  answers(state({ status: "SUCCEEDED", redirectUrl: undefined }))
  await pass(3_100)

  expect(title()).toBe(t.successTitle)
  expect(screen.getByRole("link", { name: labels.confirmation.trackingOpen })).toHaveAttribute("href", "/suivi/suivi")
  const reads = readPayment.mock.calls.length
  await pass(60_000)
  expect(readPayment).toHaveBeenCalledTimes(reads)
})

it("après un échec, réessaie et rouvre Wave", async () => {
  answers(state({ status: "FAILED", redirectUrl: undefined, retryable: true }))
  await open()
  expect(title()).toBe(t.failedTitle)

  retryPayment.mockResolvedValue({ ok: true, payment: state() })
  answers(state())
  fireEvent.click(screen.getByRole("button", { name: t.retry }))
  // Réponse, nouvelle lecture, puis ouverture.
  await pass(100)
  await pass(10)
  await pass(10)

  expect(retryPayment).toHaveBeenCalledExactlyOnceWith(TOKEN)
  expect(assign).toHaveBeenCalledExactlyOnceWith(WAVE)
})

it("quand Wave est indisponible, reprend le panier pour payer à la livraison", async () => {
  answers(state({ status: "REQUEST_FAILED", redirectUrl: undefined, retryable: true }))
  await open()
  expect(title()).toBe(t.unavailableTitle)

  fireEvent.click(screen.getByRole("button", { name: t.payOnDelivery }))
  await pass(10)

  expect(saveCart).toHaveBeenCalledWith("chez-awa", expect.any(String), [
    { productId: "p1", quantity: 2, seenPriceAmount: 5000 },
  ])
  expect(loadDraft("chez-awa").payment).toBe("CASH_ON_DELIVERY")
  expect(push).toHaveBeenCalledWith("/commande/paiement")
})

it("sans paiement à la livraison, ne le propose pas", async () => {
  answers(state({ status: "CREATED", redirectUrl: undefined }))
  await open(false)
  await pass(11_000)

  expect(title()).toBe(t.unavailableTitle)
  expect(screen.queryByRole("button", { name: t.payOnDelivery })).not.toBeInTheDocument()
})

it("délai dépassé : prévient de ne pas payer deux fois et propose de recommencer", async () => {
  answers(state({ status: "EXPIRED", redirectUrl: undefined }))
  await open()

  expect(title()).toBe(t.timeoutTitle)
  expect(screen.getByRole("status").textContent).toContain(t.timeoutText)
  expect(screen.getByRole("button", { name: t.orderAgain })).toBeInTheDocument()
})

it("garde l'écran et signale la coupure quand la lecture échoue", async () => {
  answers(state())
  await open()

  readPayment.mockResolvedValue({ ok: false, reason: "error" })
  await pass(3_100)

  expect(title()).toBe(t.waitingTitle)
  expect(screen.getByRole("alert")).toHaveTextContent(t.offline)
})
