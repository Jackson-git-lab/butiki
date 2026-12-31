"use client"

import { Button } from "@butiki/ui/components/ui/button"
import { Field, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { COUNTRIES, phoneDigits } from "@butiki/ui/lib/countries"
import { useLocale, useTranslations } from "next-intl"
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react"
import { sendCode, signOut, verifyCode, type Channel } from "../app/boutique/[slug]/(shop)/mes-donnees/actions"
import { failureText } from "../lib/my-data-messages"
import { MyAccount } from "./my-account"
import { MyFactor } from "./my-factor"

const countryOf = (code: string) => COUNTRIES.find((c) => c.code === code) ?? COUNTRIES[0]!

type Step = "identify" | "code" | "factor" | "account"
type Props = {
  initialStep: "identify" | "factor" | "account"
  /** Faux tant qu'aucun fournisseur de SMS n'est branché. */
  phoneOpen: boolean
  country: string
  shopPhone: string | null
  privacyUrl: string
}

const EMAIL = /^[^\s@]+@[^\s@]+\.[a-z]{2,}$/i

/** Connexion par code reçu, puis les actions sur le compte. */
export function MyData({ initialStep, phoneOpen, country: shopCountry, shopPhone, privacyUrl }: Props) {
  const t = useTranslations("vitrine.myData")
  const factor = useTranslations("common.secondFactor")
  const locale = useLocale()
  const [step, setStep] = useState<Step>(initialStep)
  const [channel, setChannel] = useState<Channel>("email")
  const [country, setCountry] = useState(() => countryOf(shopCountry))
  const [email, setEmail] = useState("")
  const [phone, setPhone] = useState("")
  const [code, setCode] = useState("")
  const [address, setAddress] = useState("")
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const heading = useRef<HTMLHeadingElement>(null)
  const input = useRef<HTMLInputElement>(null)
  const moved = useRef(false)

  // Chaque nouvelle étape reçoit le focus ; pas à l'arrivée sur la page.
  useEffect(() => {
    if (moved.current) heading.current?.focus()
  }, [step])
  useEffect(() => {
    if (error) input.current?.focus()
  }, [error])

  function go(next: Step, message: string | null = null) {
    moved.current = true
    setError(null)
    setNotice(message)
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
      if (result.ok) go(result.data.factor ? "factor" : "account")
      else {
        setCode("")
        setError(failureText(t, result.failure))
      }
    })
  }

  const leave = (message: string | null = null) =>
    run(async () => {
      await signOut()
      go("identify", message)
    })

  const title = (text: string) => (
    <h2 ref={heading} tabIndex={-1} className="text-xl font-semibold tracking-tight outline-none">
      {text}
    </h2>
  )
  const link = "inline-flex min-h-11 items-center underline underline-offset-4"

  let content: ReactNode
  if (step === "account") {
    content = (
      <>
        {title(t("accountTitle"))}
        <MyAccount onSignedOut={leave} privacyUrl={privacyUrl} />
        <Button variant="outline" className="min-h-11 self-start" disabled={busy} onClick={() => void leave()}>
          {t("signOut")}
        </Button>
      </>
    )
  } else if (step === "factor") {
    content = (
      <>
        {title(t("factorTitle"))}
        <MyFactor onVerified={() => go("account")} />
        <Button variant="outline" className="min-h-11 self-start" disabled={busy} onClick={() => void leave()}>
          {factor("signOut")}
        </Button>
      </>
    )
  } else if (step === "code") {
    content = (
      <form noValidate className="flex flex-col gap-4" onSubmit={verify}>
        {title(t("codeTitle"))}
        <p className="wrap-anywhere">{t("codeSent", { address })}</p>
        <Field data-invalid={!!error || undefined}>
          <FieldLabel htmlFor="my-code">{t("code")}</FieldLabel>
          <Input
            ref={input}
            id="my-code"
            className="h-12 text-base"
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            value={code}
            onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))}
            aria-invalid={!!error || undefined}
          />
          {error && <FieldError>{error}</FieldError>}
        </Field>
        <Button type="submit" className="min-h-11" disabled={busy}>
          {t("verify")}
        </Button>
        <Button type="button" variant="link" className="min-h-11" onClick={() => go("identify")}>
          {t("change")}
        </Button>
      </form>
    )
  } else {
    content = (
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
          <Field>
            <FieldLabel htmlFor="my-country">{t("country")}</FieldLabel>
            <select
              id="my-country"
              className="h-12 w-full rounded-lg border border-input bg-card px-3 text-base"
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
          </Field>
        )}
        <Field data-invalid={!!error || undefined}>
          <FieldLabel htmlFor="my-address">{t(channel === "email" ? "email" : "phone")}</FieldLabel>
          <Input
            // La clé change avec le moyen : le navigateur propose la bonne saisie automatique.
            key={channel}
            ref={input}
            id="my-address"
            className="h-12 text-base"
            type={channel === "email" ? "email" : "tel"}
            autoComplete={channel === "email" ? "email" : "tel-national"}
            value={channel === "email" ? email : phone}
            onChange={(e) => (channel === "email" ? setEmail : setPhone)(e.target.value)}
            aria-invalid={!!error || undefined}
          />
          {error && <FieldError>{error}</FieldError>}
        </Field>
        <Button type="submit" className="min-h-11" disabled={busy}>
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

  return <div className="flex flex-col gap-4">{content}</div>
}
