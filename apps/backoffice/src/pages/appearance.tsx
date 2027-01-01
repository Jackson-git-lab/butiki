import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { Label } from "@butiki/ui/components/ui/label"
import { RadioGroup, RadioGroupItem } from "@butiki/ui/components/ui/radio-group"
import { toast } from "@butiki/ui/components/ui/sonner"
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@butiki/ui/components/ui/tabs"
import { Textarea } from "@butiki/ui/components/ui/textarea"
import { cn } from "@butiki/ui/lib/utils"
import { useEffect, useState, type FormEvent } from "react"
import { useTranslation } from "react-i18next"
import { Link } from "react-router"
import { AdsPanel } from "../ads/ads-panel"
import { saveAppearance } from "../appearance/appearance-api"
import { ShopPreview } from "../appearance/shop-preview"
import { AuthError } from "../auth/auth-api"
import { DomainCard } from "../domain/domain-card"
import { ImageField } from "../media/image-field"
import { COLORS } from "../onboarding/draft"
import type { ShopTemplate } from "../onboarding/shop-api"
import { TemplatePreview } from "../onboarding/wizard-steps"
import { currentShop, type Shop } from "../settings/settings-api"
import { SHOP_WIZARD } from "./sign-up"

const TEMPLATES = ["FASHION", "GROCERY", "GENERAL"] as const
const TAGLINE_MAX = 120

type Form = {
  template: ShopTemplate
  color: string
  logoUrl: string | null
  bannerUrl: string | null
  tagline: string
  about: string
  phone: string
  address: string
  hours: string
}

function toForm(shop: Shop): Form {
  const theme = shop.theme ?? {}
  return {
    template: shop.template ?? "GENERAL",
    color: theme.primaryColor ?? COLORS[0].value,
    logoUrl: theme.logoUrl ?? null,
    bannerUrl: theme.bannerUrl ?? null,
    tagline: theme.tagline ?? "",
    about: theme.about ?? "",
    phone: theme.contact?.phone ?? "",
    address: theme.contact?.address ?? "",
    hours: theme.contact?.hours ?? "",
  }
}

type State = { kind: "loading" } | { kind: "error" } | { kind: "no-shop" } | { kind: "ready"; shop: Shop }

/** Apparence de la boutique : modèle, couleur, logo, bannière, phrase d'accueil, pages À propos et Contact. */
export function AppearancePage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.appearance" })
  const { t: tAds } = useTranslation(undefined, { keyPrefix: "backoffice.ads" })
  const [state, setState] = useState<State>({ kind: "loading" })

  useEffect(() => {
    let active = true
    currentShop()
      .then((shop) => active && setState(shop ? { kind: "ready", shop } : { kind: "no-shop" }))
      .catch(() => active && setState({ kind: "error" }))
    return () => {
      active = false
    }
  }, [])

  return (
    <div className="flex flex-col gap-5">
      <h1 className="text-3xl font-semibold tracking-tight">{t("title")}</h1>
      {state.kind === "loading" && <p className="text-muted-foreground">{t("loading")}</p>}
      {state.kind === "error" && (
        <p role="alert" className="text-danger">
          {t("errors.generic")}
        </p>
      )}
      {state.kind === "no-shop" && (
        <Button asChild className="self-start">
          <Link to={SHOP_WIZARD}>{t("createShop")}</Link>
        </Button>
      )}
      {state.kind === "ready" && (
        <Tabs defaultValue="appearance" className="gap-5">
          <TabsList>
            <TabsTrigger value="appearance">{tAds("tabAppearance")}</TabsTrigger>
            <TabsTrigger value="ads">{tAds("tab")}</TabsTrigger>
          </TabsList>
          {/* Gardé monté : changer d'onglet ne fait pas perdre la saisie. */}
          <TabsContent value="appearance" forceMount className="data-[state=inactive]:hidden">
            <AppearanceForm shop={state.shop} onSaved={(shop) => setState({ kind: "ready", shop })} />
          </TabsContent>
          <TabsContent value="ads">
            <AdsPanel shopId={state.shop.id!} />
          </TabsContent>
        </Tabs>
      )}
      {state.kind === "ready" && <DomainCard shopId={state.shop.id!} />}
    </div>
  )
}

