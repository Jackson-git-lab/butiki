import { Button } from "@butiki/ui/components/ui/button"
import { COUNTRIES, examplePhone, formatPhone, getCountry, intlPhone, phoneDigits } from "@butiki/ui/lib/countries"
import { useMutation } from "@tanstack/react-query"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { sendCode, verifyCode, type Channel } from "./auth-api"
import { AuthScreen, CONTROL, Failure } from "./auth-screen"
import { isProblem } from "./messages"
import { useReloadSession } from "./session"

type Target = { channel: Channel; address: string; display: string }

/** Premier facteur : un code envoyé par e-mail ou par SMS. Ni inscription ni Google ici. */
export function SignIn() {
  const { t } = useTranslation()
  const [target, setTarget] = useState<Target | null>(null)
  return (
    <AuthScreen title={t("admin.auth.signIn")}>
      {target ? (
        <CodeForm target={target} onBack={() => setTarget(null)} />
      ) : (
        <AddressForm onSent={(sent) => setTarget(sent)} />
      )}
    </AuthScreen>
  )
}

function AddressForm({ onSent }: { onSent: (target: Target) => void }) {
  const { t } = useTranslation()
  const [channel, setChannel] = useState<Channel>("email")
  const [email, setEmail] = useState("")
  const [countryCode, setCountryCode] = useState(getCountry().code)
  const [phone, setPhone] = useState("")
  const country = COUNTRIES.find((c) => c.code === countryCode) ?? getCountry()
  const target: Target =
    channel === "email"
      ? { channel, address: email.trim().toLowerCase(), display: email.trim() }
      : { channel, address: `+${country.dial}${phoneDigits(phone, country)}`, display: intlPhone(phone, country) }
  const sending = useMutation({
    mutationFn: () => sendCode(target.channel, target.address),
    onSuccess: () => onSent(target),
    // Un code est déjà parti il y a peu : on passe à sa saisie.
    onError: (error) => {
      if (isProblem(error, "otp.resend-too-soon")) onSent(target)
    },
  })
  const complete = channel === "email" ? /^[^\s@]+@[^\s@]+$/.test(target.address) : phone.length === country.digits

  return (
    <form
      noValidate
      className="flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (complete && !sending.isPending) sending.mutate()
      }}
    >
      <fieldset className="flex flex-wrap gap-4">
        <legend className="text-sm font-medium">{t("admin.auth.channel")}</legend>
        {(["email", "sms"] as const).map((value) => (
          <label key={value} className="flex min-h-11 items-center gap-2">
            <input
              type="radio"
              name="channel"
              className="size-5"
              checked={channel === value}
              onChange={() => {
                setChannel(value)
                sending.reset()
              }}
            />
            {t(`admin.auth.channels.${value}`)}
          </label>
        ))}
      </fieldset>
      {channel === "email" ? (
        <label className="flex flex-col gap-1 text-sm font-medium">
          {t("backoffice.auth.emailLabel")}
          <input
            type="email"
            autoComplete="email"
            className={CONTROL}
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </label>
      ) : (
        <>
          <label className="flex flex-col gap-1 text-sm font-medium">
            {t("backoffice.auth.countryLabel")}
            <select
              className={CONTROL}
              value={countryCode}
              onChange={(e) => {
                setCountryCode(e.target.value)
                setPhone("")
              }}
            >
              {COUNTRIES.map((c) => (
                <option key={c.code} value={c.code}>
                  {c.name} +{c.dial}
                </option>
              ))}
            </select>
          </label>
          <label className="flex flex-col gap-1 text-sm font-medium">
            {t("backoffice.auth.phoneLabel")}
            <input
              type="tel"
              autoComplete="tel-national"
              className={CONTROL}
              placeholder={formatPhone(examplePhone(country), country)}
              value={formatPhone(phone, country)}
              onChange={(e) => setPhone(phoneDigits(e.target.value, country))}
            />
          </label>
        </>
      )}
      {sending.isError && <Failure error={sending.error} />}
      <Button type="submit" className="min-h-11" disabled={!complete || sending.isPending}>
        {t("backoffice.auth.sendCode")}
      </Button>
    </form>
  )
}

function CodeForm({ target, onBack }: { target: Target; onBack: () => void }) {
  const { t } = useTranslation()
  const reload = useReloadSession()
  const [code, setCode] = useState("")
  const verifying = useMutation({
    mutationFn: () => verifyCode(target.channel, target.address, code),
    onSuccess: () => reload(),
    onError: () => setCode(""),
  })
  const resending = useMutation({ mutationFn: () => sendCode(target.channel, target.address) })

  return (
    <form
      className="flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault()
        if (code.length === 6 && !verifying.isPending) verifying.mutate()
      }}
    >
      <p className="text-sm text-muted-foreground">
        {t(target.channel === "sms" ? "backoffice.auth.code.sentBySms" : "backoffice.auth.code.sentByEmail")}{" "}
        <span className="font-medium text-foreground">{target.display}</span>.
      </p>
      <label className="flex flex-col gap-1 text-sm font-medium">
        {t("backoffice.auth.code.label")}
        <input
          className={CONTROL}
          autoFocus
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          value={code}
          onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
        />
      </label>
      {verifying.isError && <Failure error={verifying.error} />}
      {resending.isError && <Failure error={resending.error} />}
      {resending.isSuccess && (
        <p role="status" className="text-sm">
          {t("backoffice.auth.code.resent")}
        </p>
      )}
      <Button type="submit" className="min-h-11" disabled={code.length !== 6 || verifying.isPending}>
        {t("backoffice.auth.code.submit")}
      </Button>
      <div className="flex flex-wrap justify-between gap-2">
        <Button type="button" variant="link" className="min-h-11 px-0" onClick={onBack}>
          {t("backoffice.auth.code.change")}
        </Button>
        <Button
          type="button"
          variant="link"
          className="min-h-11 px-0"
          disabled={resending.isPending}
          onClick={() => resending.mutate()}
        >
          {t("backoffice.auth.code.resend")}
        </Button>
      </div>
    </form>
  )
}
