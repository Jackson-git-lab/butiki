import {
  Alert02Icon,
  CheckmarkCircle02Icon,
  CreditCardIcon,
  DeliveryTruck01Icon,
  ImageAdd01Icon,
  SmartPhone01Icon,
} from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupInput, InputGroupText } from "@butiki/ui/components/ui/input-group"
import { Label } from "@butiki/ui/components/ui/label"
import { RadioGroup, RadioGroupItem } from "@butiki/ui/components/ui/radio-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@butiki/ui/components/ui/select"
import { Switch } from "@butiki/ui/components/ui/switch"
import { examplePhone, formatPhone, getCountry, OPEN_COUNTRIES, phoneDigits } from "@butiki/ui/lib/countries"
import { cn } from "@butiki/ui/lib/utils"
import { AmountInput } from "../amount-input"
import type { ReactNode } from "react"
import { useTranslation } from "react-i18next"
import { COLORS, type Draft } from "./draft"
import type { ShopCategory, ShopTemplate } from "./shop-api"

type Change = (patch: Partial<Draft>) => void

const CATEGORIES: ShopCategory[] = ["FASHION_BEAUTY", "FOOD", "CRAFTS", "ELECTRONICS", "HOME", "OTHER"]
const TEMPLATES: ShopTemplate[] = ["FASHION", "GROCERY", "GENERAL"]

function useWizardT() {
  return useTranslation(undefined, { keyPrefix: "backoffice.wizard" }).t
}

function Choice({
  id,
  value,
  title,
  desc,
  children,
}: {
  id: string
  value: string
  title: string
  desc?: string
  children?: ReactNode
}) {
  return (
    <Label
      htmlFor={id}
      className="flex cursor-pointer items-center gap-3 rounded-xl bg-card p-4 font-normal shadow-card transition-shadow has-[[data-state=checked]]:shadow-[0_0_0_2px_var(--primary)]"
    >
      <RadioGroupItem value={value} id={id} />
      <span className="flex min-w-0 flex-1 flex-col gap-0.5">
        <span className="text-[15px] font-medium">{title}</span>
        {desc && <span className="text-[13px] text-muted-foreground">{desc}</span>}
      </span>
      {children}
    </Label>
  )
}

function InlineError({ children }: { children: ReactNode }) {
  return (
    <p className="flex items-center gap-1.5 text-sm text-danger" role="alert">
      <HugeiconsIcon icon={Alert02Icon} strokeWidth={2} className="size-4 shrink-0" />
      {children}
    </p>
  )
}

/** Miniature du modèle, dans la couleur choisie. */
export function TemplatePreview({ template, color }: { template: ShopTemplate; color: string }) {
  return (
    <span
      aria-hidden
      className="flex h-16 w-12 shrink-0 flex-col gap-1 overflow-hidden rounded-md bg-background p-1 shadow-[inset_0_0_0_1px_var(--border)]"
    >
      <span className="h-1.5 w-6 rounded-full" style={{ background: color }} />
      {template === "FASHION" && <span className="flex-1 rounded-sm bg-muted-foreground/25" />}
      {template === "GROCERY" &&
        [0, 1, 2, 3].map((i) => <span key={i} className="h-2 rounded-sm bg-muted-foreground/25" />)}
      {template === "GENERAL" && (
        <span className="grid flex-1 grid-cols-2 gap-1">
          {[0, 1, 2, 3].map((i) => (
            <span key={i} className="rounded-sm bg-muted-foreground/25" />
          ))}
        </span>
      )}
    </span>
  )
}

/** Choix du pays de la boutique, limité aux pays ouverts à l'inscription ; il fixe l'indicatif et la devise. */
export function CountryField({ draft, change, resetPhone }: { draft: Draft; change: Change; resetPhone?: boolean }) {
  const t = useWizardT()
  return (
    <Field>
      <FieldLabel htmlFor="ob-country">{t("phone.country")}</FieldLabel>
      <Select
        value={draft.countryCode}
        onValueChange={(code: string) => change(resetPhone ? { countryCode: code, phone: "" } : { countryCode: code })}
      >
        <SelectTrigger id="ob-country" className="h-12 w-full text-base">
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          {OPEN_COUNTRIES.map((c) => (
            <SelectItem key={c.code} value={c.code}>
              {c.name}{" "}
              <span className="text-muted-foreground tabular">
                +{c.dial}, {c.currencyLabel}
              </span>
            </SelectItem>
          ))}
        </SelectContent>
      </Select>
      <FieldDescription>{t("phone.countryHint")}</FieldDescription>
    </Field>
  )
}