function AppearanceForm({ shop, onSaved }: { shop: Shop; onSaved: (shop: Shop) => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.appearance" })
  const { t: tWizard } = useTranslation(undefined, { keyPrefix: "backoffice.wizard" })
  const [form, setForm] = useState<Form>(() => toForm(shop))
  const [invalid, setInvalid] = useState<string[]>([])
  const [saving, setSaving] = useState(false)
  const change = (patch: Partial<Form>) => setForm((f) => ({ ...f, ...patch }))
  const shopId = shop.id!

  async function submit(e: FormEvent) {
    e.preventDefault()
    setSaving(true)
    setInvalid([])
    try {
      const saved = await saveAppearance(shopId, {
        template: form.template,
        theme: {
          primaryColor: form.color,
          logoUrl: form.logoUrl ?? undefined,
          bannerUrl: form.bannerUrl ?? undefined,
          tagline: form.tagline,
          about: form.about,
          contact: { phone: form.phone, address: form.address, hours: form.hours },
        },
      })
      toast.success(t("saved"))
      onSaved(saved)
    } catch (err) {
      const failure = err instanceof AuthError && err.failure.kind === "problem" ? err.failure : null
      if (failure?.code === "theme.invalid") {
        setInvalid(failure.fields ?? [])
        toast.error(t("errors.invalid"))
      } else {
        toast.error(t("errors.generic"))
      }
    } finally {
      setSaving(false)
    }
  }

  const fieldError = (name: string) => (invalid.includes(name) ? <FieldError>{t("errors.field")}</FieldError> : null)

  return (
    <form onSubmit={submit} noValidate className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_20rem]">
      <div className="flex min-w-0 flex-col gap-5">
        <Card>
          <CardHeader>
            <CardTitle>{t("template.title")}</CardTitle>
            <CardDescription>{t("template.description")}</CardDescription>
          </CardHeader>
          <CardContent>
            <RadioGroup
              value={form.template}
              onValueChange={(v: string) => change({ template: v as ShopTemplate })}
              aria-label={t("template.title")}
              className="gap-2"
            >
              {TEMPLATES.map((id) => (
                <Label
                  key={id}
                  htmlFor={`ap-tpl-${id}`}
                  className={cn(
                    "flex cursor-pointer items-center gap-3 rounded-xl p-3 font-normal shadow-[inset_0_0_0_1px_var(--border)]",
                    form.template === id && "shadow-[inset_0_0_0_2px_var(--primary)]",
                  )}
                >
                  <RadioGroupItem value={id} id={`ap-tpl-${id}`} />
                  <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                    <span className="text-sm font-medium">{tWizard(`template.${id}`)}</span>
                    <span className="text-[13px] text-muted-foreground">{tWizard(`template.${id}Desc`)}</span>
                  </span>
                  <TemplatePreview template={id} color={form.color} />
                </Label>
              ))}
            </RadioGroup>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t("look.title")}</CardTitle>
            <CardDescription>{t("look.description")}</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-col gap-5">
            <Field>
              <FieldLabel htmlFor="ap-logo">{t("look.logo")}</FieldLabel>
              <ImageField
                id="ap-logo"
                shopId={shopId}
                value={form.logoUrl}
                onChange={(logoUrl) => change({ logoUrl })}
              />
              <FieldDescription>{t("look.logoHint")}</FieldDescription>
              {fieldError("logoUrl")}
            </Field>
            <Field>
              <FieldLabel htmlFor="ap-banner">{t("look.banner")}</FieldLabel>
              <ImageField
                id="ap-banner"
                shopId={shopId}
                value={form.bannerUrl}
                onChange={(bannerUrl) => change({ bannerUrl })}
                previewClassName="h-20 w-40"
              />
              <FieldDescription>{t("look.bannerHint")}</FieldDescription>
              {fieldError("bannerUrl")}
            </Field>
            <fieldset className="flex flex-col gap-3">
              <legend className="mb-3 text-sm font-medium">{t("look.color")}</legend>
              <RadioGroup
                value={form.color}
                onValueChange={(color: string) => change({ color })}
                aria-label={t("look.color")}
                className="flex flex-wrap gap-2.5"
              >
                {COLORS.map((c) => (
                  <Label
                    key={c.value}
                    htmlFor={`ap-col-${c.name}`}
                    className={cn(
                      "grid size-11 cursor-pointer place-items-center rounded-full",
                      form.color === c.value && "ring-2 ring-ring ring-offset-2 ring-offset-background",
                    )}
                  >
                    <RadioGroupItem
                      value={c.value}
                      id={`ap-col-${c.name}`}
                      className="sr-only"
                      aria-label={tWizard(`look.colors.${c.name}`)}
                    />
                    <span className="size-9 rounded-full" style={{ background: c.value }} aria-hidden />
                  </Label>
                ))}
              </RadioGroup>
            </fieldset>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t("pages.title")}</CardTitle>
            <CardDescription>{t("pages.description")}</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-col gap-5">
            <Field>
              <FieldLabel htmlFor="ap-tagline">{t("pages.tagline")}</FieldLabel>
              <Textarea
                id="ap-tagline"
                rows={2}
                maxLength={TAGLINE_MAX}
                value={form.tagline}
                onChange={(e) => change({ tagline: e.target.value })}
              />
              <FieldDescription className="flex justify-between">
                <span>{t("pages.taglineHint")}</span>
                <span className="tabular-nums">
                  {form.tagline.length} / {TAGLINE_MAX}
                </span>
              </FieldDescription>
              {fieldError("tagline")}
            </Field>
            <Field>
              <FieldLabel htmlFor="ap-about">{t("pages.about")}</FieldLabel>
              <Textarea id="ap-about" rows={6} value={form.about} onChange={(e) => change({ about: e.target.value })} />
              {fieldError("about")}
            </Field>
            <div className="grid gap-5 md:grid-cols-3">
              <Field>
                <FieldLabel htmlFor="ap-phone">{t("pages.phone")}</FieldLabel>
                <Input
                  id="ap-phone"
                  type="tel"
                  value={form.phone}
                  onChange={(e) => change({ phone: e.target.value })}
                />
                {fieldError("contact.phone")}
              </Field>
              <Field>
                <FieldLabel htmlFor="ap-address">{t("pages.address")}</FieldLabel>
                <Input id="ap-address" value={form.address} onChange={(e) => change({ address: e.target.value })} />
                {fieldError("contact.address")}
              </Field>
              <Field>
                <FieldLabel htmlFor="ap-hours">{t("pages.hours")}</FieldLabel>
                <Input id="ap-hours" value={form.hours} onChange={(e) => change({ hours: e.target.value })} />
                {fieldError("contact.hours")}
              </Field>
            </div>
          </CardContent>
        </Card>

        <Button type="submit" className="self-end" disabled={saving}>
          {saving ? t("saving") : t("save")}
        </Button>
      </div>

      <aside className="flex flex-col gap-2 lg:sticky lg:top-4 lg:self-start">
        <h2 className="text-sm font-medium">{t("preview")}</h2>
        <ShopPreview
          name={shop.name ?? ""}
          template={form.template}
          color={form.color}
          logoUrl={form.logoUrl}
          bannerUrl={form.bannerUrl}
          tagline={form.tagline}
          buttonLabel={t("previewButton")}
        />
      </aside>
    </form>
  )
}
