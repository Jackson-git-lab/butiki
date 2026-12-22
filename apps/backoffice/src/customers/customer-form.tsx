import { Button } from "@butiki/ui/components/ui/button"
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { toast } from "@butiki/ui/components/ui/sonner"
import { useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import {
  EMAIL_MAX,
  EMAIL_PATTERN,
  errorKey,
  invalidFields,
  NAME_MAX,
  updateCustomer,
  type Customer,
  type ErrorKey,
} from "./customers-api"

type Props = { shopId: string; customer: Customer; onSaved: (customer: Customer) => void }

/** Correction du nom et de l'e-mail ; le téléphone identifie le client et ne change pas. */
export function CustomerForm({ shopId, customer, onSaved }: Props) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.customers" })
  const [name, setName] = useState(customer.name ?? "")
  const [email, setEmail] = useState(customer.email ?? "")
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const [server, setServer] = useState<{ name?: string; email?: string }>({})
  const [failure, setFailure] = useState<ErrorKey | null>(null)

  const cleanName = name.trim()
  const cleanEmail = email.trim()
  const errors: { name?: string; email?: string } = {}
  if (cleanName.length > NAME_MAX) errors.name = t("form.errors.name", { max: NAME_MAX })
  if (cleanEmail && (!EMAIL_PATTERN.test(cleanEmail) || cleanEmail.length > EMAIL_MAX)) {
    errors.email = t("form.errors.email")
  } else if (!cleanEmail && !customer.phone) {
    errors.email = t("form.errors.contact")
  }
  const message = (field: "name" | "email") => (tried ? errors[field] : undefined) ?? server[field]

  async function submit(e: FormEvent) {
    e.preventDefault()
    setTried(true)
    setFailure(null)
    setServer({})
    if (errors.name || errors.email) return
    setBusy(true)
    try {
      const saved = await updateCustomer(shopId, customer.id, {
        name: cleanName || undefined,
        email: cleanEmail || undefined,
      })
      toast.success(t("form.saved"))
      setTried(false)
      onSaved(saved)
    } catch (err) {
      const key = errorKey(err)
      if (key === "errors.invalid") {
        const fields = invalidFields(err)
        setServer({
          name: fields.includes("name") ? t("form.errors.name", { max: NAME_MAX }) : undefined,
          email: fields.includes("email") ? t("form.errors.email") : undefined,
        })
        if (!fields.length) setFailure(key)
      } else if (key === "errors.emailTaken") {
        setServer({ email: t("errors.emailTaken") })
      } else {
        setFailure(key)
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <FieldGroup className="gap-4">
        <Field data-invalid={!!message("name") || undefined}>
          <FieldLabel htmlFor="customer-name">{t("form.name")}</FieldLabel>
          <Input
            id="customer-name"
            className="h-11 md:h-9"
            value={name}
            autoComplete="off"
            aria-invalid={!!message("name") || undefined}
            aria-describedby={message("name") ? "customer-name-error" : undefined}
            onChange={(e) => {
              setName(e.target.value)
              setServer((s) => ({ ...s, name: undefined }))
            }}
          />
          {message("name") && <FieldError id="customer-name-error">{message("name")}</FieldError>}
        </Field>
        <Field data-invalid={!!message("email") || undefined}>
          <FieldLabel htmlFor="customer-email">{t("form.email")}</FieldLabel>
          <Input
            id="customer-email"
            type="email"
            inputMode="email"
            className="h-11 md:h-9"
            value={email}
            autoComplete="off"
            aria-invalid={!!message("email") || undefined}
            aria-describedby={message("email") ? "customer-email-error" : undefined}
            onChange={(e) => {
              setEmail(e.target.value)
              setServer((s) => ({ ...s, email: undefined }))
            }}
          />
          {message("email") && <FieldError id="customer-email-error">{message("email")}</FieldError>}
        </Field>
        <Field>
          <FieldLabel htmlFor="customer-phone">{t("form.phone")}</FieldLabel>
          <Input
            id="customer-phone"
            className="h-11 md:h-9"
            value={customer.phone ?? ""}
            readOnly
            aria-describedby="customer-phone-hint"
          />
          <FieldDescription id="customer-phone-hint">{t("form.phoneHint")}</FieldDescription>
        </Field>
      </FieldGroup>
      {failure && (
        <p role="alert" className="text-sm text-danger">
          {t(failure)}
        </p>
      )}
      <Button type="submit" className="min-h-11 self-start" disabled={busy}>
        {busy ? t("form.saving") : t("form.save")}
      </Button>
    </form>
  )
}
