"use client"

import { Button } from "@butiki/ui/components/ui/button"
import { useLocale, useTranslations } from "next-intl"
import { useEffect, useEffectEvent, useRef, useState } from "react"
import {
  cancelDeletion,
  exportData,
  loadAccount,
  requestDeletion,
  type Account,
} from "../app/boutique/[slug]/(shop)/mes-donnees/actions"
import type { Failure } from "../lib/my-data"
import { failureText } from "../lib/my-data-messages"
import { MyFactor } from "./my-factor"

const REASONS = {
  "shop-open": "shopOpen",
  "shop-not-purged": "shopNotPurged",
  "orders-in-progress": "ordersInProgress",
  "platform-role": "platformRole",
} as const

type Action = "download" | "request" | "cancel"

function save(json: string, name: string) {
  const url = URL.createObjectURL(new Blob([json], { type: "application/json" }))
  const link = document.createElement("a")
  link.href = url
  link.download = name
  link.click()
  URL.revokeObjectURL(url)
}

/** Télécharger ses données, demander ou annuler la suppression du compte. */
export function MyAccount({
  privacyUrl,
  onSignedOut,
}: {
  privacyUrl: string
  /** Session perdue, ou reconnexion nécessaire : retour à la saisie, avec le message. */
  onSignedOut: (message: string) => unknown
}) {
  const t = useTranslations("vitrine.myData")
  const d = useTranslations("common.accountDeletion")
  const locale = useLocale()
  const [account, setAccount] = useState<Account>()
  const [loadFailed, setLoadFailed] = useState(false)
  const [busy, setBusy] = useState<Action | null>(null)
  const [done, setDone] = useState(false)
  const [confirming, setConfirming] = useState(false)
  // Action refusée faute d'authentification récente : elle reprend après le code.
  const [waiting, setWaiting] = useState<Action | null>(null)
  const [error, setError] = useState<{ action: Action; message: string } | null>(null)
  const alert = useRef<HTMLParagraphElement>(null)
  const status = useRef<HTMLParagraphElement>(null)
  const confirmTitle = useRef<HTMLHeadingElement>(null)
  const focusStatus = useRef(false)

  function loaded(result: Awaited<ReturnType<typeof loadAccount>>) {
    if (result.ok) setAccount(result.data)
    else if (result.failure.code === "auth.required") void onSignedOut(t("expired"))
    else setLoadFailed(true)
  }

  async function load() {
    setLoadFailed(false)
    try {
      loaded(await loadAccount())
    } catch {
      setLoadFailed(true)
    }
  }

  // Une seule lecture à l'arrivée : les fonctions reçues changent à chaque rendu du parent.
  const arrive = useEffectEvent(loaded)
  useEffect(() => {
    let active = true
    loadAccount().then(
      (result) => active && arrive(result),
      () => active && setLoadFailed(true),
    )
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    if (error) alert.current?.focus()
  }, [error])
  useEffect(() => {
    if (confirming) confirmTitle.current?.focus()
  }, [confirming])
  useEffect(() => {
    if (!focusStatus.current || !status.current) return
    focusStatus.current = false
    status.current.focus()
  }, [account, confirming])

  function refused(action: Action, failure: Failure) {
    if (failure.code === "auth.required") return void onSignedOut(t("expired"))
    if (failure.code === "auth.reauthentication-required" || failure.code === "mfa.required") {
      return account?.mfaEnabled ? setWaiting(action) : void onSignedOut(t("signInAgain"))
    }
    if (failure.code === "privacy.already-requested") {
      focusStatus.current = true
      setConfirming(false)
      return void load()
    }
    const message =
      failure.code === "privacy.platform-role"
        ? d("errors.platformRole")
        : failure.code === "privacy.deletion-started"
          ? d("errors.started")
          : failureText(t, failure)
    setError({ action, message })
  }

  async function run(action: Action) {
    setBusy(action)
    setError(null)
    setDone(false)
    try {
      if (action === "download") {
        const result = await exportData()
        if (!result.ok) return refused(action, result.failure)
        save(result.data.json, `butiki-data-${result.data.exportedAt.slice(0, 10)}.json`)
        setDone(true)
      } else if (action === "request") {
        const result = await requestDeletion()
        if (!result.ok) return refused(action, result.failure)
        focusStatus.current = true
        setConfirming(false)
        const { executeAt } = result.data
        const request = { status: "REQUESTED" as const, requestedAt: new Date().toISOString(), executeAt, reasons: [] }
        setAccount((a) => a && { ...a, deletion: { available: true, request } })
      } else {
        const result = await cancelDeletion()
        if (!result.ok) {
          await load()
          return refused(action, result.failure)
        }
        focusStatus.current = true
        setAccount((a) => {
          const request = a?.deletion?.request
          if (!a?.deletion || !request) return a
          const cancelled = { ...request, status: "CANCELLED" as const, reasons: [] }
          return { ...a, deletion: { ...a.deletion, request: cancelled } }
        })
      }
    } catch {
      setError({ action, message: t("errors.offline") })
    } finally {
      setBusy(null)
    }
  }

  const deletion = account?.deletion
  const request = deletion?.request
  const pending = request?.status === "REQUESTED" || request?.status === "RUNNING"
  const day = (iso: string) => new Date(iso).toLocaleDateString(locale, { dateStyle: "long" })
  const failureOf = (...actions: Action[]) =>
    error &&
    actions.includes(error.action) && (
      <p ref={alert} role="alert" tabIndex={-1} className="text-sm text-danger">
        {error.message}
      </p>
    )

  if (waiting) {
    return (
      <MyFactor
        onVerified={() => {
          setWaiting(null)
          return run(waiting)
        }}
      />
    )
  }

  return (
    <div className="flex flex-col gap-8">
      <section className="flex flex-col items-start gap-3">
        <h3 className="font-semibold">{t("download.title")}</h3>
        <p className="text-sm text-muted-foreground">{t("download.description")}</p>
        <Button className="min-h-11" disabled={!!busy} onClick={() => void run("download")}>
          {t(busy === "download" ? "download.preparing" : "download.action")}
        </Button>
        <p role="status" className="text-sm">
          {done ? t("download.done") : ""}
        </p>
        {failureOf("download")}
      </section>

      <section className="flex flex-col items-start gap-3 text-sm">
        <h3 className="text-base font-semibold">{d("title")}</h3>
        <p className="text-muted-foreground">{d("description")}</p>
        {!account && !loadFailed && <p>{d("loading")}</p>}
        {(loadFailed || (account && !deletion)) && (
          <>
            <p>{d("loadFailed")}</p>
            <Button variant="outline" className="min-h-11" onClick={() => void load()}>
              {d("retry")}
            </Button>
          </>
        )}
        {request && (
          <p ref={status} tabIndex={-1} className="font-medium">
            {d(`status.${request.status.toLowerCase() as Lowercase<typeof request.status>}`, {
              requested: day(request.requestedAt),
              date: day(request.executeAt),
            })}
          </p>
        )}
        {request && request.reasons.length > 0 && (
          <div>
            <p>{d("waiting")}</p>
            <ul className="list-disc pl-5 text-muted-foreground">
              {request.reasons.map((reason) => (
                <li key={reason}>{d(`reasons.${REASONS[reason as keyof typeof REASONS] ?? "other"}`)}</li>
              ))}
            </ul>
          </div>
        )}
        {deletion && !deletion.available && (
          <>
            <p>{d(pending ? "paused" : "unavailable")}</p>
            {!pending && (
              <a href={privacyUrl} className="inline-flex min-h-11 items-center underline underline-offset-4">
                {d("privacy")}
              </a>
            )}
          </>
        )}
        {request?.status === "REQUESTED" && (
          <Button variant="outline" className="min-h-11" disabled={!!busy} onClick={() => void run("cancel")}>
            {d("cancel")}
          </Button>
        )}
        {deletion?.available && !pending && request?.status !== "COMPLETED" && !confirming && (
          <Button
            variant="destructive"
            className="min-h-11"
            onClick={() => {
              setError(null)
              setConfirming(true)
            }}
          >
            {d("open")}
          </Button>
        )}
        {confirming && (
          <div className="flex flex-col gap-3 rounded-xl border border-border p-4">
            <h4 ref={confirmTitle} tabIndex={-1} className="font-semibold outline-none">
              {d("confirmTitle")}
            </h4>
            <p>{d("confirmIntro")}</p>
            <p>
              <strong>{d("erasedTitle")}</strong>
              <span className="block text-muted-foreground">{d("erasedList")}</span>
            </p>
            <p>
              <strong>{d("keptTitle")}</strong>
              <span className="block text-muted-foreground">{d("keptList")}</span>
            </p>
            <p className="text-muted-foreground">{d("shopFirst")}</p>
            <div className="flex flex-wrap gap-3">
              <Button variant="outline" className="min-h-11" disabled={!!busy} onClick={() => setConfirming(false)}>
                {d("keep")}
              </Button>
              <Button variant="destructive" className="min-h-11" disabled={!!busy} onClick={() => void run("request")}>
                {d(busy === "request" ? "sending" : "confirm")}
              </Button>
            </div>
          </div>
        )}
        {failureOf("request", "cancel")}
      </section>
    </div>
  )
}
