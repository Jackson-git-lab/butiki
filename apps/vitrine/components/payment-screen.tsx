"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { useRouter } from "next/navigation"
import { useCallback, useEffect, useState, type ReactNode } from "react"
import { readPayment, retryPayment } from "../app/boutique/[slug]/(shop)/paiement/[token]/actions"
import { clearDraft, loadDraft, loadReceipt, storeDraft, type PlacedOrder } from "../lib/checkout"
import { fill, type CheckoutLabels } from "../lib/labels"
import { leaveFor } from "../lib/leave"
import {
  countdown,
  forgetOpening,
  nextPollDelay,
  openingRequested,
  paymentScreen,
  requestOpening,
  type PaymentMethod,
  type PaymentScreenName,
  type PaymentState,
} from "../lib/payment"
import { useCart } from "./cart-provider"
import { CheckoutSteps } from "./checkout-steps"
import { useMounted } from "./use-mounted"

/** Au-delà, l'application Wave ne s'est pas ouverte : la page reprend son attente. */
const LEAVING_MILLIS = 8_000

const primary =
  "inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] bg-[var(--shop-color)] px-6 font-semibold text-white disabled:opacity-50"
const secondary =
  "inline-flex h-12 items-center justify-center rounded-[var(--shop-radius)] border border-input bg-card px-6 font-semibold disabled:opacity-50"
const link = "inline-flex min-h-11 items-center justify-center text-sm font-medium underline underline-offset-4"

interface Props {
  slug: string
  token: string
  shopName: string
  locale: string
  labels: CheckoutLabels
  cashOnDelivery: boolean
}

/** Suivi du paiement Wave d'une commande : ouverture, attente, puis résultat. */
export function PaymentScreen(props: Props) {
  // Le reçu et la demande d'ouverture sont dans le navigateur : rien à dire au rendu serveur.
  return useMounted() ? <Payment {...props} /> : null
}

interface Reading {
  /** `undefined` : rien encore lu. */
  payment?: PaymentState | null
  elapsed: number
  offline: boolean
}

const unread: Reading = { elapsed: 0, offline: false }

/** Lit le paiement tant que son résultat peut changer ; en pause quand la page n'est pas regardée. */
function usePayment(token: string, ordered: boolean) {
  const [reading, setReading] = useState<Reading>(unread)
  const [round, setRound] = useState(0)

  useEffect(() => {
    const started = Date.now()
    let stopped = false
    let timer: number | undefined
    let running = false
    let over = false
    let last: PaymentState | null = null

    async function read() {
      window.clearTimeout(timer)
      if (running || over || stopped || document.hidden) return
      running = true
      const result = await readPayment(token).catch(() => ({ ok: false, reason: "error" }) as const)
      running = false
      if (stopped) return
      const elapsed = Date.now() - started
      let delay: number | null
      if (result.ok) {
        last = result.payment
        setReading({ payment: last, elapsed, offline: false })
        delay = nextPollDelay(last, elapsed, ordered)
        over = delay === null
      } else {
        setReading((current) => ({ ...current, offline: true }))
        delay = result.reason === "busy" ? 15_000 : 5_000
      }
      if (delay !== null) timer = window.setTimeout(() => void read(), delay)
    }

    const resume = () => void read()
    timer = window.setTimeout(resume, 0)
    document.addEventListener("visibilitychange", resume)
    return () => {
      stopped = true
      window.clearTimeout(timer)
      document.removeEventListener("visibilitychange", resume)
    }
  }, [token, ordered, round])

  /** Relit depuis le début (nouvel essai, ou « Réessayer »). */
  const restart = useCallback(() => {
    setReading(unread)
    setRound((value) => value + 1)
  }, [])

  return { ...reading, restart }
}