export function PhoneStep({ draft, change, error }: { draft: Draft; change: Change; error: string | null }) {
  const { t: tAll } = useTranslation()
  const country = getCountry()
  return (
    <>
      <CountryField draft={draft} change={change} resetPhone />
      <Field data-invalid={!!error || undefined}>
        <FieldLabel htmlFor="ob-phone">{tAll("backoffice.auth.phoneLabel")}</FieldLabel>
        <div className="flex gap-2">
          <span className="inline-flex h-12 items-center rounded-lg bg-secondary px-3 text-base tabular">
            +{country.dial}
          </span>
          <Input
            id="ob-phone"
            type="tel"
            inputMode="tel"
            autoComplete="tel-national"
            placeholder={formatPhone(examplePhone(country), country)}
            className="h-12 text-base tabular"
            value={formatPhone(draft.phone, country)}
            onChange={(e) => change({ phone: phoneDigits(e.target.value, country) })}
            aria-invalid={!!error || undefined}
          />
        </div>
        {error && <FieldError>{error}</FieldError>}
      </Field>
    </>
  )
}

export function CodeField({
  code,
  setCode,
  error,
  locked,
  resend,
}: {
  code: string
  setCode: (code: string) => void
  error: string | null
  locked: string | null
  resend: ReactNode
}) {
  const { t } = useTranslation()
  if (locked) {
    return (
      <p role="alert" className="rounded-xl bg-danger-soft px-4 py-3 text-sm text-danger">
        {locked}
      </p>
    )
  }
  return (
    <Field data-invalid={!!error || undefined}>
      <FieldLabel htmlFor="ob-code">{t("backoffice.auth.code.label")}</FieldLabel>
      <Input
        id="ob-code"
        inputMode="numeric"
        autoComplete="one-time-code"
        maxLength={6}
        className="h-14 text-center text-2xl tracking-[0.5em] tabular"
        value={code}
        onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))}
        aria-invalid={!!error || undefined}
      />
      {error && <FieldError>{error}</FieldError>}
      <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">{resend}</div>
    </Field>
  )
}

export type SlugState = "idle" | "checking" | "available" | "unknown" | "INVALID" | "RESERVED" | "TAKEN"

export function NameStep({
  draft,
  change,
  slug,
  slugState,
  error,
  showCountry,
}: {
  draft: Draft
  change: Change
  slug: string
  slugState: SlugState
  error: string | null
  /** Le compte a déjà un numéro : l'étape du téléphone est sautée, le pays se choisit ici. */
  showCountry?: boolean
}) {
  const t = useWizardT()
  const nameInvalid = !!error && draft.name.trim().length < 2
  return (
    <>
      {showCountry && <CountryField draft={draft} change={change} />}
      <Field data-invalid={nameInvalid || undefined}>
        <FieldLabel htmlFor="ob-name">{t("name.label")}</FieldLabel>
        <Input
          id="ob-name"
          className="h-12 text-base"
          placeholder={t("name.placeholder")}
          value={draft.name}
          onChange={(e) => change({ name: e.target.value })}
          autoComplete="organization"
          aria-invalid={nameInvalid || undefined}
        />
      </Field>
      <Field data-invalid={(!!error && !nameInvalid) || undefined}>
        <FieldLabel htmlFor="ob-slug">{t("name.slugLabel")}</FieldLabel>
        <InputGroup className="h-12 rounded-lg bg-card">
          <InputGroupInput
            id="ob-slug"
            className="text-base"
            value={draft.slugEdited ? draft.slug : slug}
            onChange={(e) => change({ slugEdited: true, slug: e.target.value })}
            autoCapitalize="none"
            autoCorrect="off"
            spellCheck={false}
            aria-invalid={(!!error && !nameInvalid) || undefined}
          />
          <InputGroupAddon align="inline-end">
            <InputGroupText>.butiki.ci</InputGroupText>
          </InputGroupAddon>
        </InputGroup>
        {slugState === "available" && !error && (
          <p className="flex items-center gap-1.5 text-sm font-medium text-success" role="status">
            <HugeiconsIcon icon={CheckmarkCircle02Icon} strokeWidth={2} className="size-4" />
            {t("name.available")}
          </p>
        )}
        {slugState === "checking" && !error && (
          <p className="text-sm text-muted-foreground" role="status">
            {t("name.checking")}
          </p>
        )}
        {error && <FieldError>{error}</FieldError>}
      </Field>
    </>
  )
}

