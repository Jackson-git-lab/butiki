"use client"

import { formatMoney } from "@butiki/ui/lib/utils"
import { useLocale, useTranslations } from "next-intl"
import { useEffect, useEffectEvent, useRef, useState, type ReactNode } from "react"
import {
  loadAddresses,
  loadOrder,
  loadOrders,
  sendCode,
  signOut,
  startAccount,
  verifyCode,
  verifyFactor,
  type BuyerOrder,
  type BuyerOrderPage,
  type BuyerOrderSummary,
  type Start,
} from "../app/boutique/[slug]/(shop)/compte/actions"
import type { Failure } from "../lib/api-session"
import { clearDraft, type BuyerAddress } from "../lib/checkout"
import { failureText } from "../lib/my-data-messages"
import { Button } from "./my-controls"
import { MyFactor } from "./my-factor"
import { SignIn } from "./sign-in"

type Step = "loading" | "failed" | Start["step"]

/** Compte acheteur : connexion, puis les commandes et les adresses de cette boutique. */
export function BuyerAccount({
  slug,
  country,
  shopPhone,
  privacyUrl,
}: {
  slug: string
  country: string
  shopPhone: string | null
  privacyUrl: string
}) {
  const t = useTranslations("vitrine.buyer")
  const signIn = useTranslations("vitrine.myData")
  const factor = useTranslations("common.secondFactor")
  const [step, setStep] = useState<Step>("loading")
  const [phoneOpen, setPhoneOpen] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  // Vrai après un premier changement d'étape : chaque nouvelle étape reçoit alors le focus.
  const [moved, setMoved] = useState(false)
  const heading = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    if (moved) heading.current?.focus()
  }, [step, moved])

  function go(next: Step, message: string | null = null) {
    setMoved(true)
    setNotice(message)
    setStep(next)
  }

  function started(result: Awaited<ReturnType<typeof startAccount>>) {
    if (!result.ok) return setStep("failed")
    setPhoneOpen(result.data.phoneOpen)
    setStep(result.data.step)
  }

  const arrive = useEffectEvent(started)
  useEffect(() => {
    let active = true
    startAccount().then(
      (result) => active && arrive(result),
      () => active && setStep("failed"),
    )
    return () => {
      active = false
    }
  }, [])

  async function leave(message: string | null = null) {
    setBusy(true)
    try {
      await signOut()
      // Un appareil partagé ne garde pas l'adresse saisie.
      clearDraft(slug)
      go("identify", message)
    } catch {
      // Réseau coupé : la session reste affichée, le bouton redevient actif.
    } finally {
      setBusy(false)
    }
  }

  /** La session ne permet plus de lire : nouvelle connexion, ou second facteur à saisir. */
  function refused(failure: Failure) {
    if (failure.code === "auth.required") return go("identify", signIn("expired"))
    if (failure.code === "mfa.required") return go("factor")
    return false
  }

  const title = (text: string) => (
    <h2 ref={heading} tabIndex={-1} className="text-xl font-semibold tracking-tight outline-none">
      {text}
    </h2>
  )

  let content: ReactNode
  if (step === "loading") {
    content = <p role="status">{t("loading")}</p>
  } else if (step === "failed") {
    content = (
      <>
        <p role="alert">{signIn("errors.unavailable")}</p>
        <Button
          variant="outline"
          className="self-start"
          onClick={() => {
            setStep("loading")
            startAccount().then(started, () => setStep("failed"))
          }}
        >
          {t("retry")}
        </Button>
      </>
    )
  } else if (step === "identify") {
    content = (
      <>
        <p className="text-muted-foreground">{t("intro")}</p>
        <SignIn
          sendCode={sendCode}
          verifyCode={verifyCode}
          phoneOpen={phoneOpen}
          country={country}
          shopPhone={shopPhone}
          privacyUrl={privacyUrl}
          notice={notice}
          focusOnMount={moved}
          onSignedIn={(pending) => go(pending ? "factor" : "account")}
        />
      </>
    )
  } else if (step === "factor") {
    content = (
      <>
        {title(signIn("factorTitle"))}
        <MyFactor verify={verifyFactor} onVerified={() => go("account")} />
        <Button variant="outline" className="self-start" disabled={busy} onClick={() => void leave()}>
          {factor("signOut")}
        </Button>
      </>
    )
  } else {
    content = (
      <>
        {title(t("ordersTitle"))}
        <p className="text-sm text-muted-foreground">{t("guestNote")}</p>
        <Orders slug={slug} onRefused={refused} />
        <Addresses slug={slug} />
        <div className="flex flex-wrap items-center gap-4">
          <Button variant="outline" disabled={busy} onClick={() => void leave()}>
            {signIn("signOut")}
          </Button>
          <a href="/mes-donnees" className="inline-flex min-h-11 items-center underline underline-offset-4">
            {t("myData")}
          </a>
        </div>
      </>
    )
  }

  return <div className="flex flex-col gap-4">{content}</div>
}

