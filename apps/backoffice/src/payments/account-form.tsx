import { Alert, AlertDescription } from "@butiki/ui/components/ui/alert"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupText } from "@butiki/ui/components/ui/input-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@butiki/ui/components/ui/select"
import { formatPhone, getCountry, phoneDigits } from "@butiki/ui/lib/countries"
import { memo, useMemo, useState, type ComponentProps, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { AmountInput } from "../amount-input"
import { AuthError } from "../auth/auth-api"
import { failureMessage } from "../auth/messages"
import { ReauthDialog } from "../auth/reauth-dialog"
import { alpha3, countryOptions } from "./nationalities"
import { openPaymentAccount, sendNumberCode, type PaymentAccount, type PaymentAccountOptions } from "./payments-api"
import { SupportLink } from "./support-link"

type Choice = { value: string; label: string }

/** Les clés sont les noms de champs de l'API : elle les renvoie tels quels quand elle en refuse. */
const TEXT_FIELDS = [
  "owner.lastName",
  "owner.firstName",
  "owner.sex",
  "owner.birthDate",
  "owner.birthPlace",
  "owner.nationality",
  "owner.countryOfResidence",
  "owner.city",
  "owner.municipality",
  "owner.address",
  "business.name",
  "business.category",
  "business.categoryActivity",
  "business.city",
  "business.municipality",
  "business.address",
] as const
type TextField = (typeof TEXT_FIELDS)[number]
type PhoneField = "payoutNumber" | "owner.phone"
type AmountField = "business.estimatedRevenueLow" | "business.estimatedRevenueHigh"
type FieldName = TextField | PhoneField | AmountField

type Values = Record<TextField | PhoneField, string> & Record<AmountField, number | null>

type Failure = "generic" | "busy" | "accountExists" | "rejected" | "invalid" | "countryUnavailable"

const problemOf = (err: unknown) => (err instanceof AuthError && err.failure.kind === "problem" ? err.failure : null)

const today = () => new Date().toISOString().slice(0, 10)

function initialValues(shopName: string): Values {
  const country = alpha3(getCountry().code) ?? ""
  return {
    ...(Object.fromEntries(TEXT_FIELDS.map((f) => [f, ""])) as Record<TextField, string>),
    "owner.nationality": country,
    "owner.countryOfResidence": country,
    "business.name": shopName,
    payoutNumber: "",
    "owner.phone": "",
    "business.estimatedRevenueLow": null,
    "business.estimatedRevenueHigh": null,
  }
}

/** Formulaire d'activation : numéro Wave, identité du propriétaire et activité. */
export function AccountForm({
  shopId,
  shopName,
  options,
  onOpened,
  onAlreadyActive,
}: {
  shopId: string
  shopName: string
  options: PaymentAccountOptions
  onOpened: (account: PaymentAccount) => void
  onAlreadyActive: () => void
}) {
  const { t, i18n } = useTranslation(undefined, { keyPrefix: "backoffice.payments" })
  const { t: tAll } = useTranslation()
  const country = getCountry()
  const [values, setValues] = useState(() => initialValues(shopName))
  const [tried, setTried] = useState(false)
  const [serverFields, setServerFields] = useState<string[]>([])
  const [failure, setFailure] = useState<Failure | null>(null)
  const [busy, setBusy] = useState(false)
  // Remplacer un numéro déjà enregistré demande un code : numéro auquel il est parti, puis saisie.
  const [codeFor, setCodeFor] = useState<string | null>(null)
  const [code, setCode] = useState("")
  const [codeError, setCodeError] = useState<string | null>(null)
  // Action à reprendre une fois l'identité confirmée.
  const [retry, setRetry] = useState<"submit" | "code" | null>(null)
  const countries = useMemo(() => countryOptions(i18n.language), [i18n.language])

  const set = (name: FieldName, value: string | number | null) => {
    setServerFields((fields) => fields.filter((f) => f !== name))
    setValues((v) => ({ ...v, [name]: value }))
  }

  const category = options.categories?.find((c) => c.id === values["business.category"])
  const city = options.cities?.find((c) => c.id === values["business.city"])
  const choices = (items: { id?: string; name?: string }[] = []) =>
    items.map((item) => ({ value: item.id!, label: item.name! }))

  function localError(name: FieldName): string | undefined {
    if (name === "payoutNumber" || name === "owner.phone") {
      return values[name].length === country.digits ? undefined : t("errors.phone", { digits: country.digits })
    }
    if (name === "business.estimatedRevenueLow") {
      return values[name] == null ? t("errors.required") : undefined
    }
    if (name === "business.estimatedRevenueHigh") {
      const high = values[name]
      if (high == null) return t("errors.required")
      return high < (values["business.estimatedRevenueLow"] ?? 0) ? t("errors.range") : undefined
    }
    if (!values[name].trim()) return t("errors.required")
    return name === "owner.birthDate" && values[name] >= today() ? t("errors.birthDate") : undefined
  }

  const error = (name: FieldName) =>
    (tried ? localError(name) : undefined) ?? (serverFields.includes(name) ? t("errors.invalidValue") : undefined)

  const payoutNumber = `+${country.dial}${values.payoutNumber}`
  // Le code ne vaut que pour le numéro auquel il a été envoyé.
  const needsCode = codeFor === payoutNumber

  /** Refus liés à la connexion ou au code ; faux si l'erreur est d'une autre nature. */
  function numberRefusal(err: unknown, action: "submit" | "code") {
    const problem = problemOf(err)
    if (problem?.code === "auth.reauthentication-required") setRetry(action)
    else if (problem?.code === "otp.invalid") setCodeError(t("errors.codeInvalid"))
    else if (problem?.code.startsWith("otp.")) setCodeError(failureMessage(problem, tAll))
    else return false
    return true
  }

  async function sendCode() {
    setBusy(true)
    setFailure(null)
    setCodeError(null)
    try {
      await sendNumberCode(shopId, payoutNumber)
      setCodeFor(payoutNumber)
      setCode("")
    } catch (err) {
      if (!numberRefusal(err, "code")) setFailure("generic")
    } finally {
      setBusy(false)
    }
  }

  function resume() {
    const action = retry
    setRetry(null)
    void (action === "code" ? sendCode() : submit())
  }

  async function submit() {
    setTried(true)
    setFailure(null)
    const names: FieldName[] = [
      ...TEXT_FIELDS,
      "payoutNumber",
      "owner.phone",
      "business.estimatedRevenueLow",
      "business.estimatedRevenueHigh",
    ]
    if (busy || names.some((name) => localError(name))) return
    setCodeError(null)
    if (needsCode && code.length !== 6) return setCodeError(t("errors.code"))
    setBusy(true)
    const text = (name: TextField) => values[name].trim()
    try {
      const account = await openPaymentAccount(shopId, {
        payoutNumber,
        ...(needsCode && { payoutNumberCode: code }),
        owner: {
          phone: `+${country.dial}${values["owner.phone"]}`,
          firstName: text("owner.firstName"),
          lastName: text("owner.lastName"),
          sex: text("owner.sex"),
          birthDate: text("owner.birthDate"),
          birthPlace: text("owner.birthPlace"),
          nationality: text("owner.nationality"),
          countryOfResidence: text("owner.countryOfResidence"),
          city: text("owner.city"),
          municipality: text("owner.municipality"),
          address: text("owner.address"),
        },
        business: {
          name: text("business.name"),
          category: text("business.category"),
          categoryActivity: text("business.categoryActivity"),
          city: text("business.city"),
          municipality: text("business.municipality"),
          address: text("business.address"),
          estimatedRevenueLow: values["business.estimatedRevenueLow"]!,
          estimatedRevenueHigh: values["business.estimatedRevenueHigh"]!,
        },
      })
      onOpened(account)
    } catch (err) {
      if (numberRefusal(err, "submit")) return
      switch (problemOf(err)?.code) {
        case "payment-account.number-code-required":
          return await sendCode()
        case "payment-account.already-active":
          return onAlreadyActive()
        case "payment-account.invalid":
          setServerFields(problemOf(err)?.fields ?? [])
          return setFailure("invalid")
        case "payment-account.jeko-account-exists":
          return setFailure("accountExists")
        case "payment-account.rejected":
          return setFailure("rejected")
        case "payment-account.busy":
          return setFailure("busy")
        case "payment-account.country-unavailable":
          return setFailure("countryUnavailable")
        default:
          setFailure("generic")
      }
    } finally {
      setBusy(false)
    }
  }

  const id = (name: FieldName) => `pay-${name.replace(".", "-")}`

  const field = (name: FieldName, label: string, control: React.ReactNode) => (
    <Field data-invalid={!!error(name) || undefined}>
      <FieldLabel htmlFor={id(name)}>{label}</FieldLabel>
      {control}
      {error(name) && <FieldError>{error(name)}</FieldError>}
    </Field>
  )

  const text = (name: TextField, label: string, props: ComponentProps<typeof Input> = {}) =>
    field(
      name,
      label,
      <Input
        id={id(name)}
        maxLength={200}
        value={values[name]}
        onChange={(e) => set(name, e.target.value)}
        aria-invalid={!!error(name) || undefined}
        {...props}
      />,
    )

  const select = (name: TextField, label: string, items: Choice[], clears?: TextField) =>
    field(
      name,
      label,
      <Choices
        id={id(name)}
        value={values[name]}
        items={items}
        placeholder={t("form.choose")}
        invalid={!!error(name)}
        onChange={(value) => {
          set(name, value)
          // La liste dépendante n'a plus de sens avec l'ancien choix.
          if (clears) set(clears, "")
        }}
      />,
    )

  const countrySelect = (name: "owner.nationality" | "owner.countryOfResidence", label: string) =>
    field(
      name,
      label,
      <CountrySelect
        id={id(name)}
        name={name}
        value={values[name]}
        items={countries}
        invalid={!!error(name)}
        onChange={set}
      />,
    )

  const phone = (name: PhoneField, label: string, hint?: string) => (
    <Field data-invalid={!!error(name) || undefined}>
      <FieldLabel htmlFor={id(name)}>{label}</FieldLabel>
      <div className="flex gap-2">
        <span className="inline-flex h-9 items-center rounded-lg bg-secondary px-3 text-sm tabular">
          +{country.dial}
        </span>
        <Input
          id={id(name)}
          type="tel"
          inputMode="tel"
          className="tabular"
          value={formatPhone(values[name], country)}
          onChange={(e) => set(name, phoneDigits(e.target.value, country))}
          aria-invalid={!!error(name) || undefined}
        />
      </div>
      {error(name) ? <FieldError>{error(name)}</FieldError> : hint && <FieldDescription>{hint}</FieldDescription>}
    </Field>
  )

  const amount = (name: AmountField, label: string) =>
    field(
      name,
      label,
      <InputGroup className="h-11 rounded-lg bg-card md:h-9">
        <AmountInput
          id={id(name)}
          className="tabular"
          value={values[name]}
          onChange={(value) => set(name, value)}
          aria-invalid={!!error(name) || undefined}
        />
        <InputGroupAddon align="inline-end">
          <InputGroupText>{country.currencyLabel}</InputGroupText>
        </InputGroupAddon>
      </InputGroup>,
    )

  return (
    <>
      <form
        noValidate
        onSubmit={(e: FormEvent) => {
          e.preventDefault()
          void submit()
        }}
        className="flex flex-col gap-5"
      >
        <Card>
          <CardHeader>
            <CardTitle>{t("form.wave.title")}</CardTitle>
            <CardDescription>{t("form.wave.description")}</CardDescription>
          </CardHeader>
          <CardContent className="grid gap-4 md:grid-cols-2">
            {phone("payoutNumber", t("form.wave.number"))}
            {needsCode ? (
              <Field data-invalid={!!codeError || undefined}>
                <FieldLabel htmlFor="pay-code">{t("form.wave.code")}</FieldLabel>
                <Input
                  id="pay-code"
                  className="tabular"
                  autoFocus
                  autoComplete="one-time-code"
                  inputMode="numeric"
                  maxLength={6}
                  value={code}
                  onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
                  aria-invalid={!!codeError || undefined}
                />
                {codeError ? (
                  <FieldError>{codeError}</FieldError>
                ) : (
                  <FieldDescription>{t("form.wave.codeHint")}</FieldDescription>
                )}
                <Button
                  type="button"
                  variant="link"
                  className="self-start"
                  disabled={busy}
                  onClick={() => void sendCode()}
                >
                  {t("form.wave.resend")}
                </Button>
              </Field>
            ) : (
              codeError && (
                <p role="alert" className="self-end text-sm text-danger">
                  {codeError}
                </p>
              )
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t("form.owner.title")}</CardTitle>
            <CardDescription>{t("form.owner.description")}</CardDescription>
          </CardHeader>
          <CardContent className="grid gap-4 md:grid-cols-2">
            {text("owner.lastName", t("form.owner.lastName"), { autoComplete: "family-name" })}
            {text("owner.firstName", t("form.owner.firstName"), { autoComplete: "given-name" })}
            {select("owner.sex", t("form.owner.sex"), [
              { value: "F", label: t("form.owner.female") },
              { value: "M", label: t("form.owner.male") },
            ])}
            {text("owner.birthDate", t("form.owner.birthDate"), { type: "date", max: today(), autoComplete: "bday" })}
            {text("owner.birthPlace", t("form.owner.birthPlace"))}
            {countrySelect("owner.nationality", t("form.owner.nationality"))}
            {countrySelect("owner.countryOfResidence", t("form.owner.residence"))}
            {phone("owner.phone", t("form.owner.phone"))}
            {text("owner.city", t("form.owner.city"), { autoComplete: "address-level2" })}
            {text("owner.municipality", t("form.owner.municipality"))}
            {text("owner.address", t("form.owner.address"), { autoComplete: "street-address" })}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t("form.business.title")}</CardTitle>
            <CardDescription>{t("form.business.revenue")}</CardDescription>
          </CardHeader>
          <CardContent className="grid gap-4 md:grid-cols-2">
            {text("business.name", t("form.business.name"), { autoComplete: "organization" })}
            {text("business.address", t("form.business.address"))}
            {select(
              "business.category",
              t("form.business.category"),
              choices(options.categories),
              "business.categoryActivity",
            )}
            {select("business.categoryActivity", t("form.business.activity"), choices(category?.activities))}
            {select("business.city", t("form.business.city"), choices(options.cities), "business.municipality")}
            {select("business.municipality", t("form.business.municipality"), choices(city?.municipalities))}
            {amount("business.estimatedRevenueLow", t("form.business.low"))}
            {amount("business.estimatedRevenueHigh", t("form.business.high"))}
          </CardContent>
        </Card>

        {failure && (
          <Alert variant="destructive">
            <AlertDescription>
              <p>{failure === "countryUnavailable" ? t("countryUnavailable") : t(`errors.${failure}`)}</p>
              {(failure === "accountExists" || failure === "rejected") && <SupportLink />}
            </AlertDescription>
          </Alert>
        )}
        <Button type="submit" className="self-start" disabled={busy}>
          {busy ? t("form.submitting") : t("form.submit")}
        </Button>
      </form>
      {/* Hors du formulaire : la validation du dialogue remonterait sinon jusqu’à lui. */}
      {retry && <ReauthDialog onVerified={resume} onCancel={() => setRetry(null)} />}
    </>
  )
}

function Choices({
  id,
  value,
  items,
  placeholder,
  invalid,
  onChange,
}: {
  id: string
  value: string
  items: Choice[]
  placeholder?: string
  invalid: boolean
  onChange: (value: string) => void
}) {
  return (
    <Select value={value} onValueChange={onChange} disabled={!items.length}>
      <SelectTrigger id={id} className="w-full" aria-invalid={invalid || undefined}>
        <SelectValue placeholder={placeholder} />
      </SelectTrigger>
      <SelectContent>
        {items.map((item) => (
          <SelectItem key={item.value} value={item.value}>
            {item.label}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  )
}

/** Près de 250 pays : la liste n'est redessinée que si son choix change, pas à chaque frappe dans le formulaire. */
const CountrySelect = memo(
  function CountrySelect({
    name,
    onChange,
    ...props
  }: Omit<ComponentProps<typeof Choices>, "onChange"> & {
    name: FieldName
    onChange: (name: FieldName, value: string) => void
  }) {
    return <Choices {...props} onChange={(value) => onChange(name, value)} />
  },
  // `onChange` change à chaque rendu, mais n'écrit que par des mises à jour fonctionnelles.
  (before, after) => before.value === after.value && before.items === after.items && before.invalid === after.invalid,
)