export function CategoryStep({ draft, change, error }: { draft: Draft; change: Change; error: string | null }) {
  const t = useWizardT()
  return (
    <RadioGroup
      value={draft.category ?? ""}
      onValueChange={(v: string) => change({ category: v as ShopCategory })}
      aria-label={t("category.label")}
      className="gap-2"
    >
      {CATEGORIES.map((c) => (
        <Choice key={c} id={`cat-${c}`} value={c} title={t(`category.${c}`)} />
      ))}
      {error && <InlineError>{error}</InlineError>}
    </RadioGroup>
  )
}

export function TemplateStep({ draft, change }: { draft: Draft; change: Change }) {
  const t = useWizardT()
  return (
    <RadioGroup
      value={draft.template}
      onValueChange={(v: string) => change({ template: v as ShopTemplate })}
      aria-label={t("template.label")}
      className="gap-2"
    >
      {TEMPLATES.map((id) => (
        <Choice key={id} id={`tpl-${id}`} value={id} title={t(`template.${id}`)} desc={t(`template.${id}Desc`)}>
          <TemplatePreview template={id} color={draft.color} />
        </Choice>
      ))}
    </RadioGroup>
  )
}

function FilePick({
  id,
  file,
  onPick,
  title,
  hint,
  large,
}: {
  id: string
  file: File | null
  onPick: (file: File | null) => void
  title: string
  hint: string
  large?: boolean
}) {
  const icon = (
    <HugeiconsIcon
      icon={file ? CheckmarkCircle02Icon : ImageAdd01Icon}
      strokeWidth={1.8}
      className={cn("size-5", file ? "text-success" : "text-primary-ink")}
    />
  )
  const input = (
    <input
      id={id}
      type="file"
      accept="image/jpeg,image/png,image/webp"
      capture={large ? "environment" : undefined}
      className="sr-only"
      onChange={(e) => onPick(e.target.files?.[0] ?? null)}
    />
  )
  if (large) {
    return (
      <label
        htmlFor={id}
        className="flex cursor-pointer flex-col items-center gap-2 rounded-xl border-[1.5px] border-dashed border-input bg-muted/40 px-4 py-8 text-center transition-colors focus-within:ring-[3px] focus-within:ring-ring/50 hover:bg-muted"
      >
        <span className="grid size-11 place-items-center rounded-full bg-card shadow-card">{icon}</span>
        <span className="text-sm font-medium break-all">{file?.name ?? title}</span>
        <span className="text-xs text-muted-foreground">{hint}</span>
        {input}
      </label>
    )
  }
  return (
    <label
      htmlFor={id}
      className="flex cursor-pointer items-center gap-3 rounded-xl border-[1.5px] border-dashed border-input px-4 py-4 transition-colors focus-within:ring-[3px] focus-within:ring-ring/50 hover:bg-muted"
    >
      <span className="grid size-12 shrink-0 place-items-center rounded-xl bg-muted">{icon}</span>
      <span className="min-w-0 flex-1">
        <span className="block truncate text-sm font-medium">{file?.name ?? title}</span>
        <span className="block text-xs text-muted-foreground">{hint}</span>
      </span>
      {input}
    </label>
  )
}

