import { Cancel01Icon, Delete02Icon, PlusSignIcon } from "@hugeicons/core-free-icons"
import { HugeiconsIcon } from "@hugeicons/react"
import { Alert, AlertDescription, AlertTitle } from "@butiki/ui/components/ui/alert"
import { Badge } from "@butiki/ui/components/ui/badge"
import { Button } from "@butiki/ui/components/ui/button"
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from "@butiki/ui/components/ui/card"
import { Field, FieldDescription, FieldError, FieldLabel } from "@butiki/ui/components/ui/field"
import { Input } from "@butiki/ui/components/ui/input"
import { InputGroup, InputGroupAddon, InputGroupText } from "@butiki/ui/components/ui/input-group"
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@butiki/ui/components/ui/select"
import { Skeleton } from "@butiki/ui/components/ui/skeleton"
import { toast } from "@butiki/ui/components/ui/sonner"
import { Switch } from "@butiki/ui/components/ui/switch"
import { Textarea } from "@butiki/ui/components/ui/textarea"
import { getCountry } from "@butiki/ui/lib/countries"
import { AmountInput } from "../amount-input"
import { useEffect, useMemo, useState, type FormEvent, type KeyboardEvent } from "react"
import { useTranslation } from "react-i18next"
import { Link, useNavigate, useParams } from "react-router"
import { AuthError } from "../auth/auth-api"
import {
  clearDraft,
  combinations,
  DESCRIPTION_MAX,
  digitsOnly,
  emptyForm,
  fromProduct,
  invalidFields,
  loadDraft,
  saveDraft,
  toRequest,
  totalStock,
  type ProductForm,
  type VariantForm,
} from "../products/form-model"
import { ProductPhotos } from "../products/product-photos"
import {
  archiveProduct,
  createProduct,
  getProduct,
  listCategories,
  updateProduct,
  type Category,
  type Product,
} from "../products/products-api"
import { useCurrentShop } from "../products/use-shop"
import { NotFoundPage } from "./not-found"

const NO_CATEGORY = "none"
const MAX_OPTIONS = 3
const MAX_DETAILS = 10

type Loaded = { kind: "loading" } | { kind: "error" } | { kind: "not-found" } | { kind: "ready"; product?: Product }

/** Ajouter (`/produits/nouveau`) ou modifier (`/produits/:id`) un produit. */
export function ProductEditPage() {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products" })
  const { productId } = useParams()
  const shop = useCurrentShop()
  const [fetched, setLoaded] = useState<Loaded>({ kind: "loading" })
  // Un nouveau produit n'a rien à charger.
  const loaded: Loaded = productId ? fetched : { kind: "ready" }
  const [categories, setCategories] = useState<Category[]>([])
  const shopId = shop.kind === "ready" ? shop.shop.id! : null

  useEffect(() => {
    if (!shopId) return
    let active = true
    listCategories(shopId)
      .then((list) => active && setCategories(list))
      .catch(() => undefined)
    if (productId) {
      getProduct(shopId, productId)
        .then((product) => active && setLoaded({ kind: "ready", product }))
        .catch((e) => {
          if (!active) return
          const notFound =
            e instanceof AuthError && e.failure.kind === "problem" && e.failure.code === "catalog.not-found"
          setLoaded({ kind: notFound ? "not-found" : "error" })
        })
    }
    return () => {
      active = false
    }
  }, [shopId, productId])

  if (shop.kind === "error" || loaded.kind === "error")
    return (
      <p role="alert" className="text-danger">
        {t("errors.generic")}
      </p>
    )
  if (shop.kind === "no-shop" || loaded.kind === "not-found") return <NotFoundPage />
  if (!shopId || loaded.kind === "loading")
    return (
      <div className="flex flex-col gap-4" aria-busy="true">
        <Skeleton className="h-9 w-64" />
        <Skeleton className="h-48 w-full rounded-xl" />
      </div>
    )
  return <Editor key={productId ?? "nouveau"} shopId={shopId} product={loaded.product} categories={categories} />
}

