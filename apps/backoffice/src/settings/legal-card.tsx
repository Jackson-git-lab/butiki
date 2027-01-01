import { CheckmarkCircle02Icon, LegalDocument01Icon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { Label } from "@butiki/ui/components/ui/label"
import { toast } from "@butiki/ui/components/ui/sonner"
import { Switch } from "@butiki/ui/components/ui/switch"
import { formatPhone, getCountry, phoneDigits } from "@butiki/ui/lib/countries"
import { useState } from "react"
import { useTranslation } from "react-i18next"
import { AuthError } from "../auth/auth-api"
import { saveLegalInfo, type SellerLegalInfo, type Shop } from "./settings-api"

const EMAIL = /^[^\s@]+@[^\s@]+\.[a-z]{2,}$/i

type Form = {
  sellerName: string
  address: string
  email: string
  /** Chiffres du numéro national, sans l'indicatif. */
  phone: string
  rccm: string
  taxpayerNumber: string
  shareCapital: string
  taxesIncluded: boolean
}
type FieldName = "sellerName" | "address" | "email" | "phone" | "rccm" | "taxpayerNumber" | "shareCapital"

function toForm(info: SellerLegalInfo | null): Form {
  const dial = `+${getCountry().dial}`
  return {
    sellerName: info?.sellerName ?? "",
    address: info?.address ?? "",
    email: info?.email ?? "",
    phone: info?.phone?.startsWith(dial) ? info.phone.slice(dial.length) : "",
    rccm: info?.rccm ?? "",
    taxpayerNumber: info?.taxpayerNumber ?? "",
    shareCapital: info?.shareCapital ?? "",
    taxesIncluded: info?.taxesIncluded ?? true,
  }
}

/**
 * Identité du vendeur, montrée aux clients dans les conditions de vente. Obligatoire pour publier
 * (loi n° 2013-546, art. 5) ; le serveur revérifie tout.
 */
export function LegalCard({
  shop,
  initial,
  onSaved,
}: {
  shop: Shop
  initial: SellerLegalInfo | null
  onSaved: (shop: Shop) => void
}) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.settings" })
  const country = getCountry()
  const [form, setForm] = useState(() => toForm(initial))
  const [tried, setTried] = useState(false)
  const [serverFields, setServerFields] = useState<string[]>([])
  const [busy, setBusy] = useState(false)
  const set = (patch: Partial<Form>) => {
    setServerFields([])
    setForm((f) => ({ ...f, ...patch }))
  }

  const local: Partial<Record<FieldName, string>> = {
    sellerName: form.sellerName.trim().length < 2 ? t("legal.errors.sellerName") : undefined,
    address: form.address.trim().length < 5 ? t("legal.errors.address") : undefined,
    email: EMAIL.test(form.email.trim()) ? undefined : t("legal.errors.email"),
    phone: form.phone.length === country.digits ? undefined : t("legal.errors.phone", { digits: country.digits }),
  }
  const serverMessage = (name: FieldName) =>
    serverFields.includes(name) ? (local[name] ?? t("legal.errors.tooLong")) : undefined
  const error = (name: FieldName) => (tried ? local[name] : undefined) ?? serverMessage(name)

  async function submit() {
    setTried(true)
    if (Object.values(local).some(Boolean) || busy) return
    setBusy(true)
    try {
      const saved = await saveLegalInfo(shop.id!, {
        ...form,
        phone: `+${country.dial}${form.phone}`,
      })
      toast.success(t("legal.saved"), { description: t("legal.savedHint") })
      onSaved(saved)
    } catch (e) {
      if (e instanceof AuthError && e.failure.kind === "problem" && e.failure.code === "legal.invalid") {
        // Le serveur dit quels champs il refuse : en principe déjà signalés ici, sauf les longueurs maximales.
        setServerFields(e.failure.fields ?? [])
      } else {
        toast.error(t("errors.generic"))
      }
    } finally {
      setBusy(false)
    }
  }

  const text = (name: Exclude<FieldName, "phone">, props: React.ComponentProps<typeof Input> = {}) => (
    <Input
      id={`lg-${name}`}
      value={form[name]}
      onChange={(e) => set({ [name]: e.target.value })}
      aria-invalid={!!error(name) || undefined}
      {...props}
    />
  )

  return (
    <Card id="informations-legales" className="scroll-mt-20">
      <CardHeader>
        <CardTitle className="flex flex-wrap items-center gap-2">
          <HugeiconsIcon icon={LegalDocument01Icon} strokeWidth={1.8} className="size-5" />
          {t("legal.title")}
          {shop.legalComplete ? (
            <Badge variant="success">
              <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} />
              {t("legal.complete")}
            </Badge>
          ) : (
            <Badge variant="warning">{t("legal.toComplete")}</Badge>
          )}
        </CardTitle>
        <CardDescription>{t("legal.description")}</CardDescription>
      </CardHeader>
      <CardContent>
        <form
          noValidate
          className="grid gap-4 md:grid-cols-2"
          onSubmit={(e) => {
            e.preventDefault()
            void submit()
          }}
        >
          <Field data-invalid={!!error("sellerName") || undefined}>
            <FieldLabel htmlFor="lg-sellerName">{t("legal.sellerName")}</FieldLabel>
            {text("sellerName", { autoComplete: "organization", placeholder: t("legal.sellerNamePlaceholder") })}
            {error("sellerName") && <FieldError>{error("sellerName")}</FieldError>}
          </Field>
          <Field data-invalid={!!error("address") || undefined}>
            <FieldLabel htmlFor="lg-address">{t("legal.address")}</FieldLabel>
            {text("address", { autoComplete: "street-address" })}
            {error("address") && <FieldError>{error("address")}</FieldError>}
          </Field>
          <Field data-invalid={!!error("email") || undefined}>
            <FieldLabel htmlFor="lg-email">{t("legal.email")}</FieldLabel>
            {text("email", { type: "email", autoComplete: "email" })}
            {error("email") && <FieldError>{error("email")}</FieldError>}
          </Field>
          <Field data-invalid={!!error("phone") || undefined}>
            <FieldLabel htmlFor="lg-phone">{t("legal.phone")}</FieldLabel>
            <div className="flex gap-2">
              <span className="inline-flex h-9 items-center rounded-lg bg-secondary px-3 text-sm tabular">
                +{country.dial}
              </span>
              <Input
                id="lg-phone"
                type="tel"
                inputMode="tel"
                className="tabular"
                value={formatPhone(form.phone, country)}
                onChange={(e) => set({ phone: phoneDigits(e.target.value, country) })}
                aria-invalid={!!error("phone") || undefined}
              />
            </div>
            {error("phone") && <FieldError>{error("phone")}</FieldError>}
          </Field>
          <div className="flex flex-col gap-1 border-t border-border/70 pt-4 md:col-span-2">
            <p className="text-sm font-medium">{t("legal.companyTitle")}</p>
            <p className="text-sm text-muted-foreground">{t("legal.companyHint")}</p>
          </div>
          <Field data-invalid={!!error("rccm") || undefined}>
            <FieldLabel htmlFor="lg-rccm">{t("legal.rccm")}</FieldLabel>
            {text("rccm", { placeholder: t("legal.rccmPlaceholder", { country: country.code }) })}
            {error("rccm") && <FieldError>{error("rccm")}</FieldError>}
          </Field>
          <Field data-invalid={!!error("taxpayerNumber") || undefined}>
            <FieldLabel htmlFor="lg-taxpayerNumber">{t("legal.taxpayerNumber")}</FieldLabel>
            {text("taxpayerNumber")}
            {error("taxpayerNumber") ? (
              <FieldError>{error("taxpayerNumber")}</FieldError>
            ) : (
              <FieldDescription>{t("legal.taxpayerHint")}</FieldDescription>
            )}
          </Field>
          <Field data-invalid={!!error("shareCapital") || undefined}>
            <FieldLabel htmlFor="lg-shareCapital">{t("legal.shareCapital")}</FieldLabel>
            {text("shareCapital", { placeholder: `1 000 000 ${country.currencyLabel}` })}
            {error("shareCapital") && <FieldError>{error("shareCapital")}</FieldError>}
          </Field>
          <div className="flex min-h-11 items-center justify-between gap-3 rounded-lg bg-muted/60 px-3 md:self-end">
            <Label htmlFor="lg-taxes" className="flex flex-col items-start gap-0.5 font-normal">
              <span className="text-sm font-medium">{t("legal.taxesIncluded")}</span>
              <span className="text-xs text-muted-foreground">{t("legal.taxesHint")}</span>
            </Label>
            <Switch
              id="lg-taxes"
              checked={form.taxesIncluded}
              onCheckedChange={(on: boolean) => set({ taxesIncluded: on })}
            />
          </div>
          <div className="md:col-span-2">
            <Button type="submit" disabled={busy}>
              {t("legal.save")}
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  )
}