function Orders({ slug, onRefused }: { slug: string; onRefused: (failure: Failure) => unknown }) {
  const t = useTranslations("vitrine.buyer")
  const signIn = useTranslations("vitrine.myData")
  const [orders, setOrders] = useState<BuyerOrderSummary[]>()
  const [next, setNext] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  function received(result: Awaited<ReturnType<typeof loadOrders>>) {
    if (!result.ok) {
      if (onRefused(result.failure) === false) setError(failureText(signIn, result.failure))
      return
    }
    const page: BuyerOrderPage = result.data
    setError(null)
    setOrders((known) => (page.page === 0 ? page.items : [...(known ?? []), ...page.items]))
    setNext(page.page + 1 < page.totalPages ? page.page + 1 : null)
  }

  const load = (page: number) => {
    setBusy(true)
    return loadOrders(slug, page)
      .then(received, () => setError(signIn("errors.offline")))
      .finally(() => setBusy(false))
  }

  const first = useEffectEvent(received)
  const offline = useEffectEvent(() => setError(signIn("errors.offline")))
  useEffect(() => {
    let active = true
    loadOrders(slug, 0).then(
      (result) => active && first(result),
      () => active && offline(),
    )
    return () => {
      active = false
    }
  }, [slug])

  return (
    <div className="flex flex-col gap-3">
      {!orders && !error && <p role="status">{t("loading")}</p>}
      {orders?.length === 0 && <p>{t("noOrders")}</p>}
      {!!orders?.length && (
        <ul className="flex flex-col gap-3">
          {orders.map((order) => (
            <li key={order.id}>
              <Order slug={slug} order={order} onRefused={onRefused} />
            </li>
          ))}
        </ul>
      )}
      {next !== null && (
        <Button variant="outline" className="self-start" disabled={busy} onClick={() => void load(next)}>
          {t("more")}
        </Button>
      )}
      {error && (
        <div className="flex flex-col items-start gap-2">
          <p role="alert" className="text-sm text-danger">
            {error}
          </p>
          <Button variant="outline" disabled={busy} onClick={() => void load(next ?? 0)}>
            {t("retry")}
          </Button>
        </div>
      )}
    </div>
  )
}

function Order({
  slug,
  order,
  onRefused,
}: {
  slug: string
  order: BuyerOrderSummary
  onRefused: (failure: Failure) => unknown
}) {
  const t = useTranslations("vitrine.buyer")
  const signIn = useTranslations("vitrine.myData")
  const tracking = useTranslations("vitrine.tracking")
  const locale = useLocale()
  const [open, setOpen] = useState(false)
  const [detail, setDetail] = useState<BuyerOrder>()
  const [error, setError] = useState<string | null>(null)
  // Une commande à retirer n'est ni « expédiée » ni « livrée ».
  const status =
    order.deliveryMethod === "PICKUP" && (order.status === "SHIPPED" || order.status === "DELIVERED")
      ? (`${order.status}_PICKUP` as const)
      : order.status

  function toggle() {
    setOpen(!open)
    if (open || detail) return
    setError(null)
    loadOrder(slug, order.id).then(
      (result) => {
        if (result.ok) setDetail(result.data)
        else if (onRefused(result.failure) === false) setError(failureText(signIn, result.failure))
      },
      () => setError(signIn("errors.offline")),
    )
  }

  const delivery = detail?.delivery
  return (
    <article className="flex flex-col gap-2 rounded-[var(--shop-radius)] bg-card p-4 text-sm">
      <h3 className="font-semibold">{t("orderNumber", { number: order.number })}</h3>
      <p className="text-muted-foreground">
        {new Date(order.createdAt).toLocaleDateString(locale, { dateStyle: "long" })} · {tracking(`status.${status}`)}
      </p>
      <p>
        {tracking("items", { count: order.itemCount })} ·{" "}
        <span className="font-medium tabular-nums">{formatMoney(order.payableAmount, order.currency)}</span>
      </p>
      <Button
        variant="link"
        className="self-start"
        aria-expanded={open}
        aria-label={t(open ? "hideOrder" : "showOrder", { number: order.number })}
        onClick={toggle}
      >
        {t(open ? "hide" : "show")}
      </Button>
      {open && (
        <div className="flex flex-col gap-2 border-t border-border pt-2">
          {!detail && !error && <p role="status">{t("loading")}</p>}
          {error && (
            <p role="alert" className="text-danger">
              {error}
            </p>
          )}
          {detail && (
            <ul className="flex flex-col gap-1">
              {detail.lines.map((line) => (
                <li key={`${line.productId}-${line.variantId}`} className="flex justify-between gap-4">
                  <span>
                    {line.variantLabel
                      ? tracking("itemVariant", {
                          name: line.name,
                          variant: line.variantLabel,
                          quantity: line.quantity,
                        })
                      : tracking("item", { name: line.name, quantity: line.quantity })}
                  </span>
                  <span className="tabular-nums">{formatMoney(line.totalAmount, detail.currency)}</span>
                </li>
              ))}
            </ul>
          )}
          {delivery && (
            <p className="text-muted-foreground">
              {delivery.method === "HOME"
                ? [tracking("delivery.HOME"), delivery.district, delivery.area, delivery.landmark]
                    .filter(Boolean)
                    .join(", ")
                : [tracking("delivery.PICKUP"), delivery.pickupName, delivery.pickupAddress].filter(Boolean).join(", ")}
            </p>
          )}
        </div>
      )}
    </article>
  )
}

/** Les adresses saisies sur ses propres commandes ; section absente s'il n'y en a pas. */
function Addresses({ slug }: { slug: string }) {
  const t = useTranslations("vitrine.buyer")
  const [addresses, setAddresses] = useState<BuyerAddress[]>([])

  useEffect(() => {
    let active = true
    loadAddresses(slug).then(
      (result) => active && result.ok && setAddresses(result.data),
      () => {},
    )
    return () => {
      active = false
    }
  }, [slug])

  if (!addresses.length) return null
  return (
    <div className="flex flex-col gap-2">
      <h2 className="text-xl font-semibold tracking-tight">{t("addressesTitle")}</h2>
      <ul className="flex flex-col gap-2 text-sm">
        {addresses.map((address) => (
          <li
            key={`${address.area}|${address.district}|${address.landmark}`}
            className="rounded-[var(--shop-radius)] bg-card p-4"
          >
            {[address.district, address.area, address.landmark].filter(Boolean).join(", ")}
          </li>
        ))}
      </ul>
    </div>
  )
}
