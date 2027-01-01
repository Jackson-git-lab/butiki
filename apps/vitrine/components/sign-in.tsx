"use client"

import { COUNTRIES, phoneDigits } from "@butiki/ui/lib/countries"
import { useLocale, useTranslations } from "next-intl"
import { useEffect, useRef, useState, type FormEvent } from "react"
import type { Result } from "../lib/api-session"
import { failureText } from "../lib/my-data-messages"
import type { Channel } from "../lib/sign-in"
import { Button, Field } from "./my-controls"

const countryOf = (code: string) => COUNTRIES.find((c) => c.code === code) ?? COUNTRIES[0]!

const EMAIL = /^[^\s@]+@[^\s@]+\.[a-z]{2,}$/i

type Props = {
  sendCode: (channel: Channel, address: string, locale: string) => Promise<Result<unknown>>
  verifyCode: (channel: Channel, address: string, code: string) => Promise<Result<{ factor: boolean }>>
  /** Faux tant qu'aucun fournisseur de SMS n'est branché. */
  phoneOpen: boolean
  country: string
  shopPhone: string | null
  privacyUrl: string
  notice?: string | null
  focusOnMount?: boolean
  onSignedIn: (factorPending: boolean) => void
}

/** Saisie du contact, puis du code reçu. */
export function SignIn({
  sendCode,
  verifyCode,
  phoneOpen,
  country: shopCountry,
  shopPhone,
  privacyUrl,
  notice,
  focusOnMount = false,
  onSignedIn,
}: Props) {
  const t = useTranslations("vitrine.myData")
  const locale = useLocale()
  const [step, setStep] = useState<"identify" | "code">("identify")
  const [channel, setChannel] = useState<Channel>("email")
  const [country, setCountry] = useState(() => countryOf(shopCountry))
  const [email, setEmail] = useState("")
  const [phone, setPhone] = useState("")
  const [code, setCode] = useState("")
  const [address, setAddress] = useState("")
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const heading = useRef<HTMLHeadingElement>(null)
  const input = useRef<HTMLInputElement>(null)
  const moved = useRef(focusOnMount)

  useEffect(() => {
    if (moved.current) heading.current?.focus()
  }, [step])
  useEffect(() => {
    if (error) input.current?.focus()
  }, [error])

  function go(next: "identify" | "code") {
    moved.current = true
    setError(null)
    setCode("")
    setStep(next)
  }

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setError(null)
    try {
      await action()
    } catch {
      // L'action serveur n'a pas pu partir : réseau coupé, le plus souvent.
      setError(t("errors.offline"))
    } finally {
      setBusy(false)
    }
  }

  function send(event: FormEvent) {
    event.preventDefault()
    const digits = phoneDigits(phone, country)
    if (channel === "email" && !EMAIL.test(email.trim())) return setError(t("errors.email"))
    if (channel === "sms" && digits.length !== country.digits) {
      return setError(t("errors.phone", { digits: country.digits }))
    }
    const to = channel === "email" ? email.trim().toLowerCase() : `+${country.dial}${digits}`
    void run(async () => {
      const result = await sendCode(channel, to, locale)
      // Un code parti il y a peu reste valable : on passe à sa saisie.
      if (result.ok || result.failure.code === "otp.resend-too-soon") {
        setAddress(to)
        go("code")
      } else setError(failureText(t, result.failure))
    })
  }

  function verify(event: FormEvent) {
    event.preventDefault()
    if (code.length !== 6) return setError(t("errors.codeLength"))
    void run(async () => {
      const result = await verifyCode(channel, address, code)
      if (result.ok) onSignedIn(result.data.factor)
      else {
        setCode("")
        setError(failureText(t, result.failure))
      }
    })
  }

  const title = (text: string) => (
    <h2 ref={heading} tabIndex={-1} className="text-xl font-semibold tracking-tight outline-none">
      {text}
    </h2>
  )
  const link = "inline-flex min-h-11 items-center underline underline-offset-4"

  if (step === "code") {
    return (
      <form noValidate className="flex flex-col gap-4" onSubmit={verify}>
        {title(t("codeTitle"))}
        <p className="wrap-anywhere">{t("codeSent", { address })}</p>
        <Field
          ref={input}
          id="my-code"
          label={t("code")}
          error={error}
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          value={code}
          onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))}
        />
        <Button type="submit" disabled={busy}>
          {t("verify")}
        </Button>
        <Button variant="link" onClick={() => go("identify")}>
          {t("change")}
        </Button>
      </form>
    )
  }

  return (
    <form noValidate className="flex flex-col gap-4" onSubmit={send}>
      {title(t("identify"))}
      {notice && <p role="status">{notice}</p>}
      {phoneOpen && (
        <fieldset className="flex flex-wrap gap-x-6">
          <legend className="mb-1 text-sm font-medium">{t("channel")}</legend>
          {(["email", "sms"] as const).map((value) => (
            <label key={value} className="flex min-h-11 items-center gap-2">
              <input
                type="radio"
                name="channel"
                checked={channel === value}
                onChange={() => {
                  setChannel(value)
                  setError(null)
                }}
              />
              {t(value === "email" ? "byEmail" : "bySms")}
            </label>
          ))}
        </fieldset>
      )}
      {channel === "sms" && (
        <div className="flex flex-col gap-1.5">
          <label htmlFor="my-country" className="text-sm font-medium">
            {t("country")}
          </label>
          <select
            id="my-country"
            className="h-12 w-full rounded-[var(--shop-radius)] bg-background px-3 text-base shadow-[inset_0_0_0_1px_var(--border)]"
            value={country.code}
            onChange={(e) => {
              setCountry(countryOf(e.target.value))
              setPhone("")
            }}
          >
            {COUNTRIES.map((c) => (
              <option key={c.code} value={c.code}>
                {c.name} (+{c.dial})
              </option>
            ))}
          </select>
        </div>
      )}
      <Field
        // La clé change avec le moyen : le navigateur propose la bonne saisie automatique.
        key={channel}
        ref={input}
        id="my-address"
        label={t(channel === "email" ? "email" : "phone")}
        error={error}
        type={channel === "email" ? "email" : "tel"}
        autoComplete={channel === "email" ? "email" : "tel-national"}
        value={channel === "email" ? email : phone}
        onChange={(e) => (channel === "email" ? setEmail : setPhone)(e.target.value)}
      />
      <Button type="submit" disabled={busy}>
        {t("send")}
      </Button>
      {!phoneOpen && (
        <div className="flex flex-col items-start gap-1 text-sm">
          <p className="text-muted-foreground">{t("noSms")}</p>
          {shopPhone && (
            <a href={`tel:${shopPhone.replace(/[^\d+]/g, "")}`} className={link}>
              {t("shopContact", { contact: shopPhone })}
            </a>
          )}
          <a href={privacyUrl} className={link}>
            {t("butikiContact")}
          </a>
        </div>
      )}
    </form>
  )
}