export function LookStep({
  draft,
  change,
  logo,
  setLogo,
}: {
  draft: Draft
  change: Change
  logo: File | null
  setLogo: (file: File | null) => void
}) {
  const t = useWizardT()
  return (
    <>
      <Field>
        <FieldLabel htmlFor="ob-logo">{t("look.logo")}</FieldLabel>
        <FilePick id="ob-logo" file={logo} onPick={setLogo} title={t("look.logoPick")} hint={t("look.logoHint")} />
      </Field>
      <fieldset className="flex flex-col gap-3">
        <legend className="mb-3 text-sm font-medium">{t("look.color")}</legend>
        <RadioGroup
          value={draft.color}
          onValueChange={(color: string) => change({ color })}
          aria-label={t("look.color")}
          className="flex flex-wrap gap-2.5"
        >
          {COLORS.map((c) => (
            <Label
              key={c.value}
              htmlFor={`col-${c.name}`}
              className="relative grid size-11 cursor-pointer place-items-center rounded-full has-[[data-state=checked]]:ring-2 has-[[data-state=checked]]:ring-ring has-[[data-state=checked]]:ring-offset-2 has-[[data-state=checked]]:ring-offset-background"
            >
              <RadioGroupItem
                value={c.value}
                id={`col-${c.name}`}
                className="sr-only"
                aria-label={t(`look.colors.${c.name}`)}
              />
              <span
                className="size-9 rounded-full shadow-[inset_0_0_0_1px_rgb(0_0_0/0.1)]"
                style={{ background: c.value }}
                aria-hidden
              />
            </Label>
          ))}
        </RadioGroup>
      </fieldset>
    </>
  )
}

export function ProductStep({
  draft,
  change,
  photo,
  setPhoto,
  error,
}: {
  draft: Draft
  change: Change
  photo: File | null
  setPhoto: (file: File | null) => void
  error: string | null
}) {
  const t = useWizardT()
  const nameInvalid = !!error && draft.productName.trim().length < 2
  const priceInvalid = !!error && !nameInvalid
  return (
    <>
      <Field>
        <FieldLabel htmlFor="ob-photo">{t("product.photo")}</FieldLabel>
        <FilePick
          id="ob-photo"
          file={photo}
          onPick={setPhoto}
          title={t("product.photoPick")}
          hint={t("product.photoHint")}
          large
        />
      </Field>
      <Field data-invalid={nameInvalid || undefined}>
        <FieldLabel htmlFor="ob-pname">{t("product.name")}</FieldLabel>
        <Input
          id="ob-pname"
          className="h-12 text-base"
          value={draft.productName}
          onChange={(e) => change({ productName: e.target.value })}
          aria-invalid={nameInvalid || undefined}
        />
      </Field>
      <Field data-invalid={priceInvalid || undefined}>
        <FieldLabel htmlFor="ob-price">{t("product.price")}</FieldLabel>
        <InputGroup className="h-12 rounded-lg bg-card">
          <AmountInput
            id="ob-price"
            className="text-base tabular"
            value={draft.productPrice}
            onChange={(productPrice) => change({ productPrice })}
            aria-invalid={priceInvalid || undefined}
          />
          <InputGroupAddon align="inline-end">
            <InputGroupText>{getCountry().currencyLabel}</InputGroupText>
          </InputGroupAddon>
        </InputGroup>
      </Field>
      {error && <FieldError>{error}</FieldError>}
    </>
  )
}

export function PaymentStep({ draft, change, error }: { draft: Draft; change: Change; error: string | null }) {
  const t = useWizardT()
  return (
    <div className="flex flex-col gap-3">
      {[
        { icon: SmartPhone01Icon, name: t("payment.wave"), desc: t("payment.waveDesc") },
        { icon: CreditCardIcon, name: t("payment.card"), desc: t("payment.cardDesc") },
      ].map((m) => (
        <div key={m.name} className="flex items-center gap-3 rounded-xl bg-card p-4 shadow-card">
          <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-muted">
            <HugeiconsIcon icon={m.icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
          </span>
          <span className="min-w-0 flex-1">
            <span className="block text-[15px] font-medium">{m.name}</span>
            <span className="block text-[13px] text-muted-foreground">{m.desc}</span>
          </span>
        </div>
      ))}
      <div className="flex items-center gap-3 rounded-xl bg-card p-4 shadow-card">
        <span className="grid size-10 shrink-0 place-items-center rounded-lg bg-muted">
          <HugeiconsIcon icon={DeliveryTruck01Icon} strokeWidth={1.8} className="size-5 text-muted-foreground" />
        </span>
        <span className="min-w-0 flex-1">
          <Label htmlFor="ob-cod" className="block text-[15px] font-medium">
            {t("payment.cod")}
          </Label>
          <span className="block text-[13px] text-muted-foreground">{t("payment.codDesc")}</span>
        </span>
        <Switch
          id="ob-cod"
          checked={draft.cashOnDelivery}
          onCheckedChange={(on: boolean) => change({ cashOnDelivery: on })}
        />
      </div>
      {error && <InlineError>{error}</InlineError>}
    </div>
  )
}