function Payment({ slug, token, shopName, locale, labels, cashOnDelivery }: Props) {
  const t = labels.online
  const router = useRouter()
  const cart = useCart()
  const [order] = useState<PlacedOrder | null>(() => {
    const receipt = loadReceipt(slug)
    return receipt?.paymentToken === token ? receipt : null
  })
  const { payment, elapsed, offline, restart } = usePayment(token, order !== null)
  const [opening, setOpening] = useState(() => openingRequested(token))
  const [leaving, setLeaving] = useState(false)
  const [busy, setBusy] = useState(false)
  const [refused, setRefused] = useState(false)

  const read: PaymentScreenName = payment === undefined ? "opening" : paymentScreen(payment, elapsed, order !== null)
  const screen = leaving ? "opening" : read
  const redirectUrl = payment?.redirectUrl

  useEffect(() => {
    if (read !== "opening" && read !== "waiting") forgetOpening()
    if (read !== "waiting" || !redirectUrl || !openingRequested(token)) return
    const timer = window.setTimeout(() => {
      forgetOpening()
      setLeaving(true)
      leaveFor(redirectUrl)
    }, 0)
    return () => window.clearTimeout(timer)
  }, [read, redirectUrl, token])

  useEffect(() => {
    if (!leaving) return
    const back = () => {
      setLeaving(false)
      setOpening(false)
    }
    const timer = window.setTimeout(back, LEAVING_MILLIS)
    // Retour arrière depuis Wave : la page est rendue telle qu'on l'a quittée.
    window.addEventListener("pageshow", back)
    return () => {
      window.clearTimeout(timer)
      window.removeEventListener("pageshow", back)
    }
  }, [leaving])

  useEffect(() => {
    if (read === "success") clearDraft(slug)
  }, [read, slug])

  async function retry() {
    if (!payment?.retryable) {
      restart()
      return
    }
    setBusy(true)
    setRefused(false)
    const result = await retryPayment(token).catch(() => ({ ok: false, reason: "error" }) as const)
    setBusy(false)
    if (result.ok) {
      requestOpening(token)
      setOpening(true)
    } else {
      setRefused(true)
    }
    restart()
  }

  /** La commande impayée sera annulée : le panier est repris pour en passer une autre. */
  async function orderAgain(method: PaymentMethod) {
    if (!order) return
    setBusy(true)
    if (cart.lines.length === 0) {
      await cart.update(() =>
        order.lines.map((line) => ({
          productId: line.productId,
          variantId: line.variantId,
          quantity: line.quantity,
          seenPriceAmount: line.unitPriceAmount,
        })),
      )
    }
    storeDraft(slug, { ...loadDraft(slug), payment: method })
    router.push("/commande/paiement")
  }

  const amount = payment ? formatMoney(payment.grossAmount, payment.currency) : ""
  const fee = payment ? formatMoney(payment.feeAmount, payment.currency) : ""
  const retryButton = (
    <button type="button" onClick={() => void retry()} disabled={busy} className={primary}>
      {t.retry}
    </button>
  )
  const cashButton = cashOnDelivery && order && (
    <div className="flex flex-col gap-2">
      <button type="button" onClick={() => void orderAgain("CASH_ON_DELIVERY")} disabled={busy} className={secondary}>
        {t.payOnDelivery}
      </button>
      <p className="text-sm text-muted-foreground">{t.payOnDeliveryHint}</p>
    </div>
  )
  const againButton = order && (
    <button type="button" onClick={() => void orderAgain("WAVE")} disabled={busy} className={primary}>
      {t.orderAgain}
    </button>
  )
  const contact = (
    <a href="/contact" className={link}>
      {t.contact}
    </a>
  )
  const shopLink = (
    <a href="/produits" className={link}>
      {labels.confirmation.backToShop}
    </a>
  )

  const views: Record<PaymentScreenName, { title: string; text: string; body?: ReactNode }> = {
    opening: opening
      ? { title: t.openingTitle, text: t.openingText }
      : { title: t.checkingTitle, text: t.checkingText },
    waiting: {
      title: t.waitingTitle,
      text: fill(t.waitingText, { total: amount, shop: shopName }),
      body: payment && (
        <>
          <p className="text-sm text-muted-foreground">{fill(t.feeIncluded, { fee })}</p>
          <Reservation expiresAt={payment.expiresAt} locale={locale} labels={labels} />
          {redirectUrl && (
            <a href={redirectUrl} className={primary}>
              {t.openWave}
            </a>
          )}
          <p className="text-xs text-muted-foreground">{t.secret}</p>
        </>
      ),
    },
    success: {
      title: t.successTitle,
      text: fill(t.successText, { total: amount, shop: shopName }),
      body: (
        <>
          {order && <p className="font-semibold">{fill(labels.confirmation.number, { number: order.number })}</p>}
          {order?.trackingToken && (
            <a href={`/suivi/${order.trackingToken}`} className={primary}>
              {labels.confirmation.trackingOpen}
            </a>
          )}
          {shopLink}
        </>
      ),
    },
    failed: {
      title: t.failedTitle,
      text: t.failedText,
      body: (
        <>
          {payment?.retryable ? retryButton : againButton}
          {cashButton}
          {shopLink}
        </>
      ),
    },
    timeout: {
      title: t.timeoutTitle,
      text: t.timeoutText,
      body: (
        <>
          {againButton}
          {contact}
          {shopLink}
        </>
      ),
    },
    unavailable: {
      title: t.unavailableTitle,
      text: t.unavailableText,
      body: (
        <>
          {payment?.status === "REQUEST_FAILED" && !payment.retryable ? againButton : retryButton}
          {cashButton}
          {shopLink}
        </>
      ),
    },
    mismatch: {
      title: t.mismatchTitle,
      text: t.mismatchText,
      body: (
        <>
          {contact}
          {shopLink}
        </>
      ),
    },
    missing: { title: t.missingTitle, text: t.missingText, body: shopLink },
  }
  const view = views[screen]
  const spinning = screen === "opening" || screen === "waiting"

  return (
    <div className="mx-auto flex w-full max-w-xl flex-col gap-6">
      <CheckoutSteps current={3} labels={labels} />
      <section className="flex flex-col items-stretch gap-4 rounded-[var(--shop-radius)] bg-card p-5 text-center">
        {spinning && (
          <span
            aria-hidden
            className="size-10 animate-spin self-center rounded-full border-4 border-border border-t-[var(--shop-color)] motion-reduce:animate-none"
          />
        )}
        <div role="status" className="flex flex-col gap-3">
          <h1 className="text-2xl font-semibold tracking-tight text-balance">{view.title}</h1>
          <p className="text-pretty text-muted-foreground">{view.text}</p>
        </div>
        {view.body}
        <p role="alert" className="text-sm text-destructive empty:hidden">
          {offline ? t.offline : refused ? t.retryRefused : null}
        </p>
      </section>
    </div>
  )
}

/** Temps restant avant la fin de la réservation. Le compte à rebours n'est pas lu à voix haute à chaque seconde. */
function Reservation({ expiresAt, locale, labels }: { expiresAt: string; locale: string; labels: CheckoutLabels }) {
  const end = Date.parse(expiresAt)
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [])
  const time = new Intl.DateTimeFormat(locale, { timeStyle: "short" }).format(end)
  return (
    <p className="self-center rounded-full bg-muted px-4 py-2 text-sm">
      <span aria-hidden>
        {labels.online.reservedFor} <span className="font-semibold tabular-nums">{countdown(end - now)}</span>
      </span>
      <span className="sr-only">{fill(labels.online.reservedUntil, { time })}</span>
    </p>
  )
}