function Editor({ shopId, product, categories }: { shopId: string; product?: Product; categories: Category[] }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products" })
  const navigate = useNavigate()
  const isNew = !product
  const removed = product?.moderationStatus === "REMOVED"
  const [form, setForm] = useState<ProductForm>(() =>
    product ? fromProduct(product) : (loadDraft(shopId) ?? emptyForm()),
  )
  const [restored] = useState(() => isNew && loadDraft(shopId) !== null)
  const [tried, setTried] = useState(false)
  const [saving, setSaving] = useState(false)
  const [serverInvalid, setServerInvalid] = useState<string[]>([])
  const change = (patch: Partial<ProductForm>) => setForm((f) => ({ ...f, ...patch }))

  // Le brouillon d'un nouveau produit suit chaque frappe.
  useEffect(() => {
    if (isNew) saveDraft(shopId, form)
  }, [isNew, shopId, form])

  const invalid = tried ? invalidFields(form) : []
  const combos = useMemo(() => (form.hasOptions ? combinations(form.options) : []), [form.hasOptions, form.options])
  const variantOf = (k: string): VariantForm => form.variants[k] ?? { price: null, stock: "0" }
  const setVariant = (k: string, patch: Partial<VariantForm>) =>
    setForm((f) => ({
      ...f,
      variants: { ...f.variants, [k]: { ...(f.variants[k] ?? { price: null, stock: "0" }), ...patch } },
    }))

  async function submit(e: FormEvent) {
    e.preventDefault()
    setTried(true)
    if (invalidFields(form).length) {
      toast.error(t("form.notSaved"))
      return
    }
    setSaving(true)
    setServerInvalid([])
    try {
      const body = toRequest(form, product?.version)
      if (product) {
        await updateProduct(shopId, product.id!, body)
        toast.success(t("form.updated"))
      } else {
        await createProduct(shopId, body)
        clearDraft(shopId)
        toast.success(t("form.created"))
      }
      void navigate("/produits")
    } catch (err) {
      const failure = err instanceof AuthError && err.failure.kind === "problem" ? err.failure : null
      if (failure?.code === "product.invalid") setServerInvalid(failure.fields ?? [])
      toast.error(
        failure?.code === "product.removed"
          ? t("errors.removed")
          : failure?.code === "product.conflict"
            ? t("errors.conflict")
            : failure?.code === "catalog.quota-reached"
              ? t("errors.quota")
              : failure?.code === "product.invalid"
                ? t("form.notSaved")
                : t("errors.generic"),
      )
    } finally {
      setSaving(false)
    }
  }

  async function archive() {
    if (!product) return
    try {
      await archiveProduct(shopId, product.id!)
      toast.success(t("form.archived"))
      void navigate("/produits")
    } catch {
      toast.error(t("errors.generic"))
    }
  }

  const fieldError = (name: string) =>
    serverInvalid.includes(name) ? <FieldError>{t("form.serverInvalid")}</FieldError> : null

  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={submit}>
      <div className="flex flex-col gap-2">
        <Link
          to="/produits"
          className="inline-flex min-h-11 items-center self-start text-sm text-muted-foreground hover:text-foreground"
        >
          {t("form.back")}
        </Link>
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="text-3xl font-semibold tracking-tight">{product ? product.name : t("form.newTitle")}</h1>
          {product && (
            <Badge variant={form.status === "ACTIVE" ? "success" : "neutral"}>{t(`status.${form.status}`)}</Badge>
          )}
        </div>
        {removed && (
          <Alert variant="destructive" role="alert">
            <AlertTitle>{t("moderation.title")}</AlertTitle>
            <AlertDescription className="flex flex-col gap-1">
              <span>{t("moderation.reason", { reason: product.moderationReason ?? "" })}</span>
              <span>{t("moderation.help")}</span>
            </AlertDescription>
          </Alert>
        )}
        {restored && <p className="text-sm text-muted-foreground">{t("form.draftRestored")}</p>}
      </div>

      <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[minmax(0,1fr)_300px]">
        <div className="flex min-w-0 flex-col gap-5">
          <Card>
            <CardContent className="flex flex-col gap-5">
              <Field data-invalid={invalid.includes("name") || undefined}>
                <FieldLabel htmlFor="name">{t("form.name")}</FieldLabel>
                <Input
                  id="name"
                  value={form.name}
                  onChange={(e) => change({ name: e.target.value })}
                  placeholder={t("form.namePlaceholder")}
                  aria-invalid={invalid.includes("name") || undefined}
                />
                {invalid.includes("name") && <FieldError>{t("form.nameMissing")}</FieldError>}
                {fieldError("name")}
              </Field>
              <Field>
                <FieldLabel htmlFor="desc">{t("form.description")}</FieldLabel>
                <Textarea
                  id="desc"
                  rows={6}
                  maxLength={DESCRIPTION_MAX}
                  value={form.description}
                  onChange={(e) => change({ description: e.target.value })}
                />
                <FieldDescription className="flex justify-between gap-3">
                  <span>{t("form.descriptionHint")}</span>
                  <span className="shrink-0 tabular-nums">
                    {form.description.length} / {DESCRIPTION_MAX}
                  </span>
                </FieldDescription>
              </Field>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("photos.title")}</CardTitle>
              <CardDescription>{t("photos.description")}</CardDescription>
            </CardHeader>
            <CardContent>
              <ProductPhotos
                shopId={shopId}
                value={form.images}
                onChange={(images) => change({ images })}
                onAdd={(image) => setForm((f) => ({ ...f, images: [...f.images, image] }))}
              />
              {fieldError("images")}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("form.priceTitle")}</CardTitle>
            </CardHeader>
            <CardContent className="grid gap-5 sm:grid-cols-2">
              <Field data-invalid={invalid.includes("price") || undefined}>
                <FieldLabel htmlFor="price">{t("form.price")}</FieldLabel>
                <MoneyInput
                  id="price"
                  value={form.price}
                  onChange={(price) => change({ price })}
                  invalid={invalid.includes("price")}
                />
                {invalid.includes("price") ? (
                  <FieldError>{t("form.priceMissing")}</FieldError>
                ) : (
                  <FieldDescription>{t("form.priceHint")}</FieldDescription>
                )}
              </Field>
              <Field data-invalid={invalid.includes("compareAt") || undefined}>
                <FieldLabel htmlFor="compare">{t("form.compareAt")}</FieldLabel>
                <MoneyInput
                  id="compare"
                  value={form.compareAt}
                  onChange={(compareAt) => change({ compareAt })}
                  invalid={invalid.includes("compareAt")}
                />
                {invalid.includes("compareAt") ? (
                  <FieldError>{t("form.compareAtInvalid")}</FieldError>
                ) : (
                  <FieldDescription>{t("form.compareAtHint")}</FieldDescription>
                )}
              </Field>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("options.title")}</CardTitle>
              <CardDescription>{t("options.description")}</CardDescription>
              <CardAction>
                <Switch
                  checked={form.hasOptions}
                  onCheckedChange={(hasOptions: boolean) => change({ hasOptions })}
                  aria-label={t("options.toggle")}
                />
              </CardAction>
            </CardHeader>
            {form.hasOptions && (
              <CardContent className="flex flex-col gap-5">
                {form.options.map((opt, oi) => (
                  <div key={oi} className="flex flex-col gap-3 rounded-xl bg-muted/50 p-3.5">
                    <div className="flex items-end gap-2">
                      <Field className="flex-1">
                        <FieldLabel htmlFor={`opt-name-${oi}`}>{t("options.name")}</FieldLabel>
                        <Input
                          id={`opt-name-${oi}`}
                          value={opt.name}
                          placeholder={t("options.namePlaceholder")}
                          onChange={(e) =>
                            change({
                              options: form.options.map((o, i) => (i === oi ? { ...o, name: e.target.value } : o)),
                            })
                          }
                        />
                      </Field>
                      <Button
                        type="button"
                        variant="ghost"
                        size="icon"
                        className="size-11 shrink-0 md:size-9"
                        aria-label={t("options.remove", { name: opt.name || oi + 1 })}
                        onClick={() =>
                          change({
                            options:
                              form.options.length === 1
                                ? [{ name: "", values: [] }]
                                : form.options.filter((_, i) => i !== oi),
                          })
                        }
                      >
                        <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                      </Button>
                    </div>
                    <Field>
                      <FieldLabel htmlFor={`opt-values-${oi}`}>{t("options.values")}</FieldLabel>
                      <ValuesInput
                        id={`opt-values-${oi}`}
                        values={opt.values}
                        onChange={(values) =>
                          change({ options: form.options.map((o, i) => (i === oi ? { ...o, values } : o)) })
                        }
                      />
                      <FieldDescription>{t("options.valuesHint")}</FieldDescription>
                    </Field>
                  </div>
                ))}
                {form.options.length < MAX_OPTIONS && (
                  <Button
                    type="button"
                    variant="outline"
                    className="self-start"
                    onClick={() => change({ options: [...form.options, { name: "", values: [] }] })}
                  >
                    <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                    {t("options.add")}
                  </Button>
                )}
                {combos.length > 0 && (
                  <div className="flex flex-col gap-2">
                    <p className="text-sm font-medium">{t("options.variants", { count: combos.length })}</p>
                    <ul className="overflow-hidden rounded-xl bg-card shadow-[inset_0_0_0_1px_var(--border)]">
                      {combos.map((k, i) => (
                        <li
                          key={k}
                          className="grid grid-cols-[minmax(0,1fr)_7.5rem_5rem] items-center gap-2 border-b border-border/70 px-3 py-2 last:border-0 sm:grid-cols-[minmax(0,1fr)_10rem_6rem]"
                        >
                          <span className="truncate text-sm font-medium">{k}</span>
                          <MoneyInput
                            id={`v-price-${i}`}
                            label={t("options.variantPrice", { name: k })}
                            value={variantOf(k).price}
                            onChange={(price) => setVariant(k, { price })}
                          />
                          <Input
                            aria-label={t("options.variantStock", { name: k })}
                            inputMode="numeric"
                            className="tabular-nums"
                            value={variantOf(k).stock}
                            onChange={(e) => setVariant(k, { stock: digitsOnly(e.target.value) })}
                          />
                        </li>
                      ))}
                    </ul>
                    <p className="text-xs text-muted-foreground">{t("options.variantsHint")}</p>
                  </div>
                )}
                {fieldError("variants")}
              </CardContent>
            )}
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("details.title")}</CardTitle>
              <CardDescription>{t("details.description")}</CardDescription>
            </CardHeader>
            <CardContent className="flex flex-col gap-3">
              {form.details.map((d, i) => (
                <div key={i} className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)_auto] items-center gap-2">
                  <Input
                    aria-label={t("details.label", { position: i + 1 })}
                    placeholder={t("details.labelPlaceholder")}
                    value={d.label}
                    onChange={(e) =>
                      change({ details: form.details.map((x, j) => (j === i ? { ...x, label: e.target.value } : x)) })
                    }
                  />
                  <Input
                    aria-label={t("details.value", { position: i + 1 })}
                    placeholder={t("details.valuePlaceholder")}
                    value={d.value}
                    onChange={(e) =>
                      change({ details: form.details.map((x, j) => (j === i ? { ...x, value: e.target.value } : x)) })
                    }
                  />
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="size-11 md:size-9"
                    aria-label={t("details.remove", { position: i + 1 })}
                    onClick={() =>
                      change({
                        details:
                          form.details.length === 1
                            ? [{ label: "", value: "" }]
                            : form.details.filter((_, j) => j !== i),
                      })
                    }
                  >
                    <HugeiconsIcon icon={Delete02Icon} strokeWidth={2} />
                  </Button>
                </div>
              ))}
              {form.details.length < MAX_DETAILS && (
                <Button
                  type="button"
                  variant="outline"
                  className="self-start"
                  onClick={() => change({ details: [...form.details, { label: "", value: "" }] })}
                >
                  <HugeiconsIcon icon={PlusSignIcon} strokeWidth={2} />
                  {t("details.add")}
                </Button>
              )}
              {fieldError("attributes")}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>{t("stockCard.title")}</CardTitle>
              <CardDescription>{t("stockCard.description")}</CardDescription>
            </CardHeader>
            <CardContent className="grid gap-5 sm:grid-cols-2">
              {combos.length ? (
                <div className="flex flex-col gap-1">
                  <span className="text-sm font-medium">{t("stockCard.total")}</span>
                  <span className="text-2xl font-semibold tabular-nums">{totalStock(form)}</span>
                  <span className="text-xs text-muted-foreground">{t("stockCard.totalHint")}</span>
                </div>
              ) : (
                <Field>
                  <FieldLabel htmlFor="qty">{t("stockCard.quantity")}</FieldLabel>
                  <Input
                    id="qty"
                    inputMode="numeric"
                    className="tabular-nums"
                    value={form.stock}
                    onChange={(e) => change({ stock: digitsOnly(e.target.value) })}
                  />
                </Field>
              )}
              <Field>
                <FieldLabel htmlFor="alert">{t("stockCard.alertAt")}</FieldLabel>
                <Input
                  id="alert"
                  inputMode="numeric"
                  className="tabular-nums"
                  value={form.alertAt}
                  onChange={(e) => change({ alertAt: digitsOnly(e.target.value) })}
                />
              </Field>
            </CardContent>
          </Card>
        </div>

        <div className="flex flex-col gap-5">
          <Card>
            <CardHeader>
              <CardTitle>{t("form.visibility")}</CardTitle>
            </CardHeader>
            <CardContent>
              <Select value={form.status} onValueChange={(v: string) => change({ status: v as ProductForm["status"] })}>
                <SelectTrigger className="w-full" aria-label={t("form.visibility")}>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="ACTIVE" disabled={removed}>
                    {t("status.ACTIVE")}
                  </SelectItem>
                  <SelectItem value="DRAFT">{t("status.DRAFT")}</SelectItem>
                </SelectContent>
              </Select>
            </CardContent>
          </Card>
          <Card>
            <CardHeader>
              <CardTitle>{t("category")}</CardTitle>
            </CardHeader>
            <CardContent>
              <Select
                value={form.categoryId || NO_CATEGORY}
                onValueChange={(v: string) => change({ categoryId: v === NO_CATEGORY ? "" : v })}
              >
                <SelectTrigger className="w-full" aria-label={t("category")}>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value={NO_CATEGORY}>{t("form.noCategory")}</SelectItem>
                  {categories.map((c) => (
                    <SelectItem key={c.id} value={c.id!}>
                      {c.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </CardContent>
          </Card>
          <Button type="submit" disabled={saving}>
            {saving ? t("form.saving") : product ? t("form.saveChanges") : t("form.save")}
          </Button>
          {product && (
            <Button type="button" variant="outline" onClick={() => void archive()}>
              {t("form.archive")}
            </Button>
          )}
        </div>
      </div>
    </form>
  )
}

function MoneyInput({
  id,
  value,
  onChange,
  invalid,
  label,
}: {
  id: string
  value: number | null
  onChange: (v: number | null) => void
  invalid?: boolean
  label?: string
}) {
  return (
    <InputGroup className="h-11 rounded-lg bg-card md:h-9">
      <AmountInput
        id={id}
        aria-label={label}
        aria-invalid={invalid || undefined}
        className="tabular-nums"
        value={value}
        onChange={onChange}
      />
      <InputGroupAddon align="inline-end">
        <InputGroupText>{getCountry().currencyLabel}</InputGroupText>
      </InputGroupAddon>
    </InputGroup>
  )
}

/** Valeurs en étiquettes : Entrée ou virgule pour ajouter, retour arrière pour retirer la dernière. */
function ValuesInput({ id, values, onChange }: { id: string; values: string[]; onChange: (v: string[]) => void }) {
  const { t } = useTranslation(undefined, { keyPrefix: "backoffice.products.options" })
  const [draft, setDraft] = useState("")
  const commit = () => {
    const v = draft.trim().replace(/,$/, "")
    if (v && !values.some((x) => x.toLowerCase() === v.toLowerCase())) onChange([...values, v])
    setDraft("")
  }
  const onKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter" || e.key === ",") {
      e.preventDefault()
      commit()
    } else if (e.key === "Backspace" && !draft && values.length) {
      onChange(values.slice(0, -1))
    }
  }
  return (
    <div className="flex min-h-11 flex-wrap items-center gap-1.5 rounded-lg border border-input bg-card px-2 py-1.5 focus-within:border-ring focus-within:ring-[3px] focus-within:ring-ring/50 md:min-h-9">
      {values.map((v) => (
        <span key={v} className="inline-flex h-7 items-center gap-1 rounded-md bg-secondary pr-1 pl-2.5 text-sm">
          {v}
          <button
            type="button"
            onClick={() => onChange(values.filter((x) => x !== v))}
            aria-label={t("removeValue", { value: v })}
            className="grid size-6 place-items-center rounded text-muted-foreground hover:bg-foreground/10 hover:text-foreground"
          >
            <HugeiconsIcon icon={Cancel01Icon} strokeWidth={2.2} className="size-3.5" />
          </button>
        </span>
      ))}
      <input
        id={id}
        value={draft}
        onChange={(e) => setDraft(e.target.value)}
        onKeyDown={onKeyDown}
        onBlur={commit}
        enterKeyHint="done"
        placeholder={values.length ? t("addValue") : t("valuesPlaceholder")}
        className="h-7 min-w-24 flex-1 bg-transparent px-1 text-base outline-none placeholder:text-muted-foreground md:text-sm"
      />
    </div>
  )
}
