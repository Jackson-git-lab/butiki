import { ArrowLeft01Icon, Mail01Icon, SmartPhone01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Button } from "@butiki/ui/components/ui/button"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@butiki/ui/components/ui/select"
import {
  COUNTRIES,
  examplePhone,
  formatPhone,
  getCountry,
  intlPhone,
  phoneDigits,
  type Country,
} from "@butiki/ui/lib/countries"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { API_URL } from "../api"
import { AuthError, googleSignInUrl, sendCode, type Channel } from "./auth-api"
import { CodeStep } from "./code-step"
import { GoogleButton } from "./google-button"
import { failureMessage, lockedMessage } from "./messages"
import { usePhoneSignIn } from "./use-phone-sign-in"

type Step = "choice" | "email" | "phone" | "code"

const EMAIL = /^[^\s@]+@[^\s@]+\.[a-z]{2,}$/i

/**
 * Choix du moyen de connexion, partagé par « Se connecter » et « Créez votre boutique » : Google d'abord, puis
 * l'e-mail ou le téléphone, qui reçoivent un code à 6 chiffres. Le compte est créé à la première vérification.
 */
export function AuthChoice({
  mode,
  returnPath,
  initialError,
  onSignedIn,
}: {
  mode: "signIn" | "signUp"
  /** Page où revenir après Google. */
  returnPath: string
  /** Erreur à montrer en arrivant (retour de Google). */
  initialError?: string | null
  onSignedIn: (result: { newAccount: boolean }) => void
}) {
  const { t } = useTranslation()
  const phoneOpen = usePhoneSignIn()
  const [step, setStep] = useState<Step>("choice")
  const [country, setCountry] = useState<Country>(getCountry())
  const [email, setEmail] = useState("")
  const [phone, setPhone] = useState("")
  const [tried, setTried] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [sent, setSent] = useState<{ channel: Channel; address: string; display: string; resendIn: number }>()

  const emailError = !email.trim()
    ? t("backoffice.auth.errors.emailRequired")
    : EMAIL.test(email.trim())
      ? null
      : t("backoffice.auth.errors.emailInvalid")
  const phoneInvalid = t("backoffice.auth.errors.phoneInvalid", {
    digits: country.digits,
    example: formatPhone(examplePhone(country), country),
  })
  const phoneError = phoneDigits(phone, country).length === country.digits ? null : phoneInvalid

  if (step === "code" && sent) {
    return (
      <CodeStep
        channel={sent.channel}
        address={sent.address}
        display={sent.display}
        resendInSeconds={sent.resendIn}
        onBack={() => setStep(sent.channel === "email" ? "email" : "phone")}
        onSignedIn={onSignedIn}
      />
    )
  }

  if (step === "email" || step === "phone") {
    const isEmail = step === "email"
    const error = (tried ? (isEmail ? emailError : phoneError) : null) ?? serverError

    async function submit() {
      setTried(true)
      setServerError(null)
      if ((isEmail ? emailError : phoneError) || busy) return
      const channel: Channel = isEmail ? "email" : "sms"
      const address = isEmail ? email.trim().toLowerCase() : `+${country.dial}${phoneDigits(phone, country)}`
      const display = isEmail ? email.trim() : intlPhone(phone, country)
      setBusy(true)
      try {
        const result = await sendCode(channel, address)
        setSent({ channel, address, display, resendIn: result.resendInSeconds ?? 60 })
        setTried(false)
        setStep("code")
      } catch (e) {
        if (!(e instanceof AuthError)) throw e
        const failure = e.failure
        if (failure.kind === "problem" && failure.code === "otp.resend-too-soon") {
          // Un code est déjà parti il y a peu : on passe à sa saisie.
          setSent({ channel, address, display, resendIn: failure.retryAfterSeconds ?? 60 })
          setStep("code")
        } else if (failure.kind === "problem" && failure.code === "otp.locked") {
          setServerError(lockedMessage(failure.retryAfterSeconds ?? 15 * 60, t))
        } else if (failure.kind === "problem" && failure.code === "phone.invalid") {
          setServerError(phoneInvalid)
        } else {
          setServerError(failureMessage(failure, t))
        }
      } finally {
        setBusy(false)
      }
    }

    return (
      <form
        noValidate
        className="flex flex-col gap-4"
        onSubmit={(e) => {
          e.preventDefault()
          void submit()
        }}
      >
        {isEmail ? (
          <Field data-invalid={!!error || undefined}>
            <FieldLabel htmlFor="auth-email">{t("backoffice.auth.emailLabel")}</FieldLabel>
            <Input
              id="auth-email"
              type="email"
              inputMode="email"
              autoComplete="email"
              autoFocus
              className="h-12 text-base"
              placeholder="nom@gmail.com"
              value={email}
              onChange={(e) => {
                setEmail(e.target.value)
                setServerError(null)
              }}
              aria-invalid={!!error || undefined}
            />
            {error ? (
              <FieldError>{error}</FieldError>
            ) : (
              <FieldDescription>{t("backoffice.auth.emailHint")}</FieldDescription>
            )}
          </Field>
        ) : (
          <>
            <Field>
              <FieldLabel htmlFor="auth-country">{t("backoffice.auth.countryLabel")}</FieldLabel>
              <Select
                value={country.code}
                onValueChange={(code: string) => {
                  setCountry(COUNTRIES.find((c) => c.code === code) ?? country)
                  setPhone("")
                }}
              >
                <SelectTrigger id="auth-country" className="h-12 w-full text-base">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {COUNTRIES.map((c) => (
                    <SelectItem key={c.code} value={c.code}>
                      {c.name} <span className="text-muted-foreground tabular">+{c.dial}</span>
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </Field>
            <Field data-invalid={!!error || undefined}>
              <FieldLabel htmlFor="auth-phone">{t("backoffice.auth.phoneLabel")}</FieldLabel>
              <div className="flex gap-2">
                <span className="inline-flex h-12 items-center rounded-lg bg-secondary px-3 text-base tabular">
                  +{country.dial}
                </span>
                <Input
                  id="auth-phone"
                  type="tel"
                  inputMode="tel"
                  autoComplete="tel-national"
                  autoFocus
                  className="h-12 text-base tabular"
                  placeholder={formatPhone(examplePhone(country), country)}
                  value={formatPhone(phone, country)}
                  onChange={(e) => {
                    setPhone(phoneDigits(e.target.value, country))
                    setServerError(null)
                  }}
                  aria-invalid={!!error || undefined}
                />
              </div>
              {error ? (
                <FieldError>{error}</FieldError>
              ) : (
                <FieldDescription>{t("backoffice.auth.phoneHint")}</FieldDescription>
              )}
            </Field>
          </>
        )}
        <Button type="submit" size="xl" className="w-full" disabled={busy}>
          {t("backoffice.auth.sendCode")}
        </Button>
        <Button
          type="button"
          variant="ghost"
          className="w-full"
          onClick={() => {
            setTried(false)
            setServerError(null)
            setStep("choice")
          }}
        >
          <HugeiconsIcon icon={ArrowLeft01Icon} strokeWidth={2} />
          {t(mode === "signUp" ? "backoffice.auth.otherMethods.signUp" : "backoffice.auth.otherMethods.signIn")}
        </Button>
      </form>
    )
  }

  return (
    <div className="flex flex-col gap-3">
      {initialError && (
        <p role="alert" className="rounded-xl bg-danger-soft px-4 py-3 text-sm text-danger">
          {initialError}
        </p>
      )}
      <GoogleButton href={googleSignInUrl(API_URL, returnPath)} label={t("backoffice.auth.google")} />
      <div
        className="my-1 flex items-center gap-3 text-sm text-muted-foreground"
        role="separator"
        aria-label={t("backoffice.auth.or")}
      >
        <span className="h-px flex-1 bg-border" />
        {t("backoffice.auth.or")}
        <span className="h-px flex-1 bg-border" />
      </div>
      <Button
        type="button"
        variant="outline"
        size="xl"
        className="h-auto min-h-12 w-full bg-card py-2 whitespace-normal"
        onClick={() => setStep("email")}
      >
        <HugeiconsIcon icon={Mail01Icon} strokeWidth={1.8} />
        {t("backoffice.auth.withEmail")}
      </Button>
      {phoneOpen && (
        <Button
          type="button"
          variant="outline"
          size="xl"
          className="h-auto min-h-12 w-full bg-card py-2 whitespace-normal"
          onClick={() => setStep("phone")}
        >
          <HugeiconsIcon icon={SmartPhone01Icon} strokeWidth={1.8} />
          {t("backoffice.auth.withPhone")}
        </Button>
      )}
    </div>
  )
}
